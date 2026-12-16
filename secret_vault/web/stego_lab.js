import { apiRequest, showToast } from "/app.js";

function readFileAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(new Error("Failed to read PNG file."));
    reader.readAsDataURL(file);
  });
}

export function initStegoLab() {
  const themeEl = document.getElementById("stego-theme");
  const passEl = document.getElementById("stego-passphrase");
  const secretEl = document.getElementById("stego-secret");
  const coverUploadEl = document.getElementById("stego-cover-upload");
  const decodeUploadEl = document.getElementById("stego-decode-upload");
  const statsEl = document.getElementById("stego-stats");
  const decodedEl = document.getElementById("stego-decoded-box");
  const capPill = document.getElementById("stego-cap-pill");
  const stegoImg = document.getElementById("stego-img-preview");
  const diffImg = document.getElementById("stego-diff-preview");
  const downloadLink = document.getElementById("stego-download-link");

  let currentStegoB64 = "";
  let customCoverB64 = null;

  coverUploadEl.addEventListener("change", async () => {
    const file = coverUploadEl.files?.[0];
    customCoverB64 = file ? await readFileAsDataUrl(file) : null;
  });

  async function encodeStego() {
    try {
      const res = await apiRequest("/api/stego/encode", {
        method: "POST",
        body: JSON.stringify({
          theme: themeEl.value,
          passphrase: passEl.value,
          secret_text: secretEl.value,
          cover_png_b64: customCoverB64,
        }),
      });
      currentStegoB64 = res.stego_png_b64;
      const stegoUrl = `data:image/png;base64,${res.stego_png_b64}`;
      stegoImg.src = stegoUrl;
      diffImg.src = `data:image/png;base64,${res.diff_png_b64}`;
      downloadLink.href = stegoUrl;
      downloadLink.classList.remove("hidden");

      capPill.textContent = `${res.utilization_pct}% bits used`;
      statsEl.textContent =
        `PNG ${res.width}x${res.height} | Encrypted: ${res.encrypted ? "AEAD" : "No"} | ` +
        `Payload: ${res.payload_bytes} B (${res.bits_used}/${res.capacity_bits} LSBs)`;
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function decodeStego(pngB64) {
    try {
      const res = await apiRequest("/api/stego/decode", {
        method: "POST",
        body: JSON.stringify({
          png_b64: pngB64,
          passphrase: passEl.value,
        }),
      });
      decodedEl.textContent = `Extracted (${res.width}x${res.height}, ${res.payload_bytes} B):\n${res.secret_text}`;
    } catch (err) {
      decodedEl.textContent = `Error: ${err.message}`;
      showToast(err.message, true);
    }
  }

  document.getElementById("stego-encode-btn").addEventListener("click", encodeStego);
  document.getElementById("stego-extract-current-btn").addEventListener("click", () => {
    if (!currentStegoB64) {
      showToast("Generate a stego PNG first.", true);
      return;
    }
    decodeStego(currentStegoB64);
  });

  decodeUploadEl.addEventListener("change", async () => {
    const file = decodeUploadEl.files?.[0];
    if (!file) return;
    const dataUrl = await readFileAsDataUrl(file);
    decodeStego(dataUrl);
  });

  encodeStego();
}
