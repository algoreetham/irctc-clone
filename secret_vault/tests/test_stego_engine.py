"""Tests for pure-Python PNG encoding/decoding and LSB steganography."""

import base64
import unittest

from secret_vault.backend.stego_engine import (
    PNG_SIGNATURE,
    decode_png_to_rgb,
    embed_secret_in_png,
    encode_rgb_png,
    extract_secret_from_png,
)


class StegoEngineTests(unittest.TestCase):
    def test_png_encode_and_decode_round_trip(self) -> None:
        rgb = bytes([10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120])
        png = encode_rgb_png(2, 2, rgb)
        self.assertTrue(png.startswith(PNG_SIGNATURE))
        w, h, recovered = decode_png_to_rgb(png)
        self.assertEqual((w, h), (2, 2))
        self.assertEqual(bytes(recovered), rgb)

    def test_stego_embed_and_extract_encrypted_and_plain(self) -> None:
        for theme in ("aurora", "starfield", "blueprint"):
            res = embed_secret_in_png(
                secret_text=f"Covert payload for {theme}",
                passphrase="owl",
                theme=theme,
            )
            extracted = extract_secret_from_png(res["stego_png_b64"], passphrase="owl")
            self.assertEqual(extracted["secret_text"], f"Covert payload for {theme}")
            self.assertTrue(extracted["encrypted"])

        plain_res = embed_secret_in_png("Unencrypted note", passphrase="", theme="aurora")
        plain_out = extract_secret_from_png(plain_res["stego_png_b64"], passphrase="")
        self.assertEqual(plain_out["secret_text"], "Unencrypted note")
        self.assertFalse(plain_out["encrypted"])

    def test_stego_wrong_passphrase_and_capacity_check(self) -> None:
        res = embed_secret_in_png("Top secret", passphrase="alpha", theme="starfield")
        with self.assertRaises(ValueError):
            extract_secret_from_png(res["stego_png_b64"], passphrase="beta")

        tiny_png = encode_rgb_png(2, 2, bytes(12))
        tiny_b64 = base64.b64encode(tiny_png).decode("ascii")
        with self.assertRaises(ValueError):
            embed_secret_in_png("Way too long for 12 bits", cover_png_b64=tiny_b64)


if __name__ == "__main__":
    unittest.main()
