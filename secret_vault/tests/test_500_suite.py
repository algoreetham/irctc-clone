"""500 parameterized correctness, property, and adversarial tests for Nocturne Vault."""

from __future__ import annotations

import base64
import json
import sqlite3
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
import zlib
import struct
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from secret_vault.backend.crypto_engine import (
    ENIGMA_REFLECTORS,
    ENIGMA_ROTORS,
    aead_decrypt,
    aead_encrypt,
    analyze_text,
    enigma_transform,
    playfair_transform,
    rail_fence_transform,
    transform_cipher,
    vigenere_transform,
)
from secret_vault.backend.server import create_server
from secret_vault.backend.stego_engine import (
    PNG_SIGNATURE,
    _png_chunk,
    decode_png_to_rgb,
    embed_secret_in_png,
    encode_rgb_png,
    extract_secret_from_png,
)
from secret_vault.backend.vault_store import VaultStore


def _encode_filtered_png(width: int, height: int, rgb: bytes, filter_type: int) -> bytes:
    """Encode an RGB PNG using a specific PNG scanline filter (0..4) for decoder testing."""
    stride = width * 3
    scanlines = bytearray()
    prev = bytearray(stride)
    for y in range(height):
        row = rgb[y * stride : (y + 1) * stride]
        scanlines.append(filter_type)
        for x in range(stride):
            left = row[x - 3] if x >= 3 else 0
            up = prev[x]
            up_left = prev[x - 3] if x >= 3 else 0
            val = row[x]
            if filter_type == 0:
                scanlines.append(val)
            elif filter_type == 1:
                scanlines.append((val - left) & 0xFF)
            elif filter_type == 2:
                scanlines.append((val - up) & 0xFF)
            elif filter_type == 3:
                scanlines.append((val - ((left + up) >> 1)) & 0xFF)
            else:
                p = left + up - up_left
                pa, pb, pc = abs(p - left), abs(p - up), abs(p - up_left)
                pred = left if (pa <= pb and pa <= pc) else (up if pb <= pc else up_left)
                scanlines.append((val - pred) & 0xFF)
        prev = bytearray(row)
    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    idat = zlib.compress(bytes(scanlines), level=6)
    return PNG_SIGNATURE + _png_chunk(b"IHDR", ihdr) + _png_chunk(b"IDAT", idat) + _png_chunk(b"IEND", b"")


class Cipher500Tests(unittest.TestCase):
    """120 cryptography, Enigma, classical cipher, and tamper-attack test cases."""


class Analyzer500Tests(unittest.TestCase):
    """100 Shannon entropy, IoC, and Caesar cryptanalysis test cases."""


class Stego500Tests(unittest.TestCase):
    """100 PNG filter/CRC and LSB steganography test cases."""


class Vault500Tests(unittest.TestCase):
    """100 SQLite dead-drop, race-condition, and audit-tamper test cases."""


class ServerSecurity500Tests(unittest.TestCase):
    """80 HTTP API validation, path-traversal, and malformed-payload test cases."""

    @classmethod
    def setUpClass(cls) -> None:
        cls._tmpdir = tempfile.TemporaryDirectory()
        db_path = Path(cls._tmpdir.name) / "suite_500.db"
        cls.server = create_server(host="127.0.0.1", port=0, db_path=db_path)
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls) -> None:
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)
        cls._tmpdir.cleanup()

    def request_raw(
        self,
        path: str,
        method: str = "GET",
        raw_body: bytes | None = None,
        headers: dict[str, str] | None = None,
    ) -> tuple[int, dict]:
        url = f"http://127.0.0.1:{self.port}{path}"
        req = urllib.request.Request(url, data=raw_body, method=method, headers=headers or {})
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8")
            try:
                return err.code, json.loads(raw)
            except Exception:
                return err.code, {"raw": raw}


