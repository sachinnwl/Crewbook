import {
  COLLECTIONS, OWNER_EMAIL, signInGoogle, consumeRedirectResult, formatAuthError, signOutGoogle, watchAuth,
  subscribeAllCollections, upsertDoc, removeDoc, batchUpsertDocs,
  sha256Hex, detectDeviceLabel, subscribePcAccessConfig, subscribePcSession,
  createOrRequestPcSession, approvePcSessionByCode, revokePcSession
} from "./firebase-sync.js";
import {
  DEFAULT_FIRMS, ALL_FIRMS_ID, ALL_SITES, CHANGELOG, LEGACY_FIRM_MAP, normalizeFirmId,
  currentMonthKey, esc, sitesForFirm, allSitesList, detectAllAlerts, copyText, downloadTextFile
} from "./engines.js";
import {
  renderHome, renderSiteCommand, renderCrew, openEmployeeDetail,
  renderSalarySheets, renderSlips
} from "./modules-core.js";
import {
  renderAdvances, renderBankPayout, renderRatesAndUploads, renderSkillLevels,
  renderLifecycle, renderPpeLog, renderHiringBoard, renderHrLetters
} from "./modules-ops.js";
import {
  renderRaBills, renderSiteProfit, renderDeductionRules, renderChallan,
  renderClraRegisters, renderComplianceVault, renderIncidents,
  renderBonusGratuity, renderSettings
} from "./modules-admin.js";
import { renderAllInOneImporter } from "./importer.js";

const state = Object.fromEntries(COLLECTIONS.map((c) => [c, []]));
let user = null;
let unsubAll = null;
let route = "home";
let firmId = ALL_FIRMS_ID;
let site = ALL_SITES;
let month = currentMonthKey();
let syncStatus = "connecting";
let loadedCols = new Set();
let theme = localStorage.getItem("crewbook_theme") || "system";

const applyTheme = (mode) => {
  theme = mode;
  localStorage.setItem("crewbook_theme", mode);
  document.documentElement.setAttribute("data-theme", mode);
  const btn = document.querySelector("#btn-theme-cycle");
  if (btn) btn.textContent = `Theme: ${mode[0].toUpperCase() + mode.slice(1)}`;
};

const richnessScore = (p) =>
  ["companyName", "shortCode", "ownerName", "phone", "email", "address", "gstNumber", "panNumber", "sitesCsv", "defaultSlipFooter"]
    .filter((k) => String(p?.[k] || "").trim().length > 0).length;

const getFirms = () => {
  const byId = new Map(DEFAULT_FIRMS.map((f) => [f.id, { ...f }]));
  const nameToCanonical = new Map(DEFAULT_FIRMS.map((f) => [f.companyName.trim().toLowerCase(), f.id]));
  for (const raw of state.profile) {
    const cid = normalizeFirmId(raw.id, raw.companyName);
    const normName = String(raw.companyName || "").trim().toLowerCase();
    const key = byId.has(cid) ? cid : (nameToCanonical.get(normName) || cid);
    const prev = byId.get(key) || {};
    const merged = { ...prev };
    for (const [k, v] of Object.entries(raw)) {
      if (k === "id") continue;
      if (v !== undefined && v !== null && String(v).trim() !== "") merged[k] = v;
      else if (merged[k] === undefined) merged[k] = v;
    }
    // Prefer canonical ID always
    merged.id = key;
    if (normName && !nameToCanonical.has(normName)) nameToCanonical.set(normName, key);
    if (richnessScore(raw) > 0 || !byId.has(key)) byId.set(key, merged);
  }
  return [...byId.values()];
};

const syncText = () => {
  if (syncStatus === "error") return "Sync issue — check permissions";
  if (syncStatus === "online") return `Live synced (${COLLECTIONS.length} collections)`;
  return `Connecting… (${loadedCols.size}/${COLLECTIONS.length})`;
};

const updateSyncPill = () => {
  const el = document.querySelector("#sync-indicator");
  if (!el) return;
  el.className = `sync-pill ${syncStatus === "online" ? "online" : syncStatus === "error" ? "error" : ""}`;
  el.querySelector("span:last-child").textContent = syncStatus === "online" ? "Synced live" : syncStatus === "error" ? "Sync error" : `Syncing ${loadedCols.size}/${COLLECTIONS.length}`;
};

const toast = (msg, kind = "") => {
  const root = document.querySelector("#toast-root");
  if (!root) return;
  const div = document.createElement("div");
  div.className = `toast ${kind}`;
  div.textContent = msg;
  root.appendChild(div);
  setTimeout(() => div.remove(), 3400);
};

let modalDownOnBackdrop = false;
const closeModal = () => {
  const root = document.querySelector("#modal-root");
  if (!root || root.classList.contains("hidden")) return;
  root.classList.add("hidden");
  document.querySelector("#modal-panel").innerHTML = "";
  scheduleRefresh();
};
const openModal = (html) => {
  const root = document.querySelector("#modal-root");
  const panel = document.querySelector("#modal-panel");
  panel.innerHTML = html;
  // Guarantee every Close/Cancel trigger works and never accidentally submits a parent form
  panel.querySelectorAll("[data-close], #m-close, #aw-close, #cl-close").forEach((btn) => {
    if (btn.tagName === "BUTTON" && !btn.getAttribute("type")) btn.setAttribute("type", "button");
    btn.addEventListener("click", (ev) => {
      ev.preventDefault();
      ev.stopPropagation();
      closeModal();
    });
  });
  root.classList.remove("hidden");
  root.onmousedown = (e) => { modalDownOnBackdrop = e.target === root; };
  root.onclick = (e) => { if (modalDownOnBackdrop && e.target === root) closeModal(); };
};
document.addEventListener("keydown", (e) => {
  if (e.key !== "Escape") return;
  if (document.querySelector("#ocr-overlay")) return;
  const root = document.querySelector("#modal-root");
  if (root && !root.classList.contains("hidden")) {
    e.preventDefault();
    closeModal();
  }
});

