import { apiRequest, showToast } from "/app.js";

function drawFrequencyChart(canvas, letterFrequencies) {
  const ctx = canvas.getContext("2d");
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);
  ctx.fillStyle = "#060b16";
  ctx.fillRect(0, 0, w, h);

  if (!letterFrequencies.length) return;
  const maxPct = Math.max(
    14,
    ...letterFrequencies.map((item) => Math.max(item.pct, item.english_pct))
  );
  const padL = 32;
  const padB = 26;
  const padT = 18;
  const plotW = w - padL - 14;
  const plotH = h - padT - padB;
  const slot = plotW / letterFrequencies.length;

  ctx.strokeStyle = "#1e293b";
  ctx.lineWidth = 1;
  [0, 5, 10, 15].forEach((tick) => {
    const y = padT + plotH - (tick / maxPct) * plotH;
    ctx.beginPath();
    ctx.moveTo(padL, y);
    ctx.lineTo(w - 10, y);
    ctx.stroke();
    ctx.fillStyle = "#64748b";
    ctx.font = "10px JetBrains Mono, monospace";
    ctx.fillText(`${tick}%`, 4, y + 3);
  });

  letterFrequencies.forEach((item, idx) => {
    const x = padL + idx * slot + 2;
    const barW = Math.max(4, slot * 0.42);
    const obsH = (item.pct / maxPct) * plotH;
    const engH = (item.english_pct / maxPct) * plotH;

    ctx.fillStyle = "#34d399";
    ctx.fillRect(x, padT + plotH - obsH, barW, obsH);

    ctx.fillStyle = "rgba(56, 189, 248, 0.55)";
    ctx.fillRect(x + barW + 1, padT + plotH - engH, barW, engH);

    ctx.fillStyle = "#94a3b8";
    ctx.font = "10px JetBrains Mono, monospace";
    ctx.textAlign = "center";
    ctx.fillText(item.letter, x + barW, h - 8);
  });
}

export function initAnalyzer() {
  const inputEl = document.getElementById("analyzer-input");
  const canvas = document.getElementById("freq-canvas");
  const caesarList = document.getElementById("caesar-list");

  async function analyzeTextValue(value) {
    inputEl.value = value;
    await runAnalyze();
  }

  async function runAnalyze() {
    try {
      const data = await apiRequest("/api/analyze", {
        method: "POST",
        body: JSON.stringify({ text: inputEl.value }),
      });

      document.getElementById("metric-entropy").textContent = `${data.shannon_entropy} bits`;
      document.getElementById("metric-entropy-norm").textContent = `${Math.round(data.normalized_entropy * 100)}% of max`;
      document.getElementById("metric-ioc").textContent = String(data.index_of_coincidence);
      document.getElementById("metric-chi").textContent = String(data.chi_squared_english);
      document.getElementById("metric-bytes").textContent = `${data.length_bytes} B`;
      document.getElementById("metric-letters").textContent = `${data.letter_count || 0} alpha chars`;

      drawFrequencyChart(canvas, data.letter_frequencies || []);

      caesarList.innerHTML = "";
      (data.caesar_candidates || []).forEach((cand) => {
        const div = document.createElement("div");
        div.className = "trace-item";
        const left = document.createElement("span");
        left.textContent = `Shift -${cand.shift}: ${cand.preview}`;
        const right = document.createElement("span");
        right.textContent = `χ²=${cand.chi_squared}`;
        div.append(left, right);
        caesarList.appendChild(div);
      });
    } catch (err) {
      showToast(err.message, true);
    }
  }

  document.getElementById("analyzer-run-btn").addEventListener("click", runAnalyze);
  document.getElementById("analyzer-sample-btn").addEventListener("click", () => {
    inputEl.value = "WKH TXLFN EURZQ IRA MXPSV RYHU WKH ODCB GRJ. VHFUHW VLJQDO GHWHFWHG.";
    runAnalyze();
  });

  runAnalyze();
  return { analyzeTextValue };
}
