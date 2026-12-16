"""Pure-Python PNG encoder/decoder and LSB steganography studio."""

from __future__ import annotations

import base64
import math
import secrets
import struct
import zlib
from typing import Any

from .crypto_engine import aead_decrypt, aead_encrypt

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
STEGO_MAGIC = b"NVST"


def _png_chunk(chunk_type: bytes, data: bytes) -> bytes:
    crc = zlib.crc32(chunk_type + data) & 0xFFFFFFFF
    return struct.pack(">I", len(data)) + chunk_type + data + struct.pack(">I", crc)


def encode_rgb_png(width: int, height: int, rgb: bytes) -> bytes:
    """Encode raw RGB byte array (width * height * 3) into a valid PNG."""
    expected = width * height * 3
    if len(rgb) != expected:
        raise ValueError(f"Expected {expected} RGB bytes, got {len(rgb)}.")
    stride = width * 3
    scanlines = bytearray()
    for y in range(height):
        scanlines.append(0)
        start = y * stride
        scanlines.extend(rgb[start : start + stride])

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    idat = zlib.compress(bytes(scanlines), level=6)
    return PNG_SIGNATURE + _png_chunk(b"IHDR", ihdr) + _png_chunk(b"IDAT", idat) + _png_chunk(b"IEND", b"")


def _paeth_predictor(a: int, b: int, c: int) -> int:
    p = a + b - c
    pa = abs(p - a)
    pb = abs(p - b)
    pc = abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    if pb <= pc:
        return b
    return c


def decode_png_to_rgb(png_bytes: bytes) -> tuple[int, int, bytearray]:
    """Decode an 8-bit RGB or RGBA PNG into (width, height, RGB bytearray)."""
    if not png_bytes.startswith(PNG_SIGNATURE):
        raise ValueError("Input is not a valid PNG signature.")

    pos = len(PNG_SIGNATURE)
    width = height = color_type = bit_depth = 0
    idat_parts: list[bytes] = []

    while pos + 8 <= len(png_bytes):
        length = struct.unpack(">I", png_bytes[pos : pos + 4])[0]
        chunk_type = png_bytes[pos + 4 : pos + 8]
        data_start = pos + 8
        data_end = data_start + length
        if data_end + 4 > len(png_bytes):
            raise ValueError("Truncated PNG chunk.")
        data = png_bytes[data_start:data_end]
        crc_actual = struct.unpack(">I", png_bytes[data_end : data_end + 4])[0]
        crc_expected = zlib.crc32(chunk_type + data) & 0xFFFFFFFF
        if crc_actual != crc_expected:
            raise ValueError(f"Corrupt PNG CRC in chunk {chunk_type!r}.")
        pos = data_end + 4

        if chunk_type == b"IHDR":
            width, height, bit_depth, color_type, comp, filt, interlace = struct.unpack(">IIBBBBB", data)
            if bit_depth != 8 or color_type not in (2, 6) or comp != 0 or filt != 0 or interlace != 0:
                raise ValueError("Only non-interlaced 8-bit RGB/RGBA PNG images are supported.")
        elif chunk_type == b"IDAT":
            idat_parts.append(data)
        elif chunk_type == b"IEND":
            break

    if width == 0 or height == 0 or not idat_parts:
        raise ValueError("Incomplete PNG image data.")

    bpp = 3 if color_type == 2 else 4
    stride = width * bpp
    raw_decompressed = zlib.decompress(b"".join(idat_parts))
    if len(raw_decompressed) != height * (stride + 1):
        raise ValueError("Unexpected PNG scanline length.")

    recon = bytearray(height * stride)
    prev_row = bytearray(stride)
    for y in range(height):
        row_offset = y * (stride + 1)
        filt_type = raw_decompressed[row_offset]
        src_row = raw_decompressed[row_offset + 1 : row_offset + 1 + stride]
        cur_row = bytearray(stride)
        for x in range(stride):
            left = cur_row[x - bpp] if x >= bpp else 0
            up = prev_row[x]
            up_left = prev_row[x - bpp] if x >= bpp else 0
            val = src_row[x]
            if filt_type == 0:
                cur_row[x] = val
            elif filt_type == 1:
                cur_row[x] = (val + left) & 0xFF
            elif filt_type == 2:
                cur_row[x] = (val + up) & 0xFF
            elif filt_type == 3:
                cur_row[x] = (val + ((left + up) >> 1)) & 0xFF
            elif filt_type == 4:
                cur_row[x] = (val + _paeth_predictor(left, up, up_left)) & 0xFF
            else:
                raise ValueError(f"Unsupported PNG filter type {filt_type}.")
        recon[y * stride : (y + 1) * stride] = cur_row
        prev_row = cur_row

    if bpp == 3:
        return width, height, recon

    rgb = bytearray(width * height * 3)
    for idx in range(width * height):
        rgb[idx * 3 : idx * 3 + 3] = recon[idx * 4 : idx * 4 + 3]
    return width, height, rgb


