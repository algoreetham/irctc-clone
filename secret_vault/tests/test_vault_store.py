"""Tests for SQLite dead-drop vault and hash-chained audit verification."""

import sqlite3
import tempfile
import unittest
from pathlib import Path

from secret_vault.backend.vault_store import VaultStore


class VaultStoreTests(unittest.TestCase):
    def test_burn_after_read_and_audit_chain(self) -> None:
        with tempfile.TemporaryDirectory() as tmpdir:
            db_path = Path(tmpdir) / "vault.db"
            store = VaultStore(db_path)

            created = store.create_capsule(
                codename="OP-ORION",
                secret_text="Rendezvous at pier 4",
                passphrase="amber",
                max_reads=2,
                ttl_minutes=30,
            )
            cid = created["id"]

            with self.assertRaises(ValueError):
                store.open_capsule(cid, "wrong-key")

            first = store.open_capsule(cid, "amber")
            self.assertEqual(first["secret_text"], "Rendezvous at pier 4")
            self.assertFalse(first["burned"])
            self.assertEqual(first["reads_used"], 1)

            second = store.open_capsule(cid, "amber")
            self.assertTrue(second["burned"])
            self.assertEqual(second["reads_used"], 2)

            with self.assertRaises(ValueError):
                store.open_capsule(cid, "amber")

            audit = store.get_audit_log()
            self.assertTrue(audit["chain_valid"])
            self.assertEqual(audit["total_entries"], 5)
            self.assertEqual(audit["entries"][0]["event_type"], "OPEN_DENIED")

            # Tamper with an audit detail directly in SQLite and verify detection.
            with sqlite3.connect(db_path) as conn:
                conn.execute("UPDATE audit_log SET detail = 'tampered' WHERE seq = 1")
            tampered_audit = store.get_audit_log()
            self.assertFalse(tampered_audit["chain_valid"])
            self.assertEqual(tampered_audit["broken_seq"], 1)


if __name__ == "__main__":
    unittest.main()