const printHtml = (html) => {
  const root = document.querySelector("#print-root");
  root.innerHTML = html;
  window.print();
};

const openAffectedWorkers = (alert) => {
  const workers = alert.affectedWorkers || [];
  if (!workers.length) {
    navigate(alert.route);
    return;
  }
  openModal(`
    <div class="row-between" style="margin-bottom:10px">
      <div>
        <h3 style="margin:0">${esc(alert.title)}</h3>
        <div class="small muted">${esc(alert.subtitle || "")} • ${workers.length} worker${workers.length === 1 ? "" : "s"}</div>
      </div>
      <button class="btn btn-sm" id="aw-close">Close</button>
    </div>
    <div style="max-height:55vh;overflow-y:auto;border:1px solid var(--border);border-radius:12px">
      ${workers.map((w) => `<div class="list-row clickable" data-aw-emp="${esc(w.employeeId)}">
        <div>
          <div class="bold">${esc(w.fullName)} <span class="mono small muted">${esc(w.empCode || "")}</span></div>
          <div class="small muted">${esc(w.siteLocation || "")}${w.firmName ? ` • ${esc(w.firmName)}` : ""}</div>
        </div>
        <span class="pill ${alert.severity === "CRITICAL" ? "err" : "warn"}">${esc(w.reason)}</span>
      </div>`).join("")}
    </div>
    <div class="row" style="justify-content:flex-end;margin-top:12px">
      <button class="btn btn-primary" id="aw-go">${esc(alert.actionLabel || "Open Tool")}</button>
    </div>
  `);
  document.querySelector("#aw-close").onclick = closeModal;
  document.querySelector("#aw-go").onclick = () => { closeModal(); navigate(alert.route); };
  document.querySelectorAll("[data-aw-emp]").forEach((row) => {
    row.onclick = () => {
      closeModal();
      openEmployeeDetail(ctx, row.dataset.awEmp);
    };
  });
};

const openChangelogModal = () => {
  const latest = CHANGELOG[0];
  openModal(`
    <div class="row-between" style="margin-bottom:10px">
      <div>
        <h3 style="margin:0">CrewBook v${esc(latest.versionName)} (Build ${latest.versionCode})</h3>
        <div class="small muted">Desktop Web Companion • Live two-way Firestore sync</div>
      </div>
      <button class="btn btn-sm" id="cl-close">Close</button>
    </div>
    <div class="changelog-box">
      ${CHANGELOG.map((r) => `<div class="changelog-entry">
        <div class="row-between"><strong class="mono">v${esc(r.versionName)} (Build ${r.versionCode})</strong><span class="small muted">${esc(r.date)}</span></div>
        <ul>${r.changes.map((c) => `<li>${esc(c)}</li>`).join("")}</ul>
      </div>`).join("")}
    </div>
    <div class="small muted" style="text-align:center;margin-top:6px">Scroll inside box to view all ${CHANGELOG.length} releases</div>
  `);
  document.querySelector("#cl-close").onclick = closeModal;
};

const normalizePayloadFirm = (col, data) => {
  if (!data || typeof data !== "object") return data;
  const out = { ...data };
  if (col !== "profile" && out.firmId) out.firmId = normalizeFirmId(out.firmId, out.firmName);
  if (col === "worker_transfers") {
    if (out.fromFirmId) out.fromFirmId = normalizeFirmId(out.fromFirmId);
    if (out.toFirmId) out.toFirmId = normalizeFirmId(out.toFirmId);
  }
  return out;
};

const saveDoc = async (col, id, data) => {
  if (!user) throw new Error("Not signed in");
  const targetId = col === "profile" ? normalizeFirmId(id, data?.companyName) : id;
  const isExisting = state[col].some((d) => d.id === targetId);
  return upsertDoc(user.uid, col, targetId, normalizePayloadFirm(col, data), isExisting);
};
const deleteDoc = async (col, id) => {
  if (!user) throw new Error("Not signed in");
  return removeDoc(user.uid, col, id);
};
const batchSave = async (col, items) => {
  if (!user) throw new Error("Not signed in");
  const existingSet = new Set(state[col].map((d) => d.id));
  const normalized = items.map((it) => ({
    id: col === "profile" ? normalizeFirmId(it.id, it.data?.companyName) : it.id,
    data: normalizePayloadFirm(col, it.data)
  }));
  return batchUpsertDocs(user.uid, col, normalized, existingSet);
};

