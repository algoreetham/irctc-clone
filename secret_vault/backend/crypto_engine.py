"""Cryptography, classical rotor machines, and signal-entropy analysis engine."""

from __future__ import annotations

import base64
import hashlib
import hmac
import math
import secrets
from collections import Counter
from dataclasses import dataclass
from typing import Any

ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
ENIGMA_ROTORS: dict[str, tuple[str, str]] = {
    "I": ("EKMFLGDQVZNTOWYHXUSPAIBRCJ", "Q"),
    "II": ("AJDKSIRUXBLHWTMCQGZNPYFVOE", "E"),
    "III": ("BDFHJLCPRTXVZNYEIWGAKMUSQO", "V"),
    "IV": ("ESOVPZJAYQUIRHXLNFTGKDCMWB", "J"),
    "V": ("VZBRGITYUPSDNHLXAWMJQOFECK", "Z"),
}
ENIGMA_REFLECTORS: dict[str, str] = {
    "B": "YRUHQSLDPXNGOKMIEBFZCWVJAT",
    "C": "FVPJIAOYEDRZXWGCTKUQSBNMHL",
}
ENGLISH_FREQ: dict[str, float] = {
    "A": 8.167, "B": 1.492, "C": 2.782, "D": 4.253, "E": 12.702,
    "F": 2.228, "G": 2.015, "H": 6.094, "I": 6.966, "J": 0.153,
    "K": 0.772, "L": 4.025, "M": 2.406, "N": 6.749, "O": 7.507,
    "P": 1.929, "Q": 0.095, "R": 5.987, "S": 6.327, "T": 9.056,
    "U": 2.758, "V": 0.978, "W": 2.360, "X": 0.150, "Y": 1.974,
    "Z": 0.074,
}

_AEAD_VERSION = b"\x01"
_KDF_ITERATIONS = 120_000


@dataclass(frozen=True)
class CipherResult:
    """Standardized response payload from any cipher transform."""

    cipher: str
    mode: str
    output: str
    trace: list[dict[str, Any]]
    metadata: dict[str, Any]

    def to_dict(self) -> dict[str, Any]:
        return {
            "cipher": self.cipher,
            "mode": self.mode,
            "output": self.output,
            "trace": self.trace,
            "metadata": self.metadata,
        }


def _derive_aead_keys(passphrase: str, salt: bytes) -> tuple[bytes, bytes]:
    if not passphrase:
        raise ValueError("Passphrase is required for authenticated encryption.")
    master = hashlib.pbkdf2_hmac(
        "sha256", passphrase.encode("utf-8"), salt, _KDF_ITERATIONS, dklen=32
    )
    enc_key = hmac.new(master, b"nocturne-enc-v1", hashlib.sha256).digest()
    mac_key = hmac.new(master, b"nocturne-mac-v1", hashlib.sha256).digest()
    return enc_key, mac_key


def _ctr_keystream(enc_key: bytes, nonce: bytes, length: int) -> bytes:
    blocks: list[bytes] = []
    counter = 0
    while sum(len(b) for b in blocks) < length:
        block_input = nonce + counter.to_bytes(8, "big")
        blocks.append(hmac.new(enc_key, block_input, hashlib.sha256).digest())
        counter += 1
    return b"".join(blocks)[:length]


def _xor_bytes(data: bytes, mask: bytes) -> bytes:
    return bytes(a ^ b for a, b in zip(data, mask))


def aead_encrypt(plaintext: str, passphrase: str) -> CipherResult:
    """Encrypt UTF-8 text with PBKDF2-HMAC-SHA256, CTR stream, and Encrypt-then-MAC."""
    raw = plaintext.encode("utf-8")
    salt = secrets.token_bytes(16)
    nonce = secrets.token_bytes(16)
    enc_key, mac_key = _derive_aead_keys(passphrase, salt)
    stream = _ctr_keystream(enc_key, nonce, len(raw))
    ciphertext = _xor_bytes(raw, stream)
    envelope_body = _AEAD_VERSION + salt + nonce + ciphertext
    tag = hmac.new(mac_key, envelope_body, hashlib.sha256).digest()
    token = base64.urlsafe_b64encode(envelope_body + tag).decode("ascii")
    trace = [
        {"stage": "PBKDF2-HMAC-SHA256", "detail": f"{_KDF_ITERATIONS} rounds, salt={salt.hex()[:12]}..."},
        {"stage": "Key Separation", "detail": "Derived independent enc_key & mac_key via HMAC labels"},
        {"stage": "SHA-256 CTR Stream", "detail": f"nonce={nonce.hex()[:12]}..., {len(raw)} bytes XORed"},
        {"stage": "HMAC-SHA256 Tag", "detail": f"tag={tag.hex()[:16]}... (Encrypt-then-MAC)"},
    ]
    return CipherResult(
        cipher="aead",
        mode="encrypt",
        output=token,
        trace=trace,
        metadata={"bytes_in": len(raw), "token_chars": len(token), "kdf_iterations": _KDF_ITERATIONS},
    )


