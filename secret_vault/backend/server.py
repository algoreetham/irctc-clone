"""HTTP server, static file router, and REST API for Nocturne Vault."""

from __future__ import annotations

import argparse
import json
import mimetypes
from dataclasses import dataclass
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

from .crypto_engine import analyze_text, transform_cipher
from .stego_engine import embed_secret_in_png, extract_secret_from_png
from .vault_store import VaultStore

PACKAGE_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_WEB_DIR = PACKAGE_ROOT / "web"
DEFAULT_DB_PATH = PACKAGE_ROOT / "data" / "nocturne_vault.db"
MAX_BODY_BYTES = 2 * 1024 * 1024


@dataclass
class AppContext:
    """Shared server state injected into HTTP request handlers."""

    vault: VaultStore
    web_dir: Path
    project_root: Path


def build_code_manifest(project_root: Path) -> dict[str, Any]:
    """Collect live file tree, line counts, and contents for the in-app Code Tour."""
    files: list[dict[str, Any]] = []
    total_lines = 0
    allowed_suffixes = {".py", ".js", ".html", ".css", ".md"}
    for path in sorted(project_root.rglob("*")):
        if not path.is_file() or path.suffix not in allowed_suffixes:
            continue
        if "__pycache__" in path.parts or "data" in path.parts:
            continue
        rel = path.relative_to(project_root).as_posix()
        content = path.read_text(encoding="utf-8")
        lines = len(content.splitlines())
        total_lines += lines
        files.append(
            {
                "path": rel,
                "lines": lines,
                "bytes": path.stat().st_size,
                "language": path.suffix.lstrip("."),
                "content": content,
            }
        )
    return {"file_count": len(files), "total_lines": total_lines, "files": files}


def make_handler(ctx: AppContext) -> type[BaseHTTPRequestHandler]:
    """Create a request handler class bound to an AppContext."""

    class VaultRequestHandler(BaseHTTPRequestHandler):
        server_version = "NocturneVault/1.0"

        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            return

        def _send_json(self, status: int, payload: dict[str, Any]) -> None:
            body = json.dumps(payload).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)

        def _read_json_body(self) -> dict[str, Any]:
            length_hdr = self.headers.get("Content-Length", "0")
            try:
                length = int(length_hdr)
            except ValueError as exc:
                raise ValueError("Invalid Content-Length header.") from exc
            if length <= 0 or length > MAX_BODY_BYTES:
                raise ValueError("Request body must be between 1 byte and 2 MB.")
            raw = self.rfile.read(length)
            try:
                parsed = json.loads(raw.decode("utf-8"))
            except Exception as exc:
                raise ValueError("Invalid JSON request body.") from exc
            if not isinstance(parsed, dict):
                raise ValueError("JSON body must be an object.")
            return parsed

        def _serve_static(self, url_path: str) -> None:
            rel = "index.html" if url_path in {"/", ""} else url_path.lstrip("/")
            candidate = (ctx.web_dir / rel).resolve()
            web_root = ctx.web_dir.resolve()
            if not str(candidate).startswith(str(web_root)) or not candidate.is_file():
                self._send_json(HTTPStatus.NOT_FOUND, {"error": f"Asset '{rel}' not found."})
                return

            mime, _ = mimetypes.guess_type(str(candidate))
            data = candidate.read_bytes()
            self.send_response(HTTPStatus.OK)
            self.send_header("Content-Type", f"{mime or 'application/octet-stream'}; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self) -> None:
            parsed = urlparse(self.path)
            path = parsed.path

            if path == "/api/health":
                self._send_json(HTTPStatus.OK, {"status": "ok", "service": "nocturne-vault"})
                return
            if path == "/api/vault/drops":
                self._send_json(
                    HTTPStatus.OK,
                    {
                        "capsules": ctx.vault.list_capsules(),
                        "audit": ctx.vault.get_audit_log(),
                    },
                )
                return
            if path == "/api/code/manifest":
                self._send_json(HTTPStatus.OK, build_code_manifest(ctx.project_root))
                return
            if path.startswith("/api/"):
                self._send_json(HTTPStatus.NOT_FOUND, {"error": f"Unknown endpoint '{path}'."})
                return
            self._serve_static(path)

        def do_POST(self) -> None:
            parsed = urlparse(self.path)
            path = parsed.path
            try:
                body = self._read_json_body()
                if path == "/api/cipher/transform":
                    self._send_json(HTTPStatus.OK, transform_cipher(body))
                elif path == "/api/analyze":
                    self._send_json(HTTPStatus.OK, analyze_text(str(body.get("text", ""))))
                elif path == "/api/stego/encode":
                    result = embed_secret_in_png(
                        secret_text=str(body.get("secret_text", "")),
                        passphrase=str(body.get("passphrase", "")),
                        theme=str(body.get("theme", "aurora")),
                        cover_png_b64=body.get("cover_png_b64"),
                    )
                    self._send_json(HTTPStatus.OK, result)
                elif path == "/api/stego/decode":
                    result = extract_secret_from_png(
                        png_b64=str(body.get("png_b64", "")),
                        passphrase=str(body.get("passphrase", "")),
                    )
                    self._send_json(HTTPStatus.OK, result)
                elif path == "/api/vault/drops":
                    created = ctx.vault.create_capsule(
                        codename=str(body.get("codename", "")),
                        secret_text=str(body.get("secret_text", "")),
                        passphrase=str(body.get("passphrase", "")),
                        max_reads=int(body.get("max_reads", 1)),
                        ttl_minutes=int(body.get("ttl_minutes", 60)),
                    )
                    self._send_json(HTTPStatus.CREATED, created)
                elif path == "/api/vault/open":
                    opened = ctx.vault.open_capsule(
                        capsule_id=str(body.get("id", "")),
                        passphrase=str(body.get("passphrase", "")),
                    )
                    self._send_json(HTTPStatus.OK, opened)
                else:
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": f"Unknown endpoint '{path}'."})
            except ValueError as exc:
                self._send_json(HTTPStatus.BAD_REQUEST, {"error": str(exc)})
            except Exception as exc:  # pragma: no cover - defensive fallback
                self._send_json(HTTPStatus.INTERNAL_SERVER_ERROR, {"error": str(exc)})

    return VaultRequestHandler


def create_server(
    host: str = "127.0.0.1",
    port: int = 8765,
    db_path: Path | None = None,
    web_dir: Path | None = None,
) -> ThreadingHTTPServer:
    """Instantiate a configured ThreadingHTTPServer for Nocturne Vault."""
    ctx = AppContext(
        vault=VaultStore(db_path or DEFAULT_DB_PATH),
        web_dir=web_dir or DEFAULT_WEB_DIR,
        project_root=PACKAGE_ROOT,
    )
    return ThreadingHTTPServer((host, port), make_handler(ctx))


def main() -> None:
    parser = argparse.ArgumentParser(description="Run the Nocturne Vault web server.")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    args = parser.parse_args()

    server = create_server(host=args.host, port=args.port)
    print(f"Nocturne Vault listening on http://{args.host}:{args.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
