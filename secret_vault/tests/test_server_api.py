"""End-to-end HTTP API tests against an ephemeral test server."""

import json
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from pathlib import Path

from secret_vault.backend.server import create_server


class ServerApiTests(unittest.TestCase):
    def setUp(self) -> None:
        self._tmpdir = tempfile.TemporaryDirectory()
        db_path = Path(self._tmpdir.name) / "test_vault.db"
        self.server = create_server(host="127.0.0.1", port=0, db_path=db_path)
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self._tmpdir.cleanup()

    def _req(self, path: str, payload: dict | None = None) -> tuple[int, dict]:
        url = f"http://127.0.0.1:{self.port}{path}"
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        headers = {"Content-Type": "application/json"} if payload is not None else {}
        req = urllib.request.Request(url, data=data, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_full_api_workflow(self) -> None:
        status, health = self._req("/api/health")
        self.assertEqual(status, 200)
        self.assertEqual(health["status"], "ok")

        status, enc = self._req(
            "/api/cipher/transform",
            {"cipher": "aead", "mode": "encrypt", "text": "hello world", "key": "secret"},
        )
        self.assertEqual(status, 200)
        status, dec = self._req(
            "/api/cipher/transform",
            {"cipher": "aead", "mode": "decrypt", "text": enc["output"], "key": "secret"},
        )
        self.assertEqual(status, 200)
        self.assertEqual(dec["output"], "hello world")

        status, stego = self._req(
            "/api/stego/encode",
            {"secret_text": "pixel payload", "passphrase": "key", "theme": "blueprint"},
        )
        self.assertEqual(status, 200)
        status, unhide = self._req(
            "/api/stego/decode",
            {"png_b64": stego["stego_png_b64"], "passphrase": "key"},
        )
        self.assertEqual(status, 200)
        self.assertEqual(unhide["secret_text"], "pixel payload")

        status, cap = self._req(
            "/api/vault/drops",
            {"codename": "ALPHA", "secret_text": "burn me", "passphrase": "p", "max_reads": 1},
        )
        self.assertEqual(status, 201)
        status, opened = self._req("/api/vault/open", {"id": cap["id"], "passphrase": "p"})
        self.assertEqual(status, 200)
        self.assertTrue(opened["burned"])

        status, manifest = self._req("/api/code/manifest")
        self.assertEqual(status, 200)
        self.assertGreater(manifest["file_count"], 5)

        with urllib.request.urlopen(f"http://127.0.0.1:{self.port}/", timeout=5) as html_resp:
            self.assertEqual(html_resp.status, 200)
            self.assertIn(b"Nocturne Vault", html_resp.read())


if __name__ == "__main__":
    unittest.main()