def aead_decrypt(token: str, passphrase: str) -> CipherResult:
    """Verify HMAC tag in constant time and decrypt an AEAD token."""
    try:
        raw_envelope = base64.urlsafe_b64decode(token.strip().encode("ascii"))
    except Exception as exc:
        raise ValueError("Invalid base64url ciphertext envelope.") from exc

    min_len = 1 + 16 + 16 + 32
    if len(raw_envelope) < min_len or raw_envelope[:1] != _AEAD_VERSION:
        raise ValueError("Malformed or unsupported ciphertext envelope.")

    salt = raw_envelope[1:17]
    nonce = raw_envelope[17:33]
    ciphertext = raw_envelope[33:-32]
    provided_tag = raw_envelope[-32:]
    enc_key, mac_key = _derive_aead_keys(passphrase, salt)
    expected_tag = hmac.new(mac_key, raw_envelope[:-32], hashlib.sha256).digest()
    if not hmac.compare_digest(provided_tag, expected_tag):
        raise ValueError("Authentication failed: wrong passphrase or tampered ciphertext.")

    stream = _ctr_keystream(enc_key, nonce, len(ciphertext))
    plaintext = _xor_bytes(ciphertext, stream).decode("utf-8")
    trace = [
        {"stage": "Envelope Parse", "detail": f"salt={salt.hex()[:12]}..., nonce={nonce.hex()[:12]}..."},
        {"stage": "HMAC Verify", "detail": "Constant-time tag comparison succeeded"},
        {"stage": "CTR Decrypt", "detail": f"Recovered {len(ciphertext)} UTF-8 bytes"},
    ]
    return CipherResult(
        cipher="aead",
        mode="decrypt",
        output=plaintext,
        trace=trace,
        metadata={"bytes_out": len(plaintext.encode("utf-8")), "verified": True},
    )


def _parse_plugboard(plugboard_str: str) -> dict[str, str]:
    mapping: dict[str, str] = {}
    tokens = [tok.strip().upper() for tok in plugboard_str.replace(",", " ").split() if tok.strip()]
    for pair in tokens:
        if len(pair) != 2 or not pair.isalpha() or pair[0] == pair[1]:
            raise ValueError(f"Invalid plugboard pair '{pair}'. Use two distinct letters like 'AB CD'.")
        a, b = pair[0], pair[1]
        if a in mapping or b in mapping:
            raise ValueError(f"Duplicate letter in plugboard pair '{pair}'.")
        mapping[a] = b
        mapping[b] = a
    return mapping


def _step_enigma_rotors(
    positions: list[int], notches: tuple[int, int, int]
) -> list[int]:
    left, middle, right = positions
    _, middle_notch, right_notch = notches
    # Authentic Enigma double-stepping: middle steps when it is on its own notch OR right hits notch.
    middle_at_notch = middle == middle_notch
    right_at_notch = right == right_notch
    if middle_at_notch:
        left = (left + 1) % 26
        middle = (middle + 1) % 26
    elif right_at_notch:
        middle = (middle + 1) % 26
    right = (right + 1) % 26
    return [left, middle, right]


def _pass_rotor_forward(idx: int, wiring: str, pos: int) -> int:
    shifted = (idx + pos) % 26
    mapped = ALPHABET.index(wiring[shifted])
    return (mapped - pos) % 26


def _pass_rotor_backward(idx: int, wiring: str, pos: int) -> int:
    shifted = (idx + pos) % 26
    mapped = wiring.index(ALPHABET[shifted])
    return (mapped - pos) % 26


