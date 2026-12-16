# Nocturne Vault — Cryptography, Steganography & Dead-Drop Studio

A standalone, zero-dependency Python + Vanilla ES Modules workbench built inside `secret_vault/` so you can inspect every line of code in VS Code and explore the live web preview.

## Architecture

```
secret_vault/
├── backend/
│   ├── __init__.py
│   ├── crypto_engine.py   # Authenticated CTR+HMAC, Enigma 3-rotor machine, Playfair, Vigenere, Rail Fence, Entropy/IoC analyzer
│   ├── stego_engine.py    # Pure-Python PNG encoder/decoder (zlib + struct), procedural cover art, LSB embed/extract & diff heatmap
│   ├── vault_store.py     # SQLite dead-drop capsules with burn-after-read counters & SHA-256 hash-chained audit ledger
│   └── server.py          # ThreadingHTTPServer serving REST APIs + static frontend + live code manifest
├── web/
│   ├── index.html         # Multi-view workbench shell
│   ├── styles.css         # Dark clandestine signal-intelligence UI theme
│   ├── app.js             # App state, routing, and API client
│   ├── rotor_viz.js       # Interactive Enigma rotor & step-trace canvas visualizer
│   ├── analyzer_viz.js    # Frequency spectrum & Shannon entropy / IoC analyzer UI
│   ├── stego_lab.js       # Covert PNG generator, LSB embed/extract, & bit-plane diff view
│   ├── vault_ui.js        # Burn-after-read dead-drop capsules & tamper-evident audit chain UI
│   └── code_tour.js       # In-app source explorer fetching live files from /api/code/manifest
└── tests/
    ├── test_crypto_engine.py
    ├── test_stego_engine.py
    ├── test_vault_store.py
    └── test_server_api.py
```

## Quick Start

```bash
python3 -m unittest discover -s secret_vault/tests -v
python3 -m secret_vault.backend.server --port 8765
```