// One-time-per-session automatic migration to merge legacy firm IDs & remove duplicate docs
let migrationRan = false;
const FIRM_SCOPED_COLS = [
  "employees", "attendance_entries", "salary_slips", "advances", "site_expenses",
  "ppe_issues", "job_requisitions", "candidates", "monthly_billing", "client_ra_bills",
  "compliance_records", "site_incidents", "exit_settlements"
];
async function runLegacyFirmMigration() {
  if (migrationRan || !user) return;
  migrationRan = true;
  let cleanedProfiles = 0;
  let remappedDocs = 0;
  try {
    // 1. Merge & delete legacy profile docs (utility_engineering -> utility_eng, vedant_engineering -> vedant_eng)
    for (const [legacyId, canonicalId] of Object.entries(LEGACY_FIRM_MAP)) {
      const legacyDoc = state.profile.find((p) => p.id === legacyId);
      if (!legacyDoc) continue;
      const canonDoc = state.profile.find((p) => p.id === canonicalId) || DEFAULT_FIRMS.find((f) => f.id === canonicalId) || {};
      const merged = {};
      for (const k of ["companyName", "shortCode", "ownerName", "phone", "email", "address", "gstNumber", "panNumber", "sitesCsv", "defaultSlipFooter"]) {
        const cv = String(canonDoc[k] || "").trim();
        const lv = String(legacyDoc[k] || "").trim();
        merged[k] = cv || lv;
      }
      await upsertDoc(user.uid, "profile", canonicalId, merged, state.profile.some((p) => p.id === canonicalId));
      await removeDoc(user.uid, "profile", legacyId);
      cleanedProfiles++;
    }
    // 2. Remap any documents across firm-scoped collections pointing to legacy firm IDs
    for (const col of FIRM_SCOPED_COLS) {
      const toFix = state[col].filter((d) => LEGACY_FIRM_MAP[d.firmId]);
      if (toFix.length) {
        const existingSet = new Set(state[col].map((d) => d.id));
        await batchUpsertDocs(user.uid, col, toFix.map((d) => ({
          id: d.id,
          data: { firmId: LEGACY_FIRM_MAP[d.firmId] }
        })), existingSet);
        remappedDocs += toFix.length;
      }
    }
    // 3. Remap deduction_configs (id = {firmId}_{sheetType})
    const legacyCfgs = state.deduction_configs.filter((c) => LEGACY_FIRM_MAP[c.firmId] || Object.keys(LEGACY_FIRM_MAP).some((lid) => c.id.startsWith(`${lid}_`)));
    for (const c of legacyCfgs) {
      const newFid = LEGACY_FIRM_MAP[c.firmId] || normalizeFirmId(c.firmId);
      const newId = `${newFid}_${c.sheetType || "ACTUAL"}`;
      if (!state.deduction_configs.some((x) => x.id === newId)) {
        const { id: _old, userId: _u, createdAt: _ca, updatedAt: _ua, ...rest } = c;
        await upsertDoc(user.uid, "deduction_configs", newId, { ...rest, firmId: newFid }, false);
      }
      if (c.id !== newId) {
        await removeDoc(user.uid, "deduction_configs", c.id);
        remappedDocs++;
      }
    }
    // 4. Remap worker_transfers fromFirmId / toFirmId
    const legacyTransfers = state.worker_transfers.filter((t) => LEGACY_FIRM_MAP[t.fromFirmId] || LEGACY_FIRM_MAP[t.toFirmId]);
    if (legacyTransfers.length) {
      const existingSet = new Set(state.worker_transfers.map((d) => d.id));
      await batchUpsertDocs(user.uid, "worker_transfers", legacyTransfers.map((t) => ({
        id: t.id,
        data: {
          fromFirmId: LEGACY_FIRM_MAP[t.fromFirmId] || t.fromFirmId,
          toFirmId: LEGACY_FIRM_MAP[t.toFirmId] || t.toFirmId
        }
      })), existingSet);
      remappedDocs += legacyTransfers.length;
    }
    if (cleanedProfiles > 0 || remappedDocs > 0) {
      toast(`Cleaned ${cleanedProfiles} duplicate firm(s) & remapped ${remappedDocs} record(s)`, "ok");
    }
  } catch (err) {
    console.error("Legacy firm migration warning:", err);
  }
}

const ctx = {
  state,
  get firmId() { return firmId; },
  get site() { return site; },
  get month() { return month; },
  get theme() { return theme; },
  get user() { return user; },
  firms: getFirms,
  syncText,
  setTheme: applyTheme,
  setScope(fid, st) {
    firmId = fid || ALL_FIRMS_ID;
    site = st || ALL_SITES;
    populateTopbar();
    renderRoute();
  },
  navigate,
  saveDoc,
  deleteDoc,
  batchSave,
  openModal,
  closeModal,
  openAffectedWorkers,
  toast,
  copyText: async (text, okMsg = "Copied!") => {
    const ok = await copyText(text);
    toast(ok ? okMsg : "Could not copy automatically", ok ? "ok" : "err");
    return ok;
  },
  printHtml,
  signOut: () => signOutGoogle()
};