def enigma_transform(
    text: str,
    mode: str = "encrypt",
    rotors: list[str] | None = None,
    positions: str = "AAA",
    reflector: str = "B",
    plugboard: str = "",
) -> CipherResult:
    """Run an authentic 3-rotor Enigma machine (symmetric for encrypt/decrypt)."""
    rotor_names = rotors or ["I", "II", "III"]
    if len(rotor_names) != 3 or any(r not in ENIGMA_ROTORS for r in rotor_names):
        raise ValueError("Specify exactly 3 valid rotors from I, II, III, IV, V.")
    if reflector not in ENIGMA_REFLECTORS:
        raise ValueError("Reflector must be 'B' or 'C'.")
    clean_pos = positions.strip().upper()
    if len(clean_pos) != 3 or not clean_pos.isalpha():
        raise ValueError("Initial rotor positions must be 3 letters (e.g. 'KDO').")

    plug_map = _parse_plugboard(plugboard)
    wirings = [ENIGMA_ROTORS[name][0] for name in rotor_names]
    notches = tuple(ALPHABET.index(ENIGMA_ROTORS[name][1]) for name in rotor_names)
    reflector_wiring = ENIGMA_REFLECTORS[reflector]
    state = [ALPHABET.index(ch) for ch in clean_pos]

    output_chars: list[str] = []
    trace: list[dict[str, Any]] = []

    for raw_ch in text:
        upper = raw_ch.upper()
        if upper not in ALPHABET:
            output_chars.append(raw_ch)
            continue

        pos_before = "".join(ALPHABET[i] for i in state)
        state = _step_enigma_rotors(state, (notches[0], notches[1], notches[2]))
        pos_after = "".join(ALPHABET[i] for i in state)

        ch_in = plug_map.get(upper, upper)
        sig = ALPHABET.index(ch_in)
        fwd_path: list[str] = []
        for idx_r in (2, 1, 0):
            sig = _pass_rotor_forward(sig, wirings[idx_r], state[idx_r])
            fwd_path.append(ALPHABET[sig])

        sig = ALPHABET.index(reflector_wiring[sig])
        reflected = ALPHABET[sig]

        rev_path: list[str] = []
        for idx_r in (0, 1, 2):
            sig = _pass_rotor_backward(sig, wirings[idx_r], state[idx_r])
            rev_path.append(ALPHABET[sig])

        out_ch = plug_map.get(ALPHABET[sig], ALPHABET[sig])
        output_chars.append(out_ch if raw_ch.isupper() or not raw_ch.islower() else out_ch.lower())

        if len(trace) < 48:
            trace.append(
                {
                    "input": upper,
                    "plug_in": ch_in,
                    "pos_before": pos_before,
                    "pos_after": pos_after,
                    "forward": fwd_path,
                    "reflector": reflected,
                    "backward": rev_path,
                    "output": out_ch,
                }
            )

    return CipherResult(
        cipher="enigma",
        mode=mode,
        output="".join(output_chars),
        trace=trace,
        metadata={
            "rotors": rotor_names,
            "reflector": reflector,
            "start_positions": clean_pos,
            "end_positions": "".join(ALPHABET[i] for i in state),
            "plugboard_pairs": len(plug_map) // 2,
        },
    )


def vigenere_transform(text: str, key: str, mode: str = "encrypt") -> CipherResult:
    """Encrypt or decrypt alphabetic characters with a repeating Vigenere key."""
    letters = [c.upper() for c in key if c.isalpha()]
    if not letters:
        raise ValueError("Vigenere key must contain at least one letter.")

    direction = 1 if mode == "encrypt" else -1
    out: list[str] = []
    trace: list[dict[str, Any]] = []
    key_idx = 0

    for raw_ch in text:
        upper = raw_ch.upper()
        if upper not in ALPHABET:
            out.append(raw_ch)
            continue
        k_ch = letters[key_idx % len(letters)]
        shift = ALPHABET.index(k_ch) * direction
        res_ch = ALPHABET[(ALPHABET.index(upper) + shift) % 26]
        out.append(res_ch if raw_ch.isupper() else res_ch.lower())
        if len(trace) < 48:
            trace.append({"input": upper, "key_char": k_ch, "shift": shift, "output": res_ch})
        key_idx += 1

    return CipherResult(
        cipher="vigenere",
        mode=mode,
        output="".join(out),
        trace=trace,
        metadata={"key": "".join(letters), "key_length": len(letters)},
    )


def _build_playfair_square(key: str) -> tuple[list[list[str]], dict[str, tuple[int, int]]]:
    seen: list[str] = []
    for ch in (key.upper() + ALPHABET):
        normalized = "I" if ch == "J" else ch
        if normalized in ALPHABET and normalized not in seen:
            seen.append(normalized)
    grid = [seen[r * 5 : (r + 1) * 5] for r in range(5)]
    coords = {grid[r][c]: (r, c) for r in range(5) for c in range(5)}
    return grid, coords