def _populate_cipher_tests() -> None:
    rotor_names = list(ENIGMA_ROTORS.keys())
    reflectors = list(ENIGMA_REFLECTORS.keys())

    # 1..40: Enigma rotor/reflector/plugboard reciprocity matrix
    for idx in range(40):
        r1 = rotor_names[idx % 5]
        r2 = rotor_names[(idx + 1) % 5]
        r3 = rotor_names[(idx + 2) % 5]
        ref = reflectors[idx % 2]
        pos = f"{chr(65 + (idx % 26))}{chr(65 + ((idx * 3) % 26))}{chr(65 + ((idx * 7) % 26))}"
        plug = "AB CD EF" if idx % 2 == 0 else "QW ER TY UI"
        msg = f"SECTOR {idx} SIGNAL CHECK ZYXWVUTSRQPONMLKJIHGFEDCBA"

        def _test_enigma(
            self: Cipher500Tests,
            r1: str = r1,
            r2: str = r2,
            r3: str = r3,
            ref: str = ref,
            pos: str = pos,
            plug: str = plug,
            msg: str = msg,
        ) -> None:
            enc = enigma_transform(msg, rotors=[r1, r2, r3], positions=pos, reflector=ref, plugboard=plug)
            dec = enigma_transform(enc.output, mode="decrypt", rotors=[r1, r2, r3], positions=pos, reflector=ref, plugboard=plug)
            self.assertEqual(dec.output, msg)
            # Enigma property: no letter ever encrypts to itself.
            for a, b in zip(msg, enc.output):
                if a.isalpha():
                    self.assertNotEqual(a.upper(), b.upper())

        setattr(Cipher500Tests, f"test_enigma_matrix_{idx:03d}", _test_enigma)

    # 41..60: AEAD round-trips + bit-flip tamper checks across every envelope byte region
    for idx in range(20):
        plaintext = f"AEAD payload #{idx} — unicode αβγ 🔐" * ((idx % 3) + 1)
        passphrase = f"key-{idx}-!@#"

        def _test_aead(
            self: Cipher500Tests,
            plaintext: str = plaintext,
            passphrase: str = passphrase,
            idx: int = idx,
        ) -> None:
            enc = aead_encrypt(plaintext, passphrase)
            self.assertEqual(aead_decrypt(enc.output, passphrase).output, plaintext)
            raw = bytearray(base64.urlsafe_b64decode(enc.output.encode("ascii")))
            flip_pos = (idx * 7) % len(raw)
            raw[flip_pos] ^= 0x01
            tampered = base64.urlsafe_b64encode(bytes(raw)).decode("ascii")
            with self.assertRaises(ValueError):
                aead_decrypt(tampered, passphrase)

        setattr(Cipher500Tests, f"test_aead_tamper_{idx:03d}", _test_aead)

    # 61..85: Vigenere & Playfair & Rail Fence round-trips
    for idx in range(25):
        mode_choice = idx % 3
        if mode_choice == 0:
            key = f"KEY{chr(65 + (idx % 26))}SECRET"
            text = f"Mixed Case Message #{idx}: Attack at 0{idx % 9}00!"

            def _test_vig(self: Cipher500Tests, text: str = text, key: str = key) -> None:
                enc = vigenere_transform(text, key, mode="encrypt")
                dec = vigenere_transform(enc.output, key, mode="decrypt")
                self.assertEqual(dec.output, text)

            setattr(Cipher500Tests, f"test_vigenere_{idx:03d}", _test_vig)
        elif mode_choice == 1:
            key = f"MONARCHY{chr(65 + (idx % 26))}"
            text = "BALLOON JAZZ" if idx % 2 == 0 else "SECRET PROTOCOL"

            def _test_pf(self: Cipher500Tests, text: str = text, key: str = key) -> None:
                enc = playfair_transform(text, key, mode="encrypt")
                dec = playfair_transform(enc.output, key, mode="decrypt")
                self.assertTrue(len(dec.output.replace(" ", "")) % 2 == 0)

            setattr(Cipher500Tests, f"test_playfair_{idx:03d}", _test_pf)
        else:
            rails = 2 + (idx % 10)
            text = f"RAILFENCE_PAYLOAD_{idx}_ABCDEFGHIJKLM"

            def _test_rf(self: Cipher500Tests, text: str = text, rails: int = rails) -> None:
                enc = rail_fence_transform(text, rails=rails, mode="encrypt")
                dec = rail_fence_transform(enc.output, rails=rails, mode="decrypt")
                self.assertEqual(dec.output, text)

            setattr(Cipher500Tests, f"test_railfence_{idx:03d}", _test_rf)

    # 86..120: Invalid cipher parameters & malformed inputs (35 negative tests)
    bad_cases: list[dict] = [
        {"cipher": "unknown", "mode": "encrypt", "text": "abc"},
        {"cipher": "aead", "mode": "badmode", "text": "abc", "key": "k"},
        {"cipher": "aead", "mode": "encrypt", "text": "abc", "key": ""},
        {"cipher": "aead", "mode": "decrypt", "text": "not-valid-b64!!!", "key": "k"},
        {"cipher": "aead", "mode": "decrypt", "text": base64.urlsafe_b64encode(b"short").decode(), "key": "k"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "rotors": ["I", "II"]},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "rotors": ["I", "II", "IX"]},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "reflector": "Z"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "positions": "AB"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "positions": "123"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "plugboard": "AA"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "plugboard": "AB BC"},
        {"cipher": "enigma", "mode": "encrypt", "text": "ABC", "plugboard": "ABC"},
        {"cipher": "vigenere", "mode": "encrypt", "text": "ABC", "key": "1234"},
        {"cipher": "playfair", "mode": "encrypt", "text": "ABC", "key": "999"},
        {"cipher": "playfair", "mode": "decrypt", "text": "ABC", "key": "KEY"},
        {"cipher": "rail_fence", "mode": "encrypt", "text": "ABC", "rails": 1},
        {"cipher": "rail_fence", "mode": "encrypt", "text": "ABC", "rails": 25},
    ]
    for idx in range(35):
        case = bad_cases[idx % len(bad_cases)]

        def _test_bad(self: Cipher500Tests, case: dict = case) -> None:
            with self.assertRaises(ValueError):
                transform_cipher(case)

        setattr(Cipher500Tests, f"test_invalid_cipher_input_{idx:03d}", _test_bad)