const ROUTE_META = {
  home: { title: "Executive Home", render: (el) => renderHome(el, ctx) },
  site_command: { title: "Site Command Center", render: (el) => renderSiteCommand(el, ctx) },
  crew: { title: "Crew Directory", render: (el) => renderCrew(el, ctx) },
  skills: { title: "Skill Levels & Rates", render: (el) => renderSkillLevels(el, ctx) },
  sheets: { title: "Salary Sheets", render: (el) => renderSalarySheets(el, ctx, "ACTUAL") },
  sheets_actual: { title: "Actual Salary Sheet (Direct Payout)", render: (el) => renderSalarySheets(el, ctx, "ACTUAL") },
  sheets_compliance: { title: "Compliance Salary Sheet (PF / ESIC)", render: (el) => renderSalarySheets(el, ctx, "COMPLIANCE") },
  slips: { title: "Salary Slips", render: (el) => renderSlips(el, ctx) },
  lifecycle: { title: "Worker Lifecycle & F&F", render: (el) => renderLifecycle(el, ctx) },
  hr_letters: { title: "HR Letters & Gate Passes", render: (el) => renderHrLetters(el, ctx) },
  hiring: { title: "Client Hiring Board", render: (el) => renderHiringBoard(el, ctx) },
  ppe: { title: "PPE & Uniform Log", render: (el) => renderPpeLog(el, ctx) },
  advances: { title: "Advance & Bulk Payout", render: (el) => renderAdvances(el, ctx) },
  bank: { title: "Bank NEFT Payout", render: (el) => renderBankPayout(el, ctx) },
  rates: { title: "Actual Rate Uploader", render: (el) => renderRatesAndUploads(el, ctx, "actual_rates") },
  rates_actual: { title: "Actual Rate Uploader", render: (el) => renderRatesAndUploads(el, ctx, "actual_rates") },
  rates_compliance: { title: "Compliance Rate Uploader", render: (el) => renderRatesAndUploads(el, ctx, "compliance_rates") },
  uploads: { title: "Mandays & OT Upload", render: (el) => renderRatesAndUploads(el, ctx, "uploads") },
  importer: { title: "All-in-One Data Importer", render: (el) => renderAllInOneImporter(el, ctx) },
  ra_bills: { title: "Client RA Bills", render: (el) => renderRaBills(el, ctx) },
  profit: { title: "Site Expenses & Profit", render: (el) => renderSiteProfit(el, ctx) },
  rules: { title: "Statutory Rules (2026)", render: (el) => renderDeductionRules(el, ctx) },
  challan: { title: "Statutory Challan", render: (el) => renderChallan(el, ctx) },
  clra: { title: "CLRA Audit Registers", render: (el) => renderClraRegisters(el, ctx) },
  compliance: { title: "Compliance & Calendar", render: (el) => renderComplianceVault(el, ctx) },
  incidents: { title: "HSE Safety Register", render: (el) => renderIncidents(el, ctx) },
  bonus: { title: "Bonus & Gratuity", render: (el) => renderBonusGratuity(el, ctx) },
  settings: { title: "Firms & Settings", render: (el) => renderSettings(el, ctx) }
};

function renderSidebar() {
  const today = new Date().toISOString().slice(0, 10);
  const limit30 = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const activeCrew = state.employees.filter((e) => e.employmentStatus !== "INACTIVE").length;
  const openFnf = state.exit_settlements.filter((f) => f.settlementStatus === "PENDING").length;
  const portalPend = state.employees.filter((e) => (e.employmentStatus === "INACTIVE" || e.dateOfExit) && ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked))).length;
  const unretPpe = state.ppe_issues.filter((p) => p.status === "ISSUED").length;
  const openReqs = state.job_requisitions.filter((r) => r.status !== "FILLED" && r.status !== "CLOSED").length;
  const unpaidSlips = state.salary_slips.filter((s) => s.monthYear === month && s.paymentStatus === "PENDING").length;
  const overdueRa = state.client_ra_bills.filter((b) => b.status !== "PAID" && b.dueDate && b.dueDate < today).length;
  const expDocs = state.compliance_records.filter((r) => r.status !== "FILED" && r.expiryDate && r.expiryDate <= limit30).length;
  const openInc = state.site_incidents.filter((i) => i.status !== "CLOSED").length;
  const critAlerts = detectAllAlerts(state, firmId, site, month, "ACTUAL").filter((a) => a.severity === "CRITICAL").length;

  const groups = [
    {
      label: "Core Operations",
      items: [
        ["home", "Home", critAlerts ? `${critAlerts}` : "", critAlerts ? "danger" : ""],
        ["site_command", "Site Command", "", ""],
        ["crew", "Crew", `${activeCrew}`, ""],
        ["skills", "Skill Levels & Rates", `${(state.skill_levels || []).length || ""}`, ""],
        ["sheets_actual", "Actual Salary Sheet", "", ""],
        ["sheets_compliance", "Compliance Sheet", "", ""],
        ["slips", "Salary Slips", unpaidSlips ? `${unpaidSlips}` : "", unpaidSlips ? "warn" : ""]
      ]
    },
    {
      label: "People & Lifecycle",
      items: [
        ["lifecycle", "Lifecycle & F&F", (openFnf + portalPend) ? `${openFnf + portalPend}` : "", (openFnf + portalPend) ? "warn" : ""],
        ["hr_letters", "HR Letters & Gate Pass", "", ""],
        ["hiring", "Hiring Board", openReqs ? `${openReqs}` : "", ""],
        ["ppe", "PPE & Uniform Log", unretPpe ? `${unretPpe}` : "", ""]
      ]
    },
    {
      label: "Advances & Payouts",
      items: [
        ["advances", "Advances & Bulk Pay", "", ""],
        ["bank", "Bank NEFT Payout", "", ""],
        ["importer", "All-in-One Importer", "6-TAB", ""],
        ["rates_actual", "Actual Rate Upload", "", ""],
        ["rates_compliance", "Comp. Rate Upload", "", ""],
        ["uploads", "Mandays & OT Upload", "", ""]
      ]
    },
    {
      label: "Client & Billing",
      items: [
        ["ra_bills", "Client RA Bills", overdueRa ? `${overdueRa}` : "", overdueRa ? "danger" : ""],
        ["profit", "Expenses & Profit", "", ""]
      ]
    },
    {
      label: "Statutory & Safety",
      items: [
        ["rules", "Statutory Rules", "", ""],
        ["challan", "Statutory Challan", "", ""],
        ["clra", "CLRA Registers", "", ""],
        ["compliance", "Compliance Vault", expDocs ? `${expDocs}` : "", expDocs ? "warn" : ""],
        ["incidents", "HSE Safety Register", openInc ? `${openInc}` : "", openInc ? "danger" : ""],
        ["bonus", "Bonus & Gratuity", "", ""],
        ["settings", "Firms & Settings", "", ""]
      ]
    }
  ];

  const nav = document.querySelector("#sidebar-nav");
  nav.innerHTML = groups.map((g) => `
    <div class="nav-group-label">${esc(g.label)}</div>
    ${g.items.map(([id, label, badge, bcls]) => `
      <button class="nav-item ${route === id ? "active" : ""}" data-nav="${id}">
        <span>${esc(label)}</span>
        ${badge ? `<span class="nav-badge ${bcls}">${esc(badge)}</span>` : ""}
      </button>
    `).join("")}
  `).join("");

  nav.querySelectorAll("[data-nav]").forEach((btn) => {
    btn.onclick = () => {
      document.querySelector("#sidebar").classList.remove("open");
      navigate(btn.dataset.nav);
    };
  });
}