def _prepare_playfair_digraphs(text: str) -> list[tuple[str, str]]:
    clean = ["I" if c == "J" else c for c in text.upper() if c in ALPHABET]
    digraphs: list[tuple[str, str]] = []
    i = 0
    while i < len(clean):
        a = clean[i]
        if i + 1 < len(clean) and clean[i + 1] != a:
            digraphs.append((a, clean[i + 1]))
            i += 2
        else:
            filler = "Z" if a == "X" else "X"
            digraphs.append((a, filler))
            i += 1
    return digraphs


def playfair_transform(text: str, key: str, mode: str = "encrypt") -> CipherResult:
    """Encrypt or decrypt digraphs using a 5x5 Playfair key square."""
    if not any(c.isalpha() for c in key):
        raise ValueError("Playfair key must contain at least one letter.")
    grid, coords = _build_playfair_square(key)
    shift = 1 if mode == "encrypt" else -1

    if mode == "encrypt":
        digraphs = _prepare_playfair_digraphs(text)
    else:
        clean = ["I" if c == "J" else c for c in text.upper() if c in ALPHABET]
        if len(clean) % 2 != 0:
            raise ValueError("Playfair ciphertext must have an even number of letters.")
        digraphs = [(clean[i], clean[i + 1]) for i in range(0, len(clean), 2)]

    out_pairs: list[str] = []
    trace: list[dict[str, Any]] = []
    for a, b in digraphs:
        ra, ca = coords[a]
        rb, cb = coords[b]
        if ra == rb:
            na, nb = grid[ra][(ca + shift) % 5], grid[rb][(cb + shift) % 5]
            rule = "same_row"
        elif ca == cb:
            na, nb = grid[(ra + shift) % 5][ca], grid[(rb + shift) % 5][cb]
            rule = "same_col"
        else:
            na, nb = grid[ra][cb], grid[rb][ca]
            rule = "rectangle"
        out_pairs.append(na + nb)
        if len(trace) < 32:
            trace.append({"pair": a + b, "rule": rule, "output": na + nb})

    return CipherResult(
        cipher="playfair",
        mode=mode,
        output=" ".join(out_pairs),
        trace=trace,
        metadata={"square": grid, "digraph_count": len(digraphs)},
    )


def rail_fence_transform(text: str, rails: int, mode: str = "encrypt") -> CipherResult:
    """Encrypt or decrypt text along a zig-zag rail fence."""
    if rails < 2 or rails > 20:
        raise ValueError("Rails must be between 2 and 20.")
    if not text:
        return CipherResult("rail_fence", mode, "", [], {"rails": rails})

    pattern: list[int] = []
    rail, step = 0, 1
    for _ in text:
        pattern.append(rail)
        if rail == 0:
            step = 1
        elif rail == rails - 1:
            step = -1
        rail += step

    if mode == "encrypt":
        buckets = [[] for _ in range(rails)]
        for ch, r in zip(text, pattern):
            buckets[r].append(ch)
        output = "".join("".join(b) for b in buckets)
        trace = [{"rail": r, "chars": "".join(buckets[r])} for r in range(rails)]
    else:
        counts = Counter(pattern)
        buckets_iter: list[list[str]] = []
        cursor = 0
        for r in range(rails):
            seg = list(text[cursor : cursor + counts[r]])
            buckets_iter.append(seg)
            cursor += counts[r]
        offsets = [0] * rails
        reconstructed: list[str] = []
        for r in pattern:
            reconstructed.append(buckets_iter[r][offsets[r]])
            offsets[r] += 1
        output = "".join(reconstructed)
        trace = [{"rail": r, "length": counts[r]} for r in range(rails)]

    return CipherResult("rail_fence", mode, output, trace, {"rails": rails, "length": len(text)})