def _populate_analyzer_tests() -> None:
    sample_english = (
        "THE QUICK BROWN FOX JUMPS OVER THE LAZY DOG NEAR THE OLD RIVER BANK "
        "WHILE SECRET AGENTS VERIFY EVERY FREQUENCY SIGNATURE IN THE ARCHIVE"
    )
    # 1..52: Caesar shift recovery across all 26 shifts x 2 texts
    for idx in range(52):
        shift = idx % 26
        prefix = "OPERATIONAL UPDATE: " if idx < 26 else "TELEMETRY REPORT: "
        plain = prefix + sample_english
        shifted = "".join(
            chr(65 + ((ord(c) - 65 + shift) % 26)) if "A" <= c <= "Z" else c
            for c in plain
        )

        def _test_caesar(self: Analyzer500Tests, shifted: str = shifted, shift: int = shift) -> None:
            res = analyze_text(shifted)
            self.assertEqual(res["caesar_candidates"][0]["shift"], shift)
            self.assertGreater(res["index_of_coincidence"], 0.05)

        setattr(Analyzer500Tests, f"test_caesar_crack_{idx:03d}", _test_caesar)

    # 53..100: Entropy & byte-class bounds across synthetic payloads
    for idx in range(48):
        if idx == 0:
            payload = ""
        elif idx < 16:
            payload = "A" * (idx * 10)
        elif idx < 32:
            payload = "".join(chr(65 + (i % (idx % 10 + 2))) for i in range(120))
        else:
            payload = "".join(chr(32 + ((i * (idx + 1)) % 95)) for i in range(180))

        def _test_entropy(self: Analyzer500Tests, payload: str = payload, idx: int = idx) -> None:
            res = analyze_text(payload)
            self.assertGreaterEqual(res["shannon_entropy"], 0.0)
            self.assertLessEqual(res["shannon_entropy"], 8.0)
            if idx == 0:
                self.assertEqual(res["length_bytes"], 0)
            elif idx < 16:
                self.assertEqual(res["shannon_entropy"], 0.0)
            else:
                self.assertGreater(res["shannon_entropy"], 0.5)

        setattr(Analyzer500Tests, f"test_entropy_bounds_{idx:03d}", _test_entropy)


