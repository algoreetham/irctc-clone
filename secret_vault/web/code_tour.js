import { apiRequest, showToast } from "/app.js";

export function initCodeTour() {
  const fileListEl = document.getElementById("codetour-file-list");
  const summaryEl = document.getElementById("codetour-summary");
  const activePathEl = document.getElementById("codetour-active-path");
  const activeMetaEl = document.getElementById("codetour-active-meta");
  const sourceEl = document.getElementById("codetour-source");
  const statsPill = document.getElementById("code-stats-pill");

  let loaded = false;

  function selectFile(file, btn) {
    fileListEl.querySelectorAll(".file-btn").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    activePathEl.textContent = `secret_vault/${file.path}`;
    activeMetaEl.textContent = `${file.lines} lines • ${file.bytes} B`;
    sourceEl.textContent = file.content;
  }

  async function ensureLoaded() {
    if (loaded) return;
    try {
      const manifest = await apiRequest("/api/code/manifest");
      loaded = true;
      summaryEl.textContent = `${manifest.file_count} files • ${manifest.total_lines} lines`;
      statsPill.textContent = `${manifest.file_count} files • ${manifest.total_lines} lines written`;

      fileListEl.innerHTML = "";
      (manifest.files || []).forEach((file, idx) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "file-btn";
        const nameSpan = document.createElement("span");
        nameSpan.textContent = file.path;
        const countSpan = document.createElement("span");
        countSpan.textContent = `${file.lines}L`;
        btn.append(nameSpan, countSpan);
        btn.addEventListener("click", () => selectFile(file, btn));
        fileListEl.appendChild(btn);
        if (idx === 0) selectFile(file, btn);
      });
    } catch (err) {
      showToast(err.message, true);
    }
  }

  return { ensureLoaded };
}