def transform_cipher(payload: dict[str, Any]) -> dict[str, Any]:
    """Unified dispatcher for all cipher transforms."""
    cipher = str(payload.get("cipher", "aead")).lower()
    mode = str(payload.get("mode", "encrypt")).lower()
    text = str(payload.get("text", ""))
    if mode not in {"encrypt", "decrypt"}:
        raise ValueError("Mode must be 'encrypt' or 'decrypt'.")

    if cipher == "aead":
        passphrase = str(payload.get("key", ""))
        res = aead_encrypt(text, passphrase) if mode == "encrypt" else aead_decrypt(text, passphrase)
    elif cipher == "enigma":
        res = enigma_transform(
            text=text,
            mode=mode,
            rotors=payload.get("rotors"),
            positions=str(payload.get("positions", "AAA")),
            reflector=str(payload.get("reflector", "B")),
            plugboard=str(payload.get("plugboard", "")),
        )
    elif cipher == "vigenere":
        res = vigenere_transform(text, str(payload.get("key", "")), mode=mode)
    elif cipher == "playfair":
        res = playfair_transform(text, str(payload.get("key", "")), mode=mode)
    elif cipher == "rail_fence":
        rails = int(payload.get("rails", 3))
        res = rail_fence_transform(text, rails=rails, mode=mode)
    else:
        raise ValueError(f"Unsupported cipher '{cipher}'.")
    return res.to_dict()


def _chi_squared_english(letters: str) -> float:
    if not letters:
        return 0.0
    total = len(letters)
    counts = Counter(letters)
    score = 0.0
    for ch, expected_pct in ENGLISH_FREQ.items():
        expected = total * (expected_pct / 100.0)
        observed = counts.get(ch, 0)
        score += ((observed - expected) ** 2) / expected
    return round(score, 2)


def crack_caesar(text: str, top_k: int = 5) -> list[dict[str, Any]]:
    """Rank all 26 Caesar shift candidates by English letter-frequency Chi-squared."""
    alpha_only = [c.upper() for c in text if c.upper() in ALPHABET]
    if not alpha_only:
        return []
    candidates: list[dict[str, Any]] = []
    for shift in range(26):
        decoded = []
        for ch in text:
            upper = ch.upper()
            if upper in ALPHABET:
                plain = ALPHABET[(ALPHABET.index(upper) - shift) % 26]
                decoded.append(plain if ch.isupper() else plain.lower())
            else:
                decoded.append(ch)
        decoded_str = "".join(decoded)
        chi = _chi_squared_english("".join(c.upper() for c in decoded_str if c.upper() in ALPHABET))
        candidates.append({"shift": shift, "chi_squared": chi, "preview": decoded_str[:160]})
    candidates.sort(key=lambda item: item["chi_squared"])
    return candidates[:top_k]


def analyze_text(text: str) -> dict[str, Any]:
    """Compute Shannon entropy, Index of Coincidence, frequency histogram, and Caesar ranks."""
    raw = text.encode("utf-8")
    total_bytes = len(raw)
    if total_bytes == 0:
        return {
            "length_chars": 0,
            "length_bytes": 0,
            "shannon_entropy": 0.0,
            "normalized_entropy": 0.0,
            "index_of_coincidence": 0.0,
            "chi_squared_english": 0.0,
            "letter_frequencies": [],
            "top_bytes": [],
            "caesar_candidates": [],
        }

    byte_counts = Counter(raw)
    entropy = -sum((c / total_bytes) * math.log2(c / total_bytes) for c in byte_counts.values())
    max_entropy = math.log2(min(256, total_bytes)) if total_bytes > 1 else 1.0

    letters = [c.upper() for c in text if c.upper() in ALPHABET]
    n_letters = len(letters)
    letter_counts = Counter(letters)
    if n_letters > 1:
        ioc = sum(cnt * (cnt - 1) for cnt in letter_counts.values()) / (n_letters * (n_letters - 1))
    else:
        ioc = 0.0

    letter_freq = [
        {
            "letter": ch,
            "count": letter_counts.get(ch, 0),
            "pct": round((letter_counts.get(ch, 0) / n_letters) * 100, 2) if n_letters else 0.0,
            "english_pct": ENGLISH_FREQ[ch],
        }
        for ch in ALPHABET
    ]
    top_bytes = [
        {"byte": b, "hex": f"0x{b:02x}", "char": chr(b) if 32 <= b <= 126 else ".", "count": c}
        for b, c in byte_counts.most_common(12)
    ]

    return {
        "length_chars": len(text),
        "length_bytes": total_bytes,
        "letter_count": n_letters,
        "shannon_entropy": round(entropy, 4),
        "normalized_entropy": round(entropy / max_entropy, 4) if max_entropy else 0.0,
        "index_of_coincidence": round(ioc, 5),
        "chi_squared_english": _chi_squared_english("".join(letters)),
        "letter_frequencies": letter_freq,
        "top_bytes": top_bytes,
        "caesar_candidates": crack_caesar(text, top_k=5),
    }