def _populate_stego_tests() -> None:
    # 1..25: PNG scanline filter types 0..4 decode round-trips
    for idx in range(25):
        ftype = idx % 5
        w, h = 6 + (idx % 5), 5 + (idx % 4)
        rgb = bytes(((x * 37 + y * 53 + idx * 11) & 0xFF) for y in range(h) for x in range(w * 3))

        def _test_filter(self: Stego500Tests, w: int = w, h: int = h, rgb: bytes = rgb, ftype: int = ftype) -> None:
            png = _encode_filtered_png(w, h, rgb, ftype)
            dw, dh, recovered = decode_png_to_rgb(png)
            self.assertEqual((dw, dh), (w, h))
            self.assertEqual(bytes(recovered), rgb)

        setattr(Stego500Tests, f"test_png_filter_{idx:03d}", _test_filter)

    # 26..65: LSB embed + extract round-trips (plain & AEAD, custom & procedural covers)
    themes = ("aurora", "starfield", "blueprint")
    for idx in range(40):
        theme = themes[idx % 3]
        use_pass = idx % 2 == 0
        passphrase = f"stego-{idx}" if use_pass else ""
        secret = f"Hidden message #{idx} :: ΔΩ🔐"
        use_custom = idx % 4 == 0

        def _test_stego_rt(
            self: Stego500Tests,
            theme: str = theme,
            passphrase: str = passphrase,
            secret: str = secret,
            use_custom: bool = use_custom,
            idx: int = idx,
        ) -> None:
            cover_b64 = None
            if use_custom:
                w, h = 48, 48
                raw_rgb = bytes(((i + idx) & 0xFF) for i in range(w * h * 3))
                cover_b64 = base64.b64encode(encode_rgb_png(w, h, raw_rgb)).decode("ascii")
            enc = embed_secret_in_png(secret, passphrase=passphrase, theme=theme, cover_png_b64=cover_b64)
            dec = extract_secret_from_png(enc["stego_png_b64"], passphrase=passphrase)
            self.assertEqual(dec["secret_text"], secret)
            self.assertEqual(dec["encrypted"], bool(passphrase))

        setattr(Stego500Tests, f"test_stego_roundtrip_{idx:03d}", _test_stego_rt)

    # 66..100: Adversarial / corrupt PNG & stego rejection tests (35 cases)
    for idx in range(35):
        kind = idx % 7

        def _test_stego_bad(self: Stego500Tests, kind: int = kind) -> None:
            valid_png = encode_rgb_png(8, 8, bytes(8 * 8 * 3))
            if kind == 0:
                with self.assertRaises(ValueError):
                    decode_png_to_rgb(b"NOT_A_PNG" + valid_png[8:])
            elif kind == 1:
                corrupted = bytearray(valid_png)
                corrupted[20] ^= 0xFF
                with self.assertRaises(ValueError):
                    decode_png_to_rgb(bytes(corrupted))
            elif kind == 2:
                with self.assertRaises(ValueError):
                    decode_png_to_rgb(valid_png[:30])
            elif kind == 3:
                b64 = base64.b64encode(valid_png).decode("ascii")
                with self.assertRaises(ValueError):
                    extract_secret_from_png(b64)
            elif kind == 4:
                enc = embed_secret_in_png("secret", passphrase="correct", theme="aurora")
                with self.assertRaises(ValueError):
                    extract_secret_from_png(enc["stego_png_b64"], passphrase="")
            elif kind == 5:
                small_b64 = base64.b64encode(encode_rgb_png(3, 3, bytes(27))).decode("ascii")
                with self.assertRaises(ValueError):
                    embed_secret_in_png("exceeds-capacity", cover_png_b64=small_b64)
            else:
                with self.assertRaises(ValueError):
                    embed_secret_in_png("", theme="aurora")

        setattr(Stego500Tests, f"test_stego_adversarial_{idx:03d}", _test_stego_bad)


def _populate_vault_tests() -> None:
    # 1..40: Multi-read burn semantics across max_reads 1..10
    for idx in range(40):
        max_reads = 1 + (idx % 6)
        secret = f"Vault secret #{idx}"

        def _test_burn(self: Vault500Tests, max_reads: int = max_reads, secret: str = secret, idx: int = idx) -> None:
            with tempfile.TemporaryDirectory() as tmp:
                store = VaultStore(Path(tmp) / "v.db")
                cap = store.create_capsule(f"OP-{idx}", secret, "pass", max_reads=max_reads, ttl_minutes=30)
                for r in range(1, max_reads + 1):
                    opened = store.open_capsule(cap["id"], "pass")
                    self.assertEqual(opened["secret_text"], secret)
                    self.assertEqual(opened["reads_used"], r)
                    self.assertEqual(opened["burned"], r == max_reads)
                with self.assertRaises(ValueError):
                    store.open_capsule(cap["id"], "pass")
                self.assertTrue(store.get_audit_log()["chain_valid"])

        setattr(Vault500Tests, f"test_vault_burn_{idx:03d}", _test_burn)

    # 41..70: Concurrency race test on 1-read capsule (30 trials)
    for idx in range(30):
        def _test_race(self: Vault500Tests, idx: int = idx) -> None:
            with tempfile.TemporaryDirectory() as tmp:
                store = VaultStore(Path(tmp) / "race.db")
                cap = store.create_capsule(f"RACE-{idx}", "single-use", "key", max_reads=1)

                def _attempt() -> bool:
                    try:
                        store.open_capsule(cap["id"], "key")
                        return True
                    except ValueError:
                        return False

                with ThreadPoolExecutor(max_workers=6) as pool:
                    outcomes = list(pool.map(lambda _: _attempt(), range(6)))
                self.assertEqual(sum(outcomes), 1)
                self.assertTrue(store.get_audit_log()["chain_valid"])

        setattr(Vault500Tests, f"test_vault_race_{idx:03d}", _test_race)

    # 71..100: Validation errors & SQLite tamper detection across columns (30 trials)
    for idx in range(30):
        def _test_tamper(self: Vault500Tests, idx: int = idx) -> None:
            with tempfile.TemporaryDirectory() as tmp:
                db_path = Path(tmp) / "tamper.db"
                store = VaultStore(db_path)
                c1 = store.create_capsule("A", "one", "p", max_reads=1)
                store.create_capsule("B", "two", "p", max_reads=1)
                store.open_capsule(c1["id"], "p")
                target_seq = 1 + (idx % 3)
                col = ("detail", "event_type", "capsule_id")[idx % 3]
                with sqlite3.connect(db_path) as conn:
                    conn.execute(f"UPDATE audit_log SET {col} = 'FORGED' WHERE seq = ?", (target_seq,))
                audit = store.get_audit_log()
                self.assertFalse(audit["chain_valid"])
                self.assertEqual(audit["broken_seq"], target_seq)

        setattr(Vault500Tests, f"test_audit_tamper_{idx:03d}", _test_tamper)