function populateTopbar() {
  const firms = getFirms();
  const firmSel = document.querySelector("#global-firm");
  if (firmId !== ALL_FIRMS_ID && !firms.some((f) => f.id === firmId)) firmId = ALL_FIRMS_ID;
  firmSel.innerHTML = `<option value="${ALL_FIRMS_ID}">All Firms</option>` + firms.map((f) => `<option value="${esc(f.id)}">${esc(f.companyName)}</option>`).join("");
  firmSel.value = firmId;

  const siteList = firmId === ALL_FIRMS_ID
    ? allSitesList(firms, state.employees)
    : sitesForFirm(firms.find((f) => f.id === firmId), state.employees);
  const siteSel = document.querySelector("#global-site");
  siteSel.innerHTML = `<option value="${ALL_SITES}">All Sites</option>` + siteList.map((s) => `<option value="${esc(s)}">${esc(s)}</option>`).join("");
  if (site !== ALL_SITES && !siteList.includes(site)) site = ALL_SITES;
  siteSel.value = site;

  document.querySelector("#global-month").value = month;
}

function navigate(next) {
  if (!ROUTE_META[next]) next = "home";
  route = next;
  window.location.hash = next;
  renderSidebar();
  renderRoute();
}

let renderQueued = false;
function scheduleRefresh() {
  if (renderQueued) return;
  renderQueued = true;
  requestAnimationFrame(() => {
    renderQueued = false;
    populateTopbar();
    renderSidebar();
    const activeEl = document.activeElement;
    const isTypingInForm = activeEl && ["INPUT", "TEXTAREA", "SELECT"].includes(activeEl.tagName) && document.querySelector("#page-content")?.contains(activeEl);
    const modalOpen = !document.querySelector("#modal-root")?.classList.contains("hidden");
    if (!isTypingInForm && !modalOpen) renderRoute();
  });
}

function renderRoute() {
  const meta = ROUTE_META[route] || ROUTE_META.home;
  document.querySelector("#page-title").textContent = meta.title;
  const content = document.querySelector("#page-content");
  meta.render(content);
}

// Boot
applyTheme(theme);
document.querySelector("#btn-theme-cycle").onclick = () => {
  const order = ["system", "light", "dark"];
  applyTheme(order[(order.indexOf(theme) + 1) % order.length]);
};
document.querySelector("#btn-version-badge").onclick = openChangelogModal;
document.querySelector("#btn-mobile-menu").onclick = () => document.querySelector("#sidebar").classList.toggle("open");
document.querySelector("#global-firm").onchange = (e) => { firmId = e.target.value; site = ALL_SITES; populateTopbar(); renderSidebar(); renderRoute(); };
document.querySelector("#global-site").onchange = (e) => { site = e.target.value; renderSidebar(); renderRoute(); };
document.querySelector("#global-month").onchange = (e) => { if (e.target.value) { month = e.target.value; renderSidebar(); renderRoute(); } };

// ---- Install / Bookmark / Desktop Shortcut Helpers ----
const LIVE_APP_URL = "https://sachinnwl.github.io/LABOUR-/";
let deferredInstallPrompt = null;

if ("serviceWorker" in navigator && window.location.protocol.startsWith("http")) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("./sw.js").catch(() => {});
  });
}

window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredInstallPrompt = e;
  document.querySelectorAll("#btn-install-app, #btn-auth-install").forEach((b) => {
    b.textContent = "Install App";
    b.classList.add("btn-primary");
  });
});

