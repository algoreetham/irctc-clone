import { apiRequest, showToast } from "/app.js";

export function initVaultUI() {
  const capsuleList = document.getElementById("vault-capsule-list");
  const auditList = document.getElementById("vault-audit-list");
  const chainPill = document.getElementById("vault-chain-pill");
  const openIdInput = document.getElementById("vault-open-id");
  const openResult = document.getElementById("vault-open-result");

  async function refresh() {
    try {
      const data = await apiRequest("/api/vault/drops");
      capsuleList.innerHTML = "";
      (data.capsules || []).forEach((cap) => {
        const div = document.createElement("div");
        div.className = "trace-item clickable";
        const left = document.createElement("span");
        left.textContent = `${cap.id} • ${cap.codename}`;
        const right = document.createElement("span");
        right.textContent = `${cap.status} (${cap.remaining_reads}/${cap.max_reads} left)`;
        div.append(left, right);
        div.addEventListener("click", () => {
          openIdInput.value = cap.id;
        });
        capsuleList.appendChild(div);
      });

      if (!data.capsules?.length) {
        const empty = document.createElement("div");
        empty.className = "mono-dim";
        empty.textContent = "No capsules sealed yet. Create one on the left.";
        capsuleList.appendChild(empty);
      }

      const audit = data.audit || {};
      chainPill.textContent = audit.chain_valid
        ? `Chain Verified (${audit.total_entries} events)`
        : `Tamper Alert at #${audit.broken_seq}`;
      chainPill.className = `pill ${audit.chain_valid ? "pill-emerald" : "pill-rose"}`;

      auditList.innerHTML = "";
      (audit.entries || []).forEach((entry) => {
        const div = document.createElement("div");
        div.className = "trace-item";
        const left = document.createElement("span");
        left.textContent = `#${entry.seq} ${entry.event_type} [${entry.capsule_id}]`;
        const right = document.createElement("span");
        right.textContent = `${entry.entry_hash.slice(0, 12)}…`;
        div.append(left, right);
        auditList.appendChild(div);
      });
    } catch (err) {
      showToast(err.message, true);
    }
  }

  document.getElementById("vault-create-btn").addEventListener("click", async () => {
    try {
      const res = await apiRequest("/api/vault/drops", {
        method: "POST",
        body: JSON.stringify({
          codename: document.getElementById("vault-codename").value,
          passphrase: document.getElementById("vault-passphrase").value,
          max_reads: Number(document.getElementById("vault-max-reads").value || 1),
          ttl_minutes: Number(document.getElementById("vault-ttl").value || 60),
          secret_text: document.getElementById("vault-secret").value,
        }),
      });
      openIdInput.value = res.id;
      showToast(`Sealed capsule ${res.id} (${res.codename})`);
      await refresh();
    } catch (err) {
      showToast(err.message, true);
    }
  });

  document.getElementById("vault-open-btn").addEventListener("click", async () => {
    try {
      const res = await apiRequest("/api/vault/open", {
        method: "POST",
        body: JSON.stringify({
          id: openIdInput.value,
          passphrase: document.getElementById("vault-open-pass").value,
        }),
      });
      openResult.textContent =
        `Capsule ${res.id} (${res.codename}) | Read ${res.reads_used}/${res.max_reads}` +
        `${res.burned ? " [BURNED NOW]" : ""}\n\n${res.secret_text}`;
      await refresh();
    } catch (err) {
      openResult.textContent = `Denied: ${err.message}`;
      showToast(err.message, true);
      await refresh();
    }
  });

  refresh();
  return { refresh };
}