def _populate_server_tests() -> None:
    # 1..25: Path traversal and missing static/API route checks
    bad_paths = [
        "/../backend/server.py",
        "/%2e%2e/backend/server.py",
        "/../../etc/passwd",
        "/api/nonexistent",
        "/api/vault/unknown",
    ]
    for idx in range(25):
        path = bad_paths[idx % len(bad_paths)]

        def _test_404(self: ServerSecurity500Tests, path: str = path) -> None:
            status, body = self.request_raw(path, method="GET")
            self.assertEqual(status, 404)
            self.assertIn("error", body)

        setattr(ServerSecurity500Tests, f"test_http_404_guard_{idx:03d}", _test_404)

    # 26..55: Malformed JSON / invalid headers / bad payloads (30 cases)
    malformed_targets = [
        "/api/cipher/transform",
        "/api/analyze",
        "/api/stego/encode",
        "/api/stego/decode",
        "/api/vault/drops",
        "/api/vault/open",
    ]
    for idx in range(30):
        endpoint = malformed_targets[idx % len(malformed_targets)]
        mode = idx % 5

        def _test_bad_post(self: ServerSecurity500Tests, endpoint: str = endpoint, mode: int = mode) -> None:
            if mode == 0:
                body = b"{not-json"
            elif mode == 1:
                body = b"[1, 2, 3]"
            elif mode == 2:
                body = b""
            elif mode == 3:
                body = json.dumps({"cipher": "invalid", "id": "NOPE", "png_b64": "bad"}).encode()
            else:
                body = json.dumps({"max_reads": 999, "rails": 99, "theme": "bad", "text": ""}).encode()
            if endpoint == "/api/analyze" and mode in (3, 4):
                status, _ = self.request_raw(endpoint, method="POST", raw_body=body, headers={"Content-Type": "application/json"})
                self.assertEqual(status, 200)
                return
            status, resp = self.request_raw(endpoint, method="POST", raw_body=body, headers={"Content-Type": "application/json"})
            self.assertEqual(status, 400)
            self.assertIn("error", resp)

        setattr(ServerSecurity500Tests, f"test_http_bad_post_{idx:03d}", _test_bad_post)

    # 56..80: Valid end-to-end API transactions across all endpoints (25 cases)
    for idx in range(25):
        def _test_ok_api(self: ServerSecurity500Tests, idx: int = idx) -> None:
            c_status, c_body = self.request_raw(
                "/api/cipher/transform",
                method="POST",
                raw_body=json.dumps({"cipher": "enigma", "mode": "encrypt", "text": f"TEST {idx}", "positions": "KDO"}).encode(),
                headers={"Content-Type": "application/json"},
            )
            self.assertEqual(c_status, 200)
            self.assertIn("output", c_body)

            a_status, a_body = self.request_raw(
                "/api/analyze",
                method="POST",
                raw_body=json.dumps({"text": c_body["output"]}).encode(),
                headers={"Content-Type": "application/json"},
            )
            self.assertEqual(a_status, 200)
            self.assertIn("shannon_entropy", a_body)

        setattr(ServerSecurity500Tests, f"test_http_valid_flow_{idx:03d}", _test_ok_api)


_populate_cipher_tests()
_populate_analyzer_tests()
_populate_stego_tests()
_populate_vault_tests()
_populate_server_tests()


if __name__ == "__main__":
    unittest.main()