window.addEventListener("appinstalled", () => {
  deferredInstallPrompt = null;
  document.querySelectorAll("#btn-install-app, #btn-auth-install").forEach((b) => {
    b.textContent = "Installed ✓";
    b.classList.remove("btn-primary");
  });
  toast("CrewBook Desktop installed to your computer!", "ok");
});

const getCanonicalAppUrl = () => {
  if (window.location.hostname.endsWith(".github.io")) {
    const segs = window.location.pathname.split("/").filter(Boolean);
    const repo = segs.length > 0 && segs[0] !== "web" ? `/${segs[0]}/` : "/";
    return `${window.location.origin}${repo}`;
  }
  if (window.location.protocol.startsWith("http")) {
    return `${window.location.origin}/`;
  }
  return LIVE_APP_URL;
};

const openInstallBookmarkModal = async () => {
  if (deferredInstallPrompt) {
    try {
      deferredInstallPrompt.prompt();
      const res = await deferredInstallPrompt.userChoice;
      if (res?.outcome === "accepted") {
        deferredInstallPrompt = null;
        return;
      }
    } catch { /* fall through to helper modal */ }
  }
  const url = getCanonicalAppUrl();
  const isMac = /Macintosh|Mac OS/i.test(navigator.userAgent || "");
  openModal(`
    <div class="row-between" style="margin-bottom:12px">
      <div>
        <h3 style="margin:0">Bookmark &amp; Desktop Shortcut</h3>
        <div class="small muted">One-click access straight to CrewBook Desktop — no commands or Python needed</div>
      </div>
      <button type="button" class="btn btn-sm" data-close>Close</button>
    </div>
    <div class="stat-tile col" style="gap:8px;margin-bottom:12px">
      <div class="small bold">Permanent Live Link (Bookmarks Bar)</div>
      <div class="row" style="flex-wrap:nowrap">
        <input class="input mono" readonly value="${esc(url)}" style="flex:1;min-width:0" onclick="this.select()" />
        <button type="button" class="btn btn-primary btn-sm" id="ib-copy">Copy</button>
      </div>
      <div class="small muted">Press <strong>${isMac ? "⌘+D" : "Ctrl+D"}</strong> right now in Chrome to bookmark it forever. Or in Chrome click <strong>⋮ → Cast, save, and share → Install page as app</strong> to pin an icon to your desktop/taskbar.</div>
    </div>
    <div class="grid-2">
      <button type="button" class="btn" id="ib-dl-url">Download Windows Shortcut (.url)</button>
      <button type="button" class="btn" id="ib-dl-bat">Download Chrome App Launcher (.bat)</button>
      <button type="button" class="btn" id="ib-dl-mac">Download Mac App Launcher (.command)</button>
      <button type="button" class="btn" id="ib-dl-bm">Download Chrome Bookmark (.html)</button>
    </div>
  `);
  document.querySelector("#ib-copy").onclick = async () => {
    const ok = await copyText(url);
    toast(ok ? "Link copied — press Ctrl+D to bookmark!" : "Copy failed", ok ? "ok" : "err");
  };
  document.querySelector("#ib-dl-url").onclick = () => {
    downloadTextFile("CrewBook Desktop.url", `[InternetShortcut]\r\nURL=${url}\r\n`);
    toast("Downloaded CrewBook Desktop.url — move it to your Desktop!", "ok");
  };
  document.querySelector("#ib-dl-bat").onclick = () => {
    const bat = `@echo off\r\ntitle CrewBook Desktop\r\nset "URL=${url}"\r\nif exist "%ProgramFiles%\\Google\\Chrome\\Application\\chrome.exe" (start "" "%ProgramFiles%\\Google\\Chrome\\Application\\chrome.exe" --app=%URL% & goto :eof)\r\nif exist "%ProgramFiles(x86)%\\Google\\Chrome\\Application\\chrome.exe" (start "" "%ProgramFiles(x86)%\\Google\\Chrome\\Application\\chrome.exe" --app=%URL% & goto :eof)\r\nif exist "%LocalAppData%\\Google\\Chrome\\Application\\chrome.exe" (start "" "%LocalAppData%\\Google\\Chrome\\Application\\chrome.exe" --app=%URL% & goto :eof)\r\nstart "" "%URL%"\r\n`;
    downloadTextFile("Open CrewBook Desktop.bat", bat);
    toast("Downloaded Chrome App Launcher (.bat)!", "ok");
  };
  document.querySelector("#ib-dl-mac").onclick = () => {
    const sh = `#!/bin/bash\nURL="${url}"\nif [ -d "/Applications/Google Chrome.app" ]; then\n  open -na "Google Chrome" --args --app="$URL"\nelse\n  open "$URL"\nfi\n`;
    downloadTextFile("Open CrewBook Desktop.command", sh);
    toast("Downloaded Mac Launcher (.command)!", "ok");
  };
  document.querySelector("#ib-dl-bm").onclick = () => {
    const bm = `<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV="Content-Type" CONTENT="text/html; charset=UTF-8">\n<TITLE>CrewBook Desktop</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n  <DT><A HREF="${url}">CrewBook Desktop</A>\n</DL><p>\n`;
    downloadTextFile("CrewBook Bookmark.html", bm, "text/html;charset=utf-8;");
    toast("Downloaded — import via Chrome Bookmark Manager (Ctrl+Shift+O)", "ok");
  };
};

