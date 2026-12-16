import { initAnalyzer } from "/analyzer_viz.js";
import { initCodeTour } from "/code_tour.js";
import { initCipherLab } from "/rotor_viz.js";
import { initStegoLab } from "/stego_lab.js";
import { initVaultUI } from "/vault_ui.js";

export async function apiRequest(url, options = {}) {
  const res = await fetch(url, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.error || `HTTP ${res.status}`);
  }
  return data;
}

export function showToast(message, isError = false) {
  const toast = document.getElementById("toast");
  toast.textContent = message;
  toast.classList.toggle("error", isError);
  toast.classList.remove("hidden");
  window.clearTimeout(showToast._timer);
  showToast._timer = window.setTimeout(() => toast.classList.add("hidden"), 3200);
}

function setupTabs(onTabActivate) {
  const buttons = document.querySelectorAll(".tab-btn");
  const panels = document.querySelectorAll(".tab-panel");
  buttons.forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.dataset.tab;
      buttons.forEach((b) => {
        const active = b === btn;
        b.classList.toggle("active", active);
        b.setAttribute("aria-selected", String(active));
      });
      panels.forEach((panel) => {
        panel.classList.toggle("active", panel.id === `tab-${target}`);
      });
      onTabActivate(target);
    });
  });
}

async function checkHealth() {
  const healthPill = document.getElementById("health-pill");
  try {
    const data = await apiRequest("/api/health");
    healthPill.textContent = `Backend Online (${data.service})`;
    healthPill.className = "pill pill-emerald";
  } catch (err) {
    healthPill.textContent = "Backend Offline";
    healthPill.className = "pill pill-rose";
    showToast(err.message, true);
  }
}

document.addEventListener("DOMContentLoaded", () => {
  const analyzer = initAnalyzer();
  initCipherLab({
    onSendToAnalyzer: (text) => {
      document.querySelector('.tab-btn[data-tab="analyzer"]').click();
      analyzer.analyzeTextValue(text);
    },
  });
  initStegoLab();
  const vault = initVaultUI();
  const codeTour = initCodeTour();

  setupTabs((tab) => {
    if (tab === "vault") vault.refresh();
    if (tab === "codetour") codeTour.ensureLoaded();
  });

  checkHealth();
  codeTour.ensureLoaded();
});
