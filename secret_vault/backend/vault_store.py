"""SQLite dead-drop capsule store with burn-after-read and hash-chained audit log."""

from __future__ import annotations

from contextlib import contextmanager
import hashlib
import secrets
import sqlite3
import threading
import time
from collections.abc import Iterator
from pathlib import Path
from typing import Any

from .crypto_engine import aead_decrypt, aead_encrypt

_GENESIS_HASH = "0" * 64


def _compute_entry_hash(
    seq: int, timestamp: int, event_type: str, capsule_id: str, detail: str, prev_hash: str
) -> str:
    payload = f"{seq}|{timestamp}|{event_type}|{capsule_id}|{detail}|{prev_hash}".encode("utf-8")
    return hashlib.sha256(payload).hexdigest()


class VaultStore:
    """Thread-safe dead-drop capsule persistence with tamper-evident audit logging."""

    def __init__(self, db_path: str | Path) -> None:
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._init_schema()

    @contextmanager
    def _connect(self) -> Iterator[sqlite3.Connection]:
        conn = sqlite3.connect(self.db_path)
        conn.row_factory = sqlite3.Row
        try:
            with conn:
                yield conn
        finally:
            conn.close()

    def _init_schema(self) -> None:
        with self._lock, self._connect() as conn:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS capsules (
                    id TEXT PRIMARY KEY,
                    codename TEXT NOT NULL,
                    ciphertext TEXT NOT NULL,
                    max_reads INTEGER NOT NULL,
                    reads_used INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    burned INTEGER NOT NULL DEFAULT 0
                );
                CREATE TABLE IF NOT EXISTS audit_log (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    timestamp INTEGER NOT NULL,
                    event_type TEXT NOT NULL,
                    capsule_id TEXT NOT NULL,
                    detail TEXT NOT NULL,
                    prev_hash TEXT NOT NULL,
                    entry_hash TEXT NOT NULL
                );
                """
            )

    def _append_audit(
        self, conn: sqlite3.Connection, event_type: str, capsule_id: str, detail: str
    ) -> str:
        row = conn.execute(
            "SELECT seq, entry_hash FROM audit_log ORDER BY seq DESC LIMIT 1"
        ).fetchone()
        next_seq = (row["seq"] + 1) if row else 1
        prev_hash = row["entry_hash"] if row else _GENESIS_HASH
        ts = int(time.time())
        entry_hash = _compute_entry_hash(next_seq, ts, event_type, capsule_id, detail, prev_hash)
        conn.execute(
            """
            INSERT INTO audit_log (seq, timestamp, event_type, capsule_id, detail, prev_hash, entry_hash)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (next_seq, ts, event_type, capsule_id, detail, prev_hash, entry_hash),
        )
        return entry_hash

    def create_capsule(
        self,
        codename: str,
        secret_text: str,
        passphrase: str,
        max_reads: int = 1,
        ttl_minutes: int = 60,
    ) -> dict[str, Any]:
        """Encrypt a secret payload with AEAD and store a burn-after-read dead-drop."""
        if not codename.strip():
            raise ValueError("Codename is required.")
        if not secret_text:
            raise ValueError("Secret message cannot be empty.")
        if max_reads < 1 or max_reads > 25:
            raise ValueError("Max reads must be between 1 and 25.")
        if ttl_minutes < 1 or ttl_minutes > 10080:
            raise ValueError("TTL must be between 1 and 10080 minutes.")

        sealed = aead_encrypt(secret_text, passphrase)
        capsule_id = secrets.token_hex(6).upper()
        now = int(time.time())
        expires_at = now + ttl_minutes * 60

        with self._lock, self._connect() as conn:
            conn.execute(
                """
                INSERT INTO capsules (id, codename, ciphertext, max_reads, reads_used, created_at, expires_at, burned)
                VALUES (?, ?, ?, ?, 0, ?, ?, 0)
                """,
                (capsule_id, codename.strip()[:48], sealed.output, max_reads, now, expires_at),
            )
            audit_hash = self._append_audit(
                conn,
                "CAPSULE_SEALED",
                capsule_id,
                f"codename={codename.strip()[:24]} max_reads={max_reads} ttl={ttl_minutes}m",
            )

        return {
            "id": capsule_id,
            "codename": codename.strip()[:48],
            "max_reads": max_reads,
            "reads_used": 0,
            "created_at": now,
            "expires_at": expires_at,
            "burned": False,
            "audit_hash": audit_hash,
        }

    def list_capsules(self) -> list[dict[str, Any]]:
        """List capsule metadata without exposing sealed ciphertext."""
        now = int(time.time())
        with self._lock, self._connect() as conn:
            rows = conn.execute(
                """
                SELECT id, codename, max_reads, reads_used, created_at, expires_at, burned
                FROM capsules
                ORDER BY created_at DESC, rowid DESC
                LIMIT 50
                """
            ).fetchall()

        results: list[dict[str, Any]] = []
        for row in rows:
            expired = now > row["expires_at"]
            status = "BURNED" if row["burned"] else ("EXPIRED" if expired else "ARMED")
            results.append(
                {
                    "id": row["id"],
                    "codename": row["codename"],
                    "max_reads": row["max_reads"],
                    "reads_used": row["reads_used"],
                    "remaining_reads": max(0, row["max_reads"] - row["reads_used"]),
                    "created_at": row["created_at"],
                    "expires_at": row["expires_at"],
                    "status": status,
                }
            )
        return results

    def open_capsule(self, capsule_id: str, passphrase: str) -> dict[str, Any]:
        """Decrypt a capsule if armed and decrement remaining reads (burning when exhausted)."""
        cid = capsule_id.strip().upper()
        now = int(time.time())
        error_msg: str | None = None

        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT * FROM capsules WHERE id = ?", (cid,)).fetchone()
            if not row:
                error_msg = f"Capsule '{cid}' not found."
            elif row["burned"]:
                self._append_audit(conn, "OPEN_DENIED", cid, "capsule already burned")
                error_msg = f"Capsule '{cid}' has already burned."
            elif now > row["expires_at"]:
                conn.execute(
                    "UPDATE capsules SET burned = 1, ciphertext = '[EXPIRED]' WHERE id = ?", (cid,)
                )
                self._append_audit(conn, "CAPSULE_EXPIRED", cid, "ttl elapsed and wiped")
                error_msg = f"Capsule '{cid}' expired and was wiped."
            else:
                try:
                    decrypted = aead_decrypt(row["ciphertext"], passphrase)
                except ValueError as exc:
                    self._append_audit(conn, "AUTH_FAILED", cid, "invalid passphrase attempt")
                    error_msg = str(exc)
                else:
                    new_reads = row["reads_used"] + 1
                    should_burn = new_reads >= row["max_reads"]
                    if should_burn:
                        conn.execute(
                            """
                            UPDATE capsules
                            SET reads_used = ?, burned = 1, ciphertext = '[BURNED]'
                            WHERE id = ?
                            """,
                            (new_reads, cid),
                        )
                        self._append_audit(
                            conn, "CAPSULE_BURNED", cid, f"read {new_reads}/{row['max_reads']} wiped"
                        )
                    else:
                        conn.execute(
                            "UPDATE capsules SET reads_used = ? WHERE id = ?", (new_reads, cid)
                        )
                        self._append_audit(
                            conn, "CAPSULE_READ", cid, f"read {new_reads}/{row['max_reads']}"
                        )
                    result = {
                        "id": cid,
                        "codename": row["codename"],
                        "secret_text": decrypted.output,
                        "reads_used": new_reads,
                        "max_reads": row["max_reads"],
                        "burned": should_burn,
                    }

        if error_msg is not None:
            raise ValueError(error_msg)
        return result

    def get_audit_log(self, limit: int = 40) -> dict[str, Any]:
        """Return recent audit entries plus full hash-chain integrity verification."""
        with self._lock, self._connect() as conn:
            all_rows = conn.execute(
                "SELECT seq, timestamp, event_type, capsule_id, detail, prev_hash, entry_hash FROM audit_log ORDER BY seq ASC"
            ).fetchall()

        chain_valid = True
        broken_seq: int | None = None
        expected_prev = _GENESIS_HASH
        for row in all_rows:
            expected_hash = _compute_entry_hash(
                row["seq"],
                row["timestamp"],
                row["event_type"],
                row["capsule_id"],
                row["detail"],
                expected_prev,
            )
            if row["prev_hash"] != expected_prev or row["entry_hash"] != expected_hash:
                chain_valid = False
                broken_seq = row["seq"]
                break
            expected_prev = row["entry_hash"]

        recent = [dict(r) for r in reversed(all_rows[-limit:])]
        return {
            "chain_valid": chain_valid,
            "total_entries": len(all_rows),
            "broken_seq": broken_seq,
            "entries": recent,
        }
