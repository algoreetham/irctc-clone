import { apiRequest, showToast } from "/app.js";

function drawEnigmaCanvas(canvas, step, metadata) {
  const ctx = canvas.getContext("2d");
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);

  ctx.fillStyle = "#060b16";
  ctx.fillRect(0, 0, w, h);

  const rotors = metadata?.rotors || ["I", "II", "III"];
  const positions = step ? step.pos_after : (metadata?.end_positions || "KDO");

  const nodes = [
    { x: 56, y: 125, label: "IN", val: step ? step.input : "-" },
    { x: 145, y: 125, label: "PLUG", val: step ? step.plug_in : "-" },
    { x: 240, y: 125, label: `R:${rotors[2]}`, val: positions[2] || "-" },
    { x: 335, y: 125, label: `M:${rotors[1]}`, val: positions[1] || "-" },
    { x: 430, y: 125, label: `L:${rotors[0]}`, val: positions[0] || "-" },
    { x: 515, y: 125, label: `REF:${metadata?.reflector || "B"}`, val: step ? step.reflector : "-" },
  ];

  // Forward signal path
  ctx.strokeStyle = "#38bdf8";
  ctx.lineWidth = 2.5;
  ctx.beginPath();
  nodes.forEach((n, idx) => {
    if (idx === 0) ctx.moveTo(n.x, n.y - 26);
    else ctx.lineTo(n.x, n.y - 26);
  });
  ctx.stroke();

  // Return signal path
  ctx.strokeStyle = "#34d399";
  ctx.lineWidth = 2.5;
  ctx.beginPath();
  [...nodes].reverse().forEach((n, idx) => {
    if (idx === 0) ctx.moveTo(n.x, n.y + 26);
    else ctx.lineTo(n.x, n.y + 26);
  });
  ctx.stroke();

  nodes.forEach((n, idx) => {
    const isRotor = idx >= 2 && idx <= 4;
    ctx.fillStyle = isRotor ? "#12233f" : "#0e172a";
    ctx.strokeStyle = isRotor ? "#38bdf8" : "#34d399";
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.roundRect(n.x - 32, n.y - 42, 64, 84, 10);
    ctx.fill();
    ctx.stroke();

    ctx.fillStyle = "#94a3b8";
    ctx.font = "600 11px JetBrains Mono, monospace";
    ctx.textAlign = "center";
    ctx.fillText(n.label, n.x, n.y - 20);

    ctx.fillStyle = "#f8fafc";
    ctx.font = "700 20px JetBrains Mono, monospace";
    ctx.fillText(n.val, n.x, n.y + 8);

    if (step && isRotor) {
      const fwdIdx = idx - 2;
      const fChar = step.forward[2 - fwdIdx] || "-";
      const bChar = step.backward[4 - idx] || "-";
      ctx.fillStyle = "#38bdf8";
      ctx.font = "10px JetBrains Mono, monospace";
      ctx.fillText(`→${fChar}`, n.x, n.y - 50);
      ctx.fillStyle = "#34d399";
      ctx.fillText(`←${bChar}`, n.x, n.y + 60);
    }
  });

  if (step) {
    ctx.fillStyle = "#34d399";
    ctx.font = "700 13px JetBrains Mono, monospace";
    ctx.textAlign = "left";
    ctx.fillText(
      `Step: ${step.input} → [plug ${step.plug_in}] → [rotors ${step.pos_before}→${step.pos_after}] → ${step.output}`,
      18,
      230
    );
  }
}

function drawGenericCanvas(canvas, result, activeStep) {
  const ctx = canvas.getContext("2d");
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);
  ctx.fillStyle = "#060b16";
  ctx.fillRect(0, 0, w, h);

  if (result.cipher === "playfair" && result.metadata?.square) {
    const square = result.metadata.square;
    const startX = 165;
    const startY = 22;
    const cell = 42;
    square.forEach((row, r) => {
      row.forEach((ch, c) => {
        const highlight = activeStep && (activeStep.pair.includes(ch) || activeStep.output.includes(ch));
        ctx.fillStyle = highlight ? "rgba(52, 211, 153, 0.25)" : "#0f172a";
        ctx.strokeStyle = highlight ? "#34d399" : "#24324d";
        ctx.lineWidth = 1.5;
        ctx.fillRect(startX + c * cell, startY + r * cell, cell - 4, cell - 4);
        ctx.strokeRect(startX + c * cell, startY + r * cell, cell - 4, cell - 4);
        ctx.fillStyle = "#f8fafc";
        ctx.font = "700 16px JetBrains Mono, monospace";
        ctx.textAlign = "center";
        ctx.fillText(ch, startX + c * cell + (cell - 4) / 2, startY + r * cell + 25);
      });
    });
    return;
  }

  ctx.fillStyle = "#38bdf8";
  ctx.font = "700 15px JetBrains Mono, monospace";
  ctx.textAlign = "left";
  ctx.fillText(`PIPELINE: ${result.cipher.toUpperCase()} (${result.mode.toUpperCase()})`, 24, 42);

  const stages = result.trace || [];
  const visible = stages.slice(0, 4);
  visible.forEach((item, idx) => {
    const y = 70 + idx * 42;
    const isCurrent = item === activeStep;
    ctx.fillStyle = isCurrent ? "rgba(56, 189, 248, 0.16)" : "#0f172a";
    ctx.strokeStyle = isCurrent ? "#38bdf8" : "#24324d";
    ctx.beginPath();
    ctx.roundRect(24, y, w - 48, 32, 8);
    ctx.fill();
    ctx.stroke();

    ctx.fillStyle = "#e2e8f0";
    ctx.font = "12px JetBrains Mono, monospace";
    const summary = item.stage
      ? `${item.stage}: ${item.detail}`
      : JSON.stringify(item);
    ctx.fillText(summary.slice(0, 68), 36, y + 20);
  });
}