document.querySelector("#btn-install-app")?.addEventListener("click", openInstallBookmarkModal);
document.querySelector("#btn-auth-install")?.addEventListener("click", openInstallBookmarkModal);
document.querySelector("#btn-auth-copy-link")?.addEventListener("click", async () => {
  const ok = await copyText(getCanonicalAppUrl());
  toast(ok ? "Link copied — press Ctrl+D in Chrome to bookmark!" : "Could not copy", ok ? "ok" : "err");
});

consumeRedirectResult().catch((err) => {
  const errEl = document.querySelector("#auth-error");
  if (errEl && err) {
    errEl.textContent = formatAuthError(err);
    errEl.classList.remove("hidden");
  }
});

document.querySelector("#btn-google-signin").onclick = async () => {
  const errEl = document.querySelector("#auth-error");
  const btn = document.querySelector("#btn-google-signin");
  errEl.classList.add("hidden");
  btn.disabled = true;
  try {
    await signInGoogle();
  } catch (err) {
    errEl.textContent = formatAuthError(err);
    errEl.classList.remove("hidden");
  } finally {
    btn.disabled = false;
  }
};

window.addEventListener("hashchange", () => {
  const h = window.location.hash.replace(/^#/, "");
  if (h && ROUTE_META[h] && h !== route) navigate(h);
});

// ---- PC Access Session Security Gate ----
const SESSION_KEY = "crewbook_pc_session_id";
let sessionId = localStorage.getItem(SESSION_KEY) || "";
if (!sessionId) {
  sessionId = `pc_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
  localStorage.setItem(SESSION_KEY, sessionId);
}
let matchCode = String(Math.floor(1000 + Math.random() * 9000));
const deviceLabel = detectDeviceLabel();
let unsubConfig = null;
let unsubSession = null;
let latestPcConfig = { enabled: true, pairingCodeHash: "", pairingExpiresAt: 0 };
let latestPcSession = null;
let dataSyncActive = false;
let sessionRequestSent = false;

const showView = (name) => {
  document.querySelector("#auth-view").classList.toggle("hidden", name !== "auth");
  document.querySelector("#approval-view").classList.toggle("hidden", name !== "approval");
  document.querySelector("#app-shell").classList.toggle("hidden", name !== "app");
};

const clearInMemoryState = () => {
  for (const c of COLLECTIONS) state[c] = [];
  loadedCols = new Set();
};

const stopDataSync = () => {
  if (unsubAll) { unsubAll(); unsubAll = null; }
  dataSyncActive = false;
  migrationRan = false;
  clearInMemoryState();
};

const startDataSync = () => {
  if (dataSyncActive || !user) return;
  dataSyncActive = true;
  showView("app");
  const initialHash = window.location.hash.replace(/^#/, "");
  if (initialHash && ROUTE_META[initialHash]) route = initialHash;

  syncStatus = "connecting";
  updateSyncPill();
  populateTopbar();
  renderSidebar();
  renderRoute();

  unsubAll = subscribeAllCollections(
    user.uid,
    (colName, docs) => {
      state[colName] = docs;
      loadedCols.add(colName);
      if (loadedCols.size >= COLLECTIONS.length) {
        syncStatus = "online";
        runLegacyFirmMigration();
      }
      updateSyncPill();
      scheduleRefresh();
    },
    (colName, err) => {
      console.error(`Firestore sync error on ${colName}:`, err);
      syncStatus = "error";
      updateSyncPill();
      toast(`Sync issue on ${colName}: ${err.message}`, "err");
    }
  );
};

const evaluatePcAccess = async () => {
  if (!user) { stopDataSync(); showView("auth"); return; }

  const enabled = latestPcConfig?.enabled !== false;
  const session = latestPcSession;
  const now = Date.now();
  const banner = document.querySelector("#approval-status-banner");
  const statusText = document.querySelector("#approval-status-text");
  document.querySelector("#approval-device-label").textContent = `${deviceLabel} • ${user.email || ""}`;
  document.querySelector("#approval-match-code").textContent = session?.matchCode || matchCode;

  if (!enabled) {
    stopDataSync();
    showView("approval");
    banner.classList.add("err");
    statusText.textContent = "PC access is currently paused in CrewBook Android (More → PC & Desktop Access).";
    return;
  }

  const isApproved = session?.status === "APPROVED" && (!session.expiresAtMs || session.expiresAtMs > now);
  if (isApproved) {
    banner.classList.remove("err");
    startDataSync();
    return;
  }

  stopDataSync();
  showView("approval");

  if (session?.status === "DENIED") {
    banner.classList.add("err");
    statusText.textContent = "Request denied from your phone. Click Resend Phone Pop-up or enter a 6-digit code.";
  } else if (session?.status === "REVOKED") {
    banner.classList.add("err");
    statusText.textContent = "This PC session was locked/revoked from your phone. Request approval again to unlock.";
  } else if (session?.status === "APPROVED" && session.expiresAtMs && session.expiresAtMs <= now) {
    banner.classList.add("err");
    statusText.textContent = "Session expired after 12 hours. Request approval again or enter a 6-digit code.";
  } else {
    banner.classList.remove("err");
    statusText.textContent = "Waiting for Approve pop-up on your CrewBook Android app…";
    if (!sessionRequestSent) {
      sessionRequestSent = true;
      const isFreshPending = session?.status === "PENDING" && session.matchCode && (now - (session.requestedAtMs || 0)) < 15 * 60 * 1000;
      if (isFreshPending) {
        matchCode = session.matchCode;
        document.querySelector("#approval-match-code").textContent = matchCode;
      } else {
        matchCode = String(Math.floor(1000 + Math.random() * 9000));
        document.querySelector("#approval-match-code").textContent = matchCode;
        try {
          await createOrRequestPcSession(user.uid, sessionId, matchCode, deviceLabel, Boolean(session));
        } catch (err) {
          console.error("PC approval request failed:", err);
          document.querySelector("#approval-error").textContent = err.message || "Could not send phone approval request.";
          document.querySelector("#approval-error").classList.remove("hidden");
        }
      }
    }
  }
};

document.querySelector("#btn-resend-approval").onclick = async () => {
  if (!user) return;
  const errEl = document.querySelector("#approval-error");
  errEl.classList.add("hidden");
  matchCode = String(Math.floor(1000 + Math.random() * 9000));
  document.querySelector("#approval-match-code").textContent = matchCode;
  sessionRequestSent = true;
  try {
    await createOrRequestPcSession(user.uid, sessionId, matchCode, deviceLabel, Boolean(latestPcSession));
    toast("Approval pop-up sent to your phone", "ok");
  } catch (err) {
    errEl.textContent = err.message || "Could not resend request.";
    errEl.classList.remove("hidden");
  }
};

document.querySelector("#pairing-code-form").onsubmit = async (e) => {
  e.preventDefault();
  if (!user) return;
  const errEl = document.querySelector("#approval-error");
  errEl.classList.add("hidden");
  const raw = document.querySelector("#pairing-code-input").value.replace(/\D/g, "");
  if (raw.length !== 6) {
    errEl.textContent = "Please enter the full 6-digit code shown in CrewBook Android.";
    errEl.classList.remove("hidden");
    return;
  }
  if (!latestPcConfig?.pairingCodeHash || !latestPcConfig?.pairingExpiresAt || Date.now() > latestPcConfig.pairingExpiresAt) {
    errEl.textContent = "No active code or code expired. Open More → PC & Desktop Access on your phone and tap New Code.";
    errEl.classList.remove("hidden");
    return;
  }
  const enteredHash = await sha256Hex(raw);
  if (enteredHash !== latestPcConfig.pairingCodeHash) {
    errEl.textContent = "Incorrect 6-digit code. Check your phone screen and try again.";
    errEl.classList.remove("hidden");
    return;
  }
  try {
    await approvePcSessionByCode(user.uid, sessionId, matchCode, deviceLabel, Boolean(latestPcSession));
    document.querySelector("#pairing-code-input").value = "";
    toast("PC unlocked with 6-digit code", "ok");
  } catch (err) {
    errEl.textContent = err.message || "Failed to unlock PC session.";
    errEl.classList.remove("hidden");
  }
};

document.querySelector("#btn-approval-signout").onclick = () => signOutGoogle();
document.querySelector("#btn-lock-pc").onclick = async () => {
  if (!user) return;
  try {
    await revokePcSession(user.uid, sessionId);
    sessionRequestSent = false;
    toast("PC session locked", "ok");
  } catch (err) {
    toast(err.message || "Could not lock session", "err");
  }
};

watchAuth(async (u) => {
  stopDataSync();
  if (unsubConfig) { unsubConfig(); unsubConfig = null; }
  if (unsubSession) { unsubSession(); unsubSession = null; }
  latestPcConfig = { enabled: true, pairingCodeHash: "", pairingExpiresAt: 0 };
  latestPcSession = null;
  sessionRequestSent = false;

  if (!u) {
    user = null;
    showView("auth");
    return;
  }

  // Strict owner Google account allow-list lock on Desktop Web Companion
  const signedEmail = String(u.email || "").trim().toLowerCase();
  if (signedEmail !== OWNER_EMAIL.toLowerCase()) {
    const errEl = document.querySelector("#auth-error");
    errEl.textContent = `Access restricted to the CrewBook owner account (${OWNER_EMAIL}). Signed out ${u.email || "unauthorized account"}.`;
    errEl.classList.remove("hidden");
    user = null;
    showView("auth");
    await signOutGoogle();
    return;
  }

  user = u;
  document.querySelector("#auth-error").classList.add("hidden");
  document.querySelector("#approval-error").classList.add("hidden");
  showView("approval");

  let configLoaded = false;
  let sessionLoaded = false;
  const maybeEvaluate = () => {
    if (configLoaded && sessionLoaded) evaluatePcAccess();
  };

  unsubConfig = subscribePcAccessConfig(
    u.uid,
    (cfg) => { latestPcConfig = cfg; configLoaded = true; maybeEvaluate(); },
    (err) => { console.error("pc_access_config error:", err); configLoaded = true; maybeEvaluate(); }
  );
  unsubSession = subscribePcSession(
    u.uid,
    sessionId,
    (sess) => { latestPcSession = sess; sessionLoaded = true; maybeEvaluate(); },
    (err) => { console.error("pc_sessions error:", err); sessionLoaded = true; maybeEvaluate(); }
  );
});