def generate_cover_rgb(theme: str = "aurora", width: int = 240, height: int = 160) -> bytearray:
    """Generate a procedural covert PNG cover image in pure Python."""
    theme = theme.lower()
    if theme not in {"aurora", "starfield", "blueprint"}:
        raise ValueError("Theme must be 'aurora', 'starfield', or 'blueprint'.")

    rgb = bytearray(width * height * 3)
    seed = secrets.randbelow(1000)

    if theme == "aurora":
        for y in range(height):
            ny = y / height
            for x in range(width):
                nx = x / width
                wave = math.sin(nx * 7.0 + seed * 0.1) * math.cos(ny * 5.0 - nx * 3.0)
                glow = 0.5 + 0.5 * math.sin(nx * 11.0 + ny * 4.0 + wave * 2.4)
                r = int(12 + 34 * (1 - ny) + 46 * (glow ** 2))
                g = int(26 + 145 * glow * (1 - abs(ny - 0.45)))
                b = int(58 + 135 * (0.4 + 0.6 * glow) * (1 - ny * 0.4))
                pos = (y * width + x) * 3
                rgb[pos], rgb[pos + 1], rgb[pos + 2] = min(255, r), min(255, g), min(255, b)
    elif theme == "blueprint":
        for y in range(height):
            for x in range(width):
                major = (x % 32 == 0) or (y % 32 == 0)
                minor = (x % 8 == 0) or (y % 8 == 0)
                diag = abs((x - width // 2) - (y - height // 2)) <= 1
                if major or diag:
                    r, g, b = 56, 189, 248
                elif minor:
                    r, g, b = 18, 56, 98
                else:
                    r, g, b = 9, 24, 48
                pos = (y * width + x) * 3
                rgb[pos], rgb[pos + 1], rgb[pos + 2] = r, g, b
    else:
        for y in range(height):
            for x in range(width):
                nebula = 0.5 + 0.5 * math.sin((x + seed) * 0.04) * math.cos(y * 0.05)
                pos = (y * width + x) * 3
                rgb[pos] = int(8 + 26 * nebula)
                rgb[pos + 1] = int(12 + 22 * nebula)
                rgb[pos + 2] = int(24 + 54 * nebula)
        for _ in range((width * height) // 75):
            sx = secrets.randbelow(width)
            sy = secrets.randbelow(height)
            brightness = 175 + secrets.randbelow(81)
            pos = (sy * width + sx) * 3
            rgb[pos], rgb[pos + 1], rgb[pos + 2] = brightness, brightness, min(255, brightness + 20)

    return rgb


def _bytes_to_bits(data: bytes) -> list[int]:
    bits: list[int] = []
    for byte in data:
        for shift in range(7, -1, -1):
            bits.append((byte >> shift) & 1)
    return bits


def _bits_to_bytes(bits: list[int]) -> bytes:
    out = bytearray()
    for i in range(0, len(bits) - (len(bits) % 8), 8):
        byte = 0
        for b in bits[i : i + 8]:
            byte = (byte << 1) | b
        out.append(byte)
    return bytes(out)


def _build_lsb_diff_png(width: int, height: int, before: bytearray, after: bytearray) -> bytes:
    diff = bytearray(len(before))
    for i in range(0, len(before), 3):
        changed = (
            (before[i] ^ after[i]) & 1
            or (before[i + 1] ^ after[i + 1]) & 1
            or (before[i + 2] ^ after[i + 2]) & 1
        )
        if changed:
            diff[i], diff[i + 1], diff[i + 2] = 52, 211, 153
        else:
            diff[i] = after[i] // 4
            diff[i + 1] = after[i + 1] // 4
            diff[i + 2] = after[i + 2] // 4
    return encode_rgb_png(width, height, bytes(diff))


def embed_secret_in_png(
    secret_text: str,
    passphrase: str = "",
    theme: str = "aurora",
    cover_png_b64: str | None = None,
) -> dict[str, Any]:
    """Embed an optionally AEAD-encrypted secret payload into PNG pixel LSBs."""
    if not secret_text:
        raise ValueError("Secret payload cannot be empty.")

    if passphrase:
        encrypted = aead_encrypt(secret_text, passphrase)
        flags = 1
        payload_bytes = encrypted.output.encode("ascii")
    else:
        flags = 0
        payload_bytes = secret_text.encode("utf-8")

    frame = STEGO_MAGIC + struct.pack(">BI", flags, len(payload_bytes)) + payload_bytes
    bits = _bytes_to_bits(frame)

    if cover_png_b64:
        raw_png = base64.b64decode(cover_png_b64.split(",")[-1])
        width, height, original_rgb = decode_png_to_rgb(raw_png)
    else:
        width, height = 240, 160
        original_rgb = generate_cover_rgb(theme=theme, width=width, height=height)

    capacity_bits = len(original_rgb)
    if len(bits) > capacity_bits:
        raise ValueError(
            f"Payload requires {len(bits)} bits, exceeding image capacity ({capacity_bits} bits)."
        )

    stego_rgb = bytearray(original_rgb)
    for idx, bit in enumerate(bits):
        stego_rgb[idx] = (stego_rgb[idx] & 0xFE) | bit

    stego_png = encode_rgb_png(width, height, bytes(stego_rgb))
    diff_png = _build_lsb_diff_png(width, height, original_rgb, stego_rgb)

    return {
        "width": width,
        "height": height,
        "encrypted": bool(flags),
        "payload_bytes": len(payload_bytes),
        "bits_used": len(bits),
        "capacity_bits": capacity_bits,
        "utilization_pct": round((len(bits) / capacity_bits) * 100, 2),
        "stego_png_b64": base64.b64encode(stego_png).decode("ascii"),
        "diff_png_b64": base64.b64encode(diff_png).decode("ascii"),
    }


def extract_secret_from_png(png_b64: str, passphrase: str = "") -> dict[str, Any]:
    """Extract and optionally AEAD-decrypt a hidden payload from a stego PNG."""
    try:
        raw_png = base64.b64decode(png_b64.split(",")[-1])
    except Exception as exc:
        raise ValueError("Invalid base64 PNG data.") from exc

    width, height, rgb = decode_png_to_rgb(raw_png)
    header_bits = [rgb[i] & 1 for i in range(9 * 8)]
    header = _bits_to_bytes(header_bits)
    if header[:4] != STEGO_MAGIC:
        raise ValueError("No Nocturne Vault steganographic header found in this image.")

    flags, payload_len = struct.unpack(">BI", header[4:9])
    total_bits = (9 + payload_len) * 8
    if total_bits > len(rgb):
        raise ValueError("Embedded payload length exceeds image pixel capacity.")

    payload_bits = [rgb[i] & 1 for i in range(9 * 8, total_bits)]
    payload_bytes = _bits_to_bytes(payload_bits)

    if flags == 1:
        if not passphrase:
            raise ValueError("This stego image is AEAD-encrypted; provide the passphrase.")
        decrypted = aead_decrypt(payload_bytes.decode("ascii"), passphrase)
        secret_text = decrypted.output
    elif flags == 0:
        secret_text = payload_bytes.decode("utf-8")
    else:
        raise ValueError(f"Unsupported stego payload flag {flags}.")

    return {
        "width": width,
        "height": height,
        "encrypted": flags == 1,
        "payload_bytes": payload_len,
        "secret_text": secret_text,
    }
