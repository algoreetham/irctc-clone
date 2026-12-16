"""Tests for cryptography, Enigma rotor simulation, and entropy analysis."""

import unittest

from secret_vault.backend.crypto_engine import (
    aead_decrypt,
    aead_encrypt,
    analyze_text,
    enigma_transform,
    playfair_transform,
    rail_fence_transform,
    transform_cipher,
    vigenere_transform,
)


class CryptoEngineTests(unittest.TestCase):
    def test_aead_round_trip_and_tamper_detection(self) -> None:
        secret = "Meet at 0200Z — coords 37.7749°N 🔐"
        enc = aead_encrypt(secret, "vault-pass-42")
        dec = aead_decrypt(enc.output, "vault-pass-42")
        self.assertEqual(dec.output, secret)

        with self.assertRaises(ValueError):
            aead_decrypt(enc.output, "wrong-pass")

        tampered = enc.output[:-4] + ("AAAA" if not enc.output.endswith("AAAA") else "BBBB")
        with self.assertRaises(ValueError):
            aead_decrypt(tampered, "vault-pass-42")

    def test_enigma_reciprocity_and_double_stepping(self) -> None:
        plaintext = "ATTACK AT DAWN WITH FIVE ROTORS"
        enc = enigma_transform(
            plaintext,
            rotors=["I", "II", "III"],
            positions="ADU",
            reflector="B",
            plugboard="AB CD EF",
        )
        self.assertNotEqual(enc.output, plaintext)
        # Verify right rotor notch (V) triggers middle rotor (E) which triggers double-step on next key.
        self.assertEqual(enc.trace[0]["pos_after"], "ADV")
        self.assertEqual(enc.trace[1]["pos_after"], "AEW")
        self.assertEqual(enc.trace[2]["pos_after"], "BFX")

        dec = enigma_transform(
            enc.output,
            mode="decrypt",
            rotors=["I", "II", "III"],
            positions="ADU",
            reflector="B",
            plugboard="AB CD EF",
        )
        self.assertEqual(dec.output, plaintext)

    def test_classical_ciphers_round_trip(self) -> None:
        vig_enc = vigenere_transform("Secret Message 123!", "NOCTURNE", mode="encrypt")
        vig_dec = vigenere_transform(vig_enc.output, "NOCTURNE", mode="decrypt")
        self.assertEqual(vig_dec.output, "Secret Message 123!")

        pf_enc = playfair_transform("HIDE THE GOLD", "MONARCHY", mode="encrypt")
        pf_dec = playfair_transform(pf_enc.output, "MONARCHY", mode="decrypt")
        self.assertEqual(pf_dec.output.replace(" ", ""), "HIDETHEGOLDX")

        rf_enc = rail_fence_transform("WE ARE DISCOVERED RUN", rails=4, mode="encrypt")
        rf_dec = rail_fence_transform(rf_enc.output, rails=4, mode="decrypt")
        self.assertEqual(rf_dec.output, "WE ARE DISCOVERED RUN")

    def test_unified_dispatcher_and_entropy_caesar_cracker(self) -> None:
        res = transform_cipher(
            {"cipher": "vigenere", "mode": "encrypt", "text": "HELLO", "key": "KEY"}
        )
        self.assertEqual(res["output"], "RIJVS")

        caesar_text = "WKH TXLFN EURZQ IRA MXPSV RYHU WKH ODCB GRJ. VHFUHW VLJQDO GHWHFWHG."
        analysis = analyze_text(caesar_text)
        self.assertGreater(analysis["shannon_entropy"], 3.0)
        self.assertGreater(analysis["index_of_coincidence"], 0.04)
        self.assertEqual(analysis["caesar_candidates"][0]["shift"], 3)
        self.assertIn("THE QUICK BROWN FOX", analysis["caesar_candidates"][0]["preview"])


if __name__ == "__main__":
    unittest.main()
