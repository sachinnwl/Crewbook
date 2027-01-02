// CrewBook v5.3 — Unified Hub Shells (Crisp Fintech Light)
// Pure route resolver + reusable segmented pill tab bar wrapping existing modules with zero regressions.

export const HUB_ROUTE_MAP = {
  // Billing Hub
  billing_hub: { hub: "billing_hub", tab: "documents" },
  gst_billing: { hub: "billing_hub", tab: "documents" },
  ra_bills: { hub: "billing_hub", tab: "ra_bills" },
  profit: { hub: "billing_hub", tab: "profit" },
  // Payroll Hub
  payroll_hub: { hub: "payroll_hub", tab: "sheets" },
  sheets: { hub: "payroll_hub", tab: "sheets" },
  sheets_actual: { hub: "payroll_hub", tab: "sheets" },
  sheets_compliance: { hub: "payroll_hub", tab: "sheets" },
  slips: { hub: "payroll_hub", tab: "slips" },
  advances: { hub: "payroll_hub", tab: "advances" },
  bank: { hub: "payroll_hub", tab: "bank" },
  // Compliance Hub
  compliance_hub: { hub: "compliance_hub", tab: "challan" },
  challan: { hub: "compliance_hub", tab: "challan" },
  clra: { hub: "compliance_hub", tab: "clra" },
  compliance: { hub: "compliance_hub", tab: "vault" },
  bonus: { hub: "compliance_hub", tab: "bonus" },
  // Site Ops Hub
  site_ops: { hub: "site_ops", tab: "overview" },
  site_command: { hub: "site_ops", tab: "overview" },
  ppe: { hub: "site_ops", tab: "ppe" },
  incidents: { hub: "site_ops", tab: "incidents" },
  // HR & Lifecycle Hub
  hr_hub: { hub: "hr_hub", tab: "lifecycle" },
  lifecycle: { hub: "hr_hub", tab: "lifecycle" },
  hr_letters: { hub: "hr_hub", tab: "hr_letters" },
  hiring: { hub: "hr_hub", tab: "hiring" }
};

export function resolveHubRoute(raw) {
  const key = String(raw || "").trim().toLowerCase();
  return HUB_ROUTE_MAP[key] || { hub: key || "home", tab: null };
}

export const SIDEBAR_SECTION_COUNT = 4;
export const SIDEBAR_ENTRY_COUNT = 10;

const escHtml = (v) => String(v ?? "")
  .replace(/&/g, "&amp;")
  .replace(/</g, "&lt;")
  .replace(/>/g, "&gt;")
  .replace(/"/g, "&quot;");

/**
 * Renders a crisp hub shell with header, active firm type badge, segmented pill tab strip,
 * optional quick-link buttons, and a host container for the active module renderer.
 */
export function renderHubShell(rootEl, {
  title,
  sub = "",
  firmPill = "",
  firmPillCls = "",
  tabs = [],
  activeTab,
  onSelectTab,
  quickLinks = [],
  renderActive
}) {
  const current = tabs.some((t) => t.id === activeTab) ? activeTab : tabs[0]?.id;
  rootEl.innerHTML = `
    <div class="hub-body">
      <div class="hub-header">
        <div class="hub-header-left">
          <div>
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
              <h3 class="hub-title">${escHtml(title)}</h3>
              ${firmPill ? `<span class="hub-firm-pill ${escHtml(firmPillCls)}">${escHtml(firmPill)}</span>` : ""}
            </div>
            ${sub ? `<div class="hub-sub">${escHtml(sub)}</div>` : ""}
          </div>
        </div>
        <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
          <div class="hub-tabs" role="tablist" aria-label="${escHtml(title)}">
            ${tabs.map((t) => `
              <button type="button" role="tab" aria-selected="${t.id === current ? "true" : "false"}"
                class="hub-tab ${t.id === current ? "active" : ""}" data-hub-tab="${escHtml(t.id)}">
                <span>${escHtml(t.label)}</span>
                ${t.badge ? `<span class="hub-tab-badge ${escHtml(t.badgeCls || "")}">${escHtml(t.badge)}</span>` : ""}
              </button>
            `).join("")}
          </div>
          ${quickLinks.length ? `
            <div class="hub-quick-links">
              ${quickLinks.map((ql, idx) => `<button type="button" class="btn btn-sm" data-hub-ql="${idx}">${escHtml(ql.label)}</button>`).join("")}
            </div>
          ` : ""}
        </div>
      </div>
      <div id="hub-active-host"></div>
    </div>
  `;

  rootEl.querySelectorAll("[data-hub-tab]").forEach((btn) => {
    btn.onclick = () => {
      const next = btn.dataset.hubTab;
      if (next && next !== current) onSelectTab(next);
    };
  });
  rootEl.querySelectorAll("[data-hub-ql]").forEach((btn) => {
    const ql = quickLinks[Number(btn.dataset.hubQl)];
    if (ql?.onClick) btn.onclick = ql.onClick;
  });

  const host = rootEl.querySelector("#hub-active-host");
  if (host && typeof renderActive === "function") {
    renderActive(host, current);
  }
}