export function initCipherLab({ onSendToAnalyzer }) {
  const cipherSelect = document.getElementById("cipher-select");
  const modeSelect = document.getElementById("cipher-mode");
  const enigmaBox = document.getElementById("cipher-params-enigma");
  const keyBox = document.getElementById("cipher-params-key");
  const railsBox = document.getElementById("cipher-params-rails");
  const keyLabel = document.getElementById("cipher-key-label");
  const inputEl = document.getElementById("cipher-input");
  const outputEl = document.getElementById("cipher-output");
  const traceList = document.getElementById("cipher-trace-list");
  const slider = document.getElementById("trace-step-slider");
  const stepLabel = document.getElementById("trace-step-label");
  const metaBadge = document.getElementById("cipher-meta-badge");
  const canvas = document.getElementById("rotor-canvas");

  let lastResult = null;

  function syncParamVisibility() {
    const val = cipherSelect.value;
    enigmaBox.classList.toggle("hidden", val !== "enigma");
    keyBox.classList.toggle("hidden", !["aead", "vigenere", "playfair"].includes(val));
    railsBox.classList.toggle("hidden", val !== "rail_fence");
    if (val === "aead") keyLabel.textContent = "AEAD Passphrase";
    else if (val === "vigenere") keyLabel.textContent = "Alphabetic Key";
    else if (val === "playfair") keyLabel.textContent = "5x5 Key Square Phrase";
  }

  function renderStep(idx) {
    if (!lastResult) return;
    const trace = lastResult.trace || [];
    const safeIdx = Math.max(0, Math.min(idx, Math.max(0, trace.length - 1)));
    const activeStep = trace[safeIdx] || null;
    stepLabel.textContent = trace.length ? `${safeIdx + 1} / ${trace.length}` : "0 / 0";

    if (lastResult.cipher === "enigma") {
      drawEnigmaCanvas(canvas, activeStep, lastResult.metadata);
    } else {
      drawGenericCanvas(canvas, lastResult, activeStep);
    }

    traceList.querySelectorAll(".trace-item").forEach((el, i) => {
      el.classList.toggle("active", i === safeIdx);
    });
  }

  function renderTrace(result) {
    lastResult = result;
    const trace = result.trace || [];
    slider.max = String(Math.max(0, trace.length - 1));
    slider.value = "0";
    traceList.innerHTML = "";

    trace.forEach((entry, idx) => {
      const div = document.createElement("div");
      div.className = "trace-item clickable";
      const left = document.createElement("span");
      const right = document.createElement("span");

      if (result.cipher === "enigma") {
        left.textContent = `#${idx + 1} [${entry.pos_after}] ${entry.input} → ${entry.output}`;
        right.textContent = `ref:${entry.reflector}`;
      } else if (entry.stage) {
        left.textContent = entry.stage;
        right.textContent = entry.detail;
      } else if (entry.pair) {
        left.textContent = `${entry.pair} → ${entry.output}`;
        right.textContent = entry.rule;
      } else {
        left.textContent = JSON.stringify(entry);
        right.textContent = "";
      }

      div.append(left, right);
      div.addEventListener("click", () => {
        slider.value = String(idx);
        renderStep(idx);
      });
      traceList.appendChild(div);
    });

    metaBadge.textContent = `${result.cipher.toUpperCase()} • ${result.output.length} chars`;
    renderStep(0);
  }

  async function runTransform() {
    const payload = {
      cipher: cipherSelect.value,
      mode: modeSelect.value,
      text: inputEl.value,
      key: document.getElementById("cipher-key").value,
      rails: Number(document.getElementById("cipher-rails").value || 3),
      rotors: [
        document.getElementById("enigma-r1").value,
        document.getElementById("enigma-r2").value,
        document.getElementById("enigma-r3").value,
      ],
      positions: document.getElementById("enigma-pos").value,
      reflector: document.getElementById("enigma-ref").value,
      plugboard: document.getElementById("enigma-plug").value,
    };

    try {
      const result = await apiRequest("/api/cipher/transform", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      outputEl.value = result.output;
      renderTrace(result);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  cipherSelect.addEventListener("change", () => {
    syncParamVisibility();
    runTransform();
  });
  slider.addEventListener("input", () => renderStep(Number(slider.value)));
  document.getElementById("cipher-run-btn").addEventListener("click", runTransform);
  document.getElementById("cipher-sample-btn").addEventListener("click", () => {
    modeSelect.value = "encrypt";
    inputEl.value = "RENDEZVOUS AT MIDNIGHT SECTOR SEVEN";
    runTransform();
  });
  document.getElementById("cipher-swap-btn").addEventListener("click", () => {
    if (!outputEl.value) return;
    inputEl.value = outputEl.value;
    modeSelect.value = modeSelect.value === "encrypt" ? "decrypt" : "encrypt";
    runTransform();
  });
  document.getElementById("cipher-send-analyzer-btn").addEventListener("click", () => {
    if (outputEl.value) onSendToAnalyzer(outputEl.value);
  });

  syncParamVisibility();
  runTransform();
}
