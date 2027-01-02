import {
  COLLECTIONS, SKILL_REGISTRY_ID, AI_BRIEFING_DOC_ID, isInternalProfileDocId, isPermissionDenied, OWNER_EMAIL, signInGoogle, consumeRedirectResult, formatAuthError, signOutGoogle, watchAuth,
  subscribeAllCollections, upsertDoc, removeDoc, batchUpsertDocs,
  sha256Hex, detectDeviceLabel, subscribePcAccessConfig, subscribePcSession,
  createOrRequestPcSession, approvePcSessionByCode, revokePcSession
} from "./firebase-sync.js";
import {
  DEFAULT_FIRMS, ALL_FIRMS_ID, ALL_SITES, CHANGELOG, LEGACY_FIRM_MAP, normalizeFirmId,
  normalizeBreakup, breakupTotal, isBreakupConfigured, emptyBreakup, formatInr,
  canonicalSiteName, currentMonthKey, esc, sitesForFirm, allSitesList, detectAllAlerts, copyText, downloadTextFile
} from "./engines.js";
import {
  renderHome, renderSiteCommand, renderCrew, openEmployeeDetail, openEmployeeModal,
  renderSalarySheets, renderSlips
} from "./modules-core.js";
import {
  renderAdvances, renderBankPayout, renderRatesAndUploads, renderSkillLevels,
  renderLifecycle, renderPpeLog, renderHiringBoard, renderHrLetters, openHrLetterFlow
} from "./modules-ops.js";
import {
  renderRaBills, renderSiteProfit, renderDeductionRules, renderChallan,
  renderClraRegisters, renderComplianceVault, renderIncidents,
  renderBonusGratuity, renderSettings
} from "./modules-admin.js";
import { renderAllInOneImporter } from "./importer.js";
import { parseGstSnapshotFromProfileDocs, computeGstKpis } from "./gst-engine.js";
import { renderGstBilling } from "./modules-gst.js";
import {
  showConfirmDialog, showPromptDialog, showToast,
  isDialogOpen, closeTopDialog, renderErrorCard, installGlobalErrorBoundary
} from "./ui-primitives.js";
import { renderHubShell, resolveHubRoute } from "./hubs.js";
import { shouldShowOptionalModule } from "./v54-bridges.js";

const hubTabs = {
  billing_hub: "documents",
  payroll_hub: "sheets",
  compliance_hub: "challan",
  site_ops: "overview",
  hr_hub: "lifecycle"
};

const state = Object.fromEntries(COLLECTIONS.map((c) => [c, []]));
let gstStateCache = { settings: { defaultFirmId: "utility", byFirm: {}, updatedAtMs: 0 }, parties: [], items: [], documents: [], payments: [], stockMovements: [], maxShardBytes: 0, totalCloudBytes: 0 };
let aiBriefingCache = null;
let pendingInvoiceDraft = null;
let siteOpsShowPpe = false;
let siteOpsShowSafety = false;
let user = null;
let unsubAll = null;
let route = "home";
let firmId = ALL_FIRMS_ID;
let site = ALL_SITES;
let month = currentMonthKey();
let syncStatus = "connecting";
let loadedCols = new Set();
let isBrowserOnline = typeof navigator !== "undefined" ? navigator.onLine !== false : true;
let pendingWritesCount = 0;
let lastWriteError = "";
let recoveredBannerTimer = null;
let showRecoveredBanner = false;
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

let rawEmployeesCache = [];
let rawSkillLevelsCache = [];
let skillRegistryCache = { skills: [], assignments: {}, empCompBreakups: {} };

const parseSkillRegistry = (rawJson) => {
  if (!rawJson) return { skills: [], assignments: {}, empCompBreakups: {} };
  try {
    const parsed = JSON.parse(rawJson);
    const skills = Array.isArray(parsed?.skills)
      ? parsed.skills.filter((s) => s && s.id && s.name).map((s) => {
          const bk = normalizeBreakup({
            compBasic: s.compBasic,
            compDa: s.compDa,
            compHra: s.compHra,
            compTeaCanteen: s.compTeaCanteen,
            compConveyance: s.compConveyance,
            compWashing: s.compWashing,
            compLeaveWithWages: s.compLeaveWithWages,
            customAmounts: s.compCustomAmounts || s.customAmounts || {}
          });
          return {
            id: String(s.id),
            firmId: String(s.firmId || "").trim() === ALL_FIRMS_ID ? "" : String(s.firmId || "").trim(),
            siteLocation: (() => {
              const raw = String(s.siteLocation || "").trim();
              return raw && raw.toLowerCase() !== ALL_SITES.toLowerCase() ? canonicalSiteName(raw) : "";
            })(),
            name: String(s.name),
            shortCode: String(s.shortCode || ""),
            actualDailyRate: Number(s.actualDailyRate) || 0,
            actualOtHourlyRate: Number(s.actualOtHourlyRate) || 0,
            complianceDailyRate: Number(s.complianceDailyRate) || 0,
            complianceOtHourlyRate: Number(s.complianceOtHourlyRate) || 0,
            compBasic: bk.basic,
            compDa: bk.da,
            compHra: bk.hra,
            compTeaCanteen: bk.teaCanteen,
            compConveyance: bk.conveyance,
            compWashing: bk.washing,
            compLeaveWithWages: bk.leaveWithWages,
            compCustomAmounts: bk.customAmounts || {},
            complianceBreakup: bk,
            sortOrder: Number(s.sortOrder) || 0,
            notes: String(s.notes || "")
          };
        })
      : [];
    const assignments = parsed?.assignments && typeof parsed.assignments === "object"
      ? Object.fromEntries(Object.entries(parsed.assignments).filter(([k, v]) => k && v))
      : {};
    const empCompBreakups = {};
    if (parsed?.empCompBreakups && typeof parsed.empCompBreakups === "object") {
      for (const [empId, rawBk] of Object.entries(parsed.empCompBreakups)) {
        if (!empId) continue;
        const clean = normalizeBreakup(rawBk);
        if (isBreakupConfigured(clean)) empCompBreakups[empId] = clean;
      }
    }
    return { skills, assignments, empCompBreakups };
  } catch {
    return { skills: [], assignments: {}, empCompBreakups: {} };
  }
};

const rebuildMergedSkillViews = () => {
  const skillMap = new Map();
  for (const s of rawSkillLevelsCache) if (s?.id) skillMap.set(s.id, s);
  for (const s of skillRegistryCache.skills) if (s?.id) skillMap.set(s.id, s);
  state.skill_levels = [...skillMap.values()].sort(
    (a, b) => (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0) || String(a.name || "").localeCompare(String(b.name || ""))
  );
  state.employees = rawEmployeesCache.map((emp) => {
    const regSkillId = skillRegistryCache.assignments[emp.id];
    if (!emp.skillLevelId && regSkillId) {
      return {
        ...emp,
        skillLevelId: regSkillId,
        skillLevelName: skillMap.get(regSkillId)?.name || emp.skillLevelName || ""
      };
    }
    return emp;
  });
};

const writeSkillRegistry = async (nextPayload) => {
  if (!user) throw new Error("Not signed in");
  const isExisting = state.profile.some((p) => p.id === SKILL_REGISTRY_ID);
  const cleanSkills = (nextPayload.skills || []).map((s) => {
    const bk = normalizeBreakup(s.complianceBreakup || {
      compBasic: s.compBasic,
      compDa: s.compDa,
      compHra: s.compHra,
      compTeaCanteen: s.compTeaCanteen,
      compConveyance: s.compConveyance,
      compWashing: s.compWashing,
      compLeaveWithWages: s.compLeaveWithWages,
      customAmounts: s.compCustomAmounts || s.customAmounts || {}
    });
    return {
      id: String(s.id),
      firmId: String(s.firmId || "").trim(),
      siteLocation: String(s.siteLocation || "").trim(),
      name: String(s.name || ""),
      shortCode: String(s.shortCode || ""),
      actualDailyRate: Math.max(0, Number(s.actualDailyRate) || 0),
      actualOtHourlyRate: Math.max(0, Number(s.actualOtHourlyRate) || 0),
      complianceDailyRate: Math.max(0, Number(s.complianceDailyRate) || 0),
      complianceOtHourlyRate: Math.max(0, Number(s.complianceOtHourlyRate) || 0),
      compBasic: bk.basic,
      compDa: bk.da,
      compHra: bk.hra,
      compTeaCanteen: bk.teaCanteen,
      compConveyance: bk.conveyance,
      compWashing: bk.washing,
      compLeaveWithWages: bk.leaveWithWages,
      compCustomAmounts: bk.customAmounts || {},
      sortOrder: Number(s.sortOrder) || 0,
      notes: String(s.notes || "")
    };
  });
  const cleanEmpBreakups = {};
  const rawMap = nextPayload.empCompBreakups !== undefined ? nextPayload.empCompBreakups : skillRegistryCache.empCompBreakups;
  for (const [empId, rawBk] of Object.entries(rawMap || {})) {
    if (!empId) continue;
    const bk = normalizeBreakup(rawBk);
    if (isBreakupConfigured(bk)) cleanEmpBreakups[empId] = bk;
  }
  const cleanAssign = { ...(nextPayload.assignments !== undefined ? nextPayload.assignments : skillRegistryCache.assignments) };
  const json = JSON.stringify({
    v: 3,
    skills: cleanSkills,
    assignments: cleanAssign,
    empCompBreakups: cleanEmpBreakups
  });
  await upsertDoc(user.uid, "profile", SKILL_REGISTRY_ID, {
    companyName: "Skill Registry",
    shortCode: "SKL",
    ownerName: "",
    phone: "",
    email: "",
    address: "",
    gstNumber: "",
    panNumber: "",
    sitesCsv: "",
    defaultSlipFooter: json
  }, isExisting);
  skillRegistryCache = {
    skills: cleanSkills.map((s) => ({
      ...s,
      complianceBreakup: normalizeBreakup(s)
    })),
    assignments: cleanAssign,
    empCompBreakups: cleanEmpBreakups
  };
  rebuildMergedSkillViews();
};

const updateSkillAssignments = async (changes) => {
  const entries = Object.entries(changes || {});
  if (!entries.length) return;
  const nextAssign = { ...skillRegistryCache.assignments };
  for (const [empId, skillId] of entries) {
    if (!empId) continue;
    if (skillId) nextAssign[empId] = skillId;
    else delete nextAssign[empId];
  }
  await writeSkillRegistry({ skills: skillRegistryCache.skills, assignments: nextAssign, empCompBreakups: skillRegistryCache.empCompBreakups });
};

const resolveComplianceBreakup = (emp) => {
  if (!emp) return emptyBreakup();
  const empBk = skillRegistryCache.empCompBreakups[emp.id];
  if (empBk && isBreakupConfigured(empBk)) return normalizeBreakup(empBk);
  const sk = emp.skillLevelId ? state.skill_levels.find((s) => s.id === emp.skillLevelId) : null;
  if (sk) {
    const skBk = normalizeBreakup(sk.complianceBreakup || sk);
    if (isBreakupConfigured(skBk)) return skBk;
  }
  return emptyBreakup();
};

const saveEmployeeComplianceBreakup = async (empId, breakup) => {
  if (!empId) return;
  const clean = normalizeBreakup(breakup);
  const next = { ...skillRegistryCache.empCompBreakups };
  if (isBreakupConfigured(clean)) next[empId] = clean;
  else delete next[empId];
  await writeSkillRegistry({
    skills: skillRegistryCache.skills,
    assignments: skillRegistryCache.assignments,
    empCompBreakups: next
  });
};

const saveBulkEmployeeComplianceBreakups = async (changesMap) => {
  const entries = Object.entries(changesMap || {});
  if (!entries.length) return;
  const next = { ...skillRegistryCache.empCompBreakups };
  for (const [empId, rawBk] of entries) {
    if (!empId) continue;
    const clean = normalizeBreakup(rawBk);
    if (isBreakupConfigured(clean)) next[empId] = clean;
    else delete next[empId];
  }
  await writeSkillRegistry({
    skills: skillRegistryCache.skills,
    assignments: skillRegistryCache.assignments,
    empCompBreakups: next
  });
};

const getFirms = () => {
  const byId = new Map(DEFAULT_FIRMS.map((f) => [f.id, { ...f }]));
  const nameToCanonical = new Map(DEFAULT_FIRMS.map((f) => [f.companyName.trim().toLowerCase(), f.id]));
  for (const raw of state.profile) {
    if (!raw || isInternalProfileDocId(raw.id)) continue;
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
    // Always keep canonical ID and normalized Title Case sitesCsv
    merged.id = key;
    if (merged.sitesCsv) {
      merged.sitesCsv = [...new Set(String(merged.sitesCsv).split(",").map((s) => canonicalSiteName(s)).filter(Boolean))].join(", ");
    }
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

const updateSyncStatusBar = () => {
  const bar = document.querySelector("#sync-status-bar");
  const textEl = document.querySelector("#sync-status-bar-text");
  const retryBtn = document.querySelector("#sync-status-retry");
  if (!bar || !textEl) return;

  if (!isBrowserOnline) {
    bar.className = "sync-status-bar";
    textEl.textContent = "Offline — changes are cached locally and will sync automatically.";
    retryBtn?.classList.add("hidden");
  } else if (lastWriteError || syncStatus === "error") {
    bar.className = "sync-status-bar error";
    textEl.textContent = lastWriteError || "Sync error — check network or permissions and retry.";
    retryBtn?.classList.remove("hidden");
  } else if (pendingWritesCount > 0) {
    bar.className = "sync-status-bar syncing";
    textEl.textContent = `Syncing ${pendingWritesCount} pending change${pendingWritesCount === 1 ? "" : "s"}…`;
    retryBtn?.classList.add("hidden");
  } else if (showRecoveredBanner) {
    bar.className = "sync-status-bar online";
    textEl.textContent = "Back online — all changes synced live.";
    retryBtn?.classList.add("hidden");
  } else {
    bar.className = "sync-status-bar hidden";
    retryBtn?.classList.add("hidden");
  }
};

const trackWrite = async (fn) => {
  pendingWritesCount++;
  lastWriteError = "";
  updateSyncStatusBar();
  try {
    const res = await fn();
    return res;
  } catch (err) {
    lastWriteError = String(err?.message || "A change could not sync right now.");
    throw err;
  } finally {
    pendingWritesCount = Math.max(0, pendingWritesCount - 1);
    updateSyncStatusBar();
  }
};

const updateSyncPill = () => {
  const el = document.querySelector("#sync-indicator");
  if (el) {
    el.className = `sync-pill ${!isBrowserOnline ? "error" : syncStatus === "online" ? "online" : syncStatus === "error" ? "error" : ""}`;
    el.querySelector("span:last-child").textContent = !isBrowserOnline ? "Offline (cached)" : syncStatus === "online" ? "Synced live" : syncStatus === "error" ? "Sync error" : `Syncing ${loadedCols.size}/${COLLECTIONS.length}`;
  }
  const gp = document.querySelector("#btn-global-status");
  const gt = document.querySelector("#global-status-text");
  if (gp && gt) {
    if (!isBrowserOnline) {
      gp.className = "global-status-pill warn";
      gt.textContent = "Offline";
    } else if (syncStatus === "error") {
      gp.className = "global-status-pill crit";
      gt.textContent = "Sync error";
    } else if (syncStatus !== "online") {
      gp.className = "global-status-pill";
      gt.textContent = `Syncing ${loadedCols.size}/${COLLECTIONS.length}`;
    } else {
      const alerts = detectAllAlerts(state, firmId, site, month, "ACTUAL");
      const crit = alerts.filter((a) => a.severity === "CRITICAL").length;
      if (crit > 0) {
        gp.className = "global-status-pill crit";
        gt.textContent = `${crit} critical`;
      } else if (alerts.length > 0) {
        gp.className = "global-status-pill warn";
        gt.textContent = `${alerts.length} alert${alerts.length === 1 ? "" : "s"}`;
      } else {
        gp.className = "global-status-pill ok";
        gt.textContent = "All clear";
      }
    }
  }
  updateSyncStatusBar();
};

const toast = (msg, kind = "", opts = {}) => showToast(msg, kind, opts);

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
  if (isDialogOpen()) {
    e.preventDefault();
    closeTopDialog(false);
    return;
  }
  if (document.querySelector("#ocr-overlay")) return;
  const qj = document.querySelector("#quick-jump-root");
  if (qj && !qj.classList.contains("hidden")) return;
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
    <div class="row" style="justify-content:flex-end;gap:8px;margin-top:12px">
      ${alert.syncChanges?.length ? `<button class="btn btn-primary" id="aw-sync">Sync All (${alert.syncChanges.length})</button>` : ""}
      <button class="btn ${alert.syncChanges?.length ? "" : "btn-primary"}" id="aw-go">${esc(alert.actionLabel || "Open Tool")}</button>
    </div>
  `);
  document.querySelector("#aw-close").onclick = closeModal;
  const syncBtn = document.querySelector("#aw-sync");
  if (syncBtn && alert.syncChanges?.length) {
    syncBtn.onclick = async () => {
      syncBtn.disabled = true;
      syncBtn.textContent = "Syncing…";
      try {
        await batchSave("employees", alert.syncChanges);
        closeModal();
        toast(`Synced rates for ${alert.syncChanges.length} worker(s)!`, "ok");
      } catch (err) {
        toast(`Sync failed: ${err.message}`, "err");
        syncBtn.disabled = false;
        syncBtn.textContent = `Sync All (${alert.syncChanges.length})`;
      }
    };
  }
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

const saveDoc = (col, id, data) => trackWrite(async () => {
  if (!user) throw new Error("Not signed in");
  const normalized = normalizePayloadFirm(col, data);
  const targetId = col === "profile" && !isInternalProfileDocId(id)
    ? normalizeFirmId(id, normalized?.companyName)
    : id;
  if (col === "skill_levels") {
    const cleanFirm = String(normalized.firmId || "").trim() === ALL_FIRMS_ID ? "" : String(normalized.firmId || "").trim();
    const rawSite = String(normalized.siteLocation || "").trim();
    const cleanSite = rawSite && rawSite.toLowerCase() !== ALL_SITES.toLowerCase() ? canonicalSiteName(rawSite) : "";
    const bk = normalizeBreakup(normalized.complianceBreakup || {
      compBasic: normalized.compBasic,
      compDa: normalized.compDa,
      compHra: normalized.compHra,
      compTeaCanteen: normalized.compTeaCanteen,
      compConveyance: normalized.compConveyance,
      compWashing: normalized.compWashing,
      compLeaveWithWages: normalized.compLeaveWithWages,
      customAmounts: normalized.compCustomAmounts || normalized.customAmounts || {}
    });
    const derivedCompRate = isBreakupConfigured(bk) ? breakupTotal(bk) : Math.max(0, Number(normalized.complianceDailyRate) || 0);
    const skillObj = {
      id: targetId,
      ...normalized,
      firmId: cleanFirm,
      siteLocation: cleanSite,
      complianceDailyRate: derivedCompRate,
      compBasic: bk.basic,
      compDa: bk.da,
      compHra: bk.hra,
      compTeaCanteen: bk.teaCanteen,
      compConveyance: bk.conveyance,
      compWashing: bk.washing,
      compLeaveWithWages: bk.leaveWithWages,
      compCustomAmounts: bk.customAmounts || {},
      complianceBreakup: bk
    };
    // Persist firm/site-scoped skills cleanly in cb_skill_registry so zero permission errors occur
    const nextSkills = [...skillRegistryCache.skills.filter((s) => s.id !== targetId), skillObj];
    await writeSkillRegistry({ skills: nextSkills, assignments: skillRegistryCache.assignments, empCompBreakups: skillRegistryCache.empCompBreakups });
    if (!cleanFirm && !cleanSite) {
      const { firmId: _f, siteLocation: _s, ...legacyData } = skillObj;
      const isExisting = rawSkillLevelsCache.some((d) => d.id === targetId);
      await upsertDoc(user.uid, col, targetId, legacyData, isExisting).catch(() => {});
    }
    return targetId;
  }
  if (col === "employees") {
    const isExisting = rawEmployeesCache.some((d) => d.id === targetId);
    const hasSkillKeys = normalized.skillLevelId !== undefined || normalized.skillLevelName !== undefined;
    try {
      const savedId = await upsertDoc(user.uid, col, targetId, normalized, isExisting);
      if (normalized.skillLevelId !== undefined) {
        await updateSkillAssignments({ [savedId]: String(normalized.skillLevelId || "") }).catch(() => {});
      }
      return savedId;
    } catch (err) {
      if (!hasSkillKeys || !isPermissionDenied(err)) throw err;
      const safe = { ...normalized };
      const skillId = String(safe.skillLevelId || "");
      delete safe.skillLevelId;
      delete safe.skillLevelName;
      const savedId = await upsertDoc(user.uid, col, targetId, safe, isExisting);
      await updateSkillAssignments({ [savedId]: skillId }).catch(() => {});
      return savedId;
    }
  }
  const isExisting = state[col].some((d) => d.id === targetId);
  return upsertDoc(user.uid, col, targetId, normalized, isExisting);
});
const deleteDoc = (col, id) => trackWrite(async () => {
  if (!user) throw new Error("Not signed in");
  if (col === "skill_levels") {
    let nativeErr = null;
    try {
      await removeDoc(user.uid, col, id);
    } catch (err) {
      if (!isPermissionDenied(err)) throw err;
      nativeErr = err;
    }
    const nextSkills = skillRegistryCache.skills.filter((s) => s.id !== id);
    const nextAssign = Object.fromEntries(Object.entries(skillRegistryCache.assignments).filter(([, sid]) => sid !== id));
    if (nativeErr || nextSkills.length !== skillRegistryCache.skills.length || Object.keys(nextAssign).length !== Object.keys(skillRegistryCache.assignments).length) {
      await writeSkillRegistry({ skills: nextSkills, assignments: nextAssign, empCompBreakups: skillRegistryCache.empCompBreakups });
    }
    return;
  }
  return removeDoc(user.uid, col, id);
});
const batchSave = (col, items) => trackWrite(async () => {
  if (!user) throw new Error("Not signed in");
  if (col === "skill_levels") {
    const map = new Map(skillRegistryCache.skills.map((s) => [s.id, s]));
    for (const it of items) {
      const cleanFirm = String(it.data?.firmId || "").trim() === ALL_FIRMS_ID ? "" : String(it.data?.firmId || "").trim();
      const rawSite = String(it.data?.siteLocation || "").trim();
      const cleanSite = rawSite && rawSite.toLowerCase() !== ALL_SITES.toLowerCase() ? canonicalSiteName(rawSite) : "";
      map.set(it.id, { id: it.id, ...it.data, firmId: cleanFirm, siteLocation: cleanSite });
    }
    await writeSkillRegistry({ skills: [...map.values()], assignments: skillRegistryCache.assignments, empCompBreakups: skillRegistryCache.empCompBreakups });
    return;
  }
  const existingSet = new Set((col === "employees" ? rawEmployeesCache : state[col]).map((d) => d.id));
  const normalized = items.map((it) => ({
    id: col === "profile" && !isInternalProfileDocId(it.id) ? normalizeFirmId(it.id, it.data?.companyName) : it.id,
    data: normalizePayloadFirm(col, it.data)
  }));
  if (col === "employees") {
    const assignChanges = {};
    let hasSkillKeys = false;
    for (const it of normalized) {
      if (it.data.skillLevelId !== undefined || it.data.skillLevelName !== undefined) hasSkillKeys = true;
      if (it.data.skillLevelId !== undefined) assignChanges[it.id] = String(it.data.skillLevelId || "");
    }
    try {
      await batchUpsertDocs(user.uid, col, normalized, existingSet);
    } catch (err) {
      if (!hasSkillKeys || !isPermissionDenied(err)) throw err;
      const safeItems = normalized.map((it) => {
        const clean = { ...it.data };
        delete clean.skillLevelId;
        delete clean.skillLevelName;
        return { id: it.id, data: clean };
      }).filter((it) => Object.keys(it.data).length > 0);
      if (safeItems.length) await batchUpsertDocs(user.uid, col, safeItems, existingSet);
    }
    if (Object.keys(assignChanges).length) {
      await updateSkillAssignments(assignChanges).catch(() => {});
    }
    return;
  }
  return batchUpsertDocs(user.uid, col, normalized, existingSet);
});

// One-time-per-session automatic migration to merge legacy firm IDs & remove duplicate docs
let migrationRan = false;
const FIRM_SCOPED_COLS = [
  "employees", "attendance_entries", "salary_slips", "advances", "site_expenses",
  "ppe_issues", "job_requisitions", "candidates", "monthly_billing", "client_ra_bills",
  "compliance_records", "site_incidents", "exit_settlements"
];
async function cleanSiteTyposAndVerifyFirms(manual = false) {
  if (!user) return 0;
  let fixed = 0;
  try {
    // 1. Normalize sitesCsv on every real firm profile (never touch SKILL_REGISTRY_ID or legacy "business")
    const profExisting = new Set(state.profile.map((p) => p.id));
    for (const p of state.profile) {
      if (isInternalProfileDocId(p.id) || LEGACY_FIRM_MAP[p.id]) continue;
      const rawCsv = String(p.sitesCsv || "");
      const items = [...new Set(rawCsv.split(",").map(canonicalSiteName).filter(Boolean))].sort((a, b) => a.localeCompare(b));
      const cleanCsv = items.join(", ");
      if (cleanCsv && cleanCsv !== rawCsv.trim()) {
        await upsertDoc(user.uid, "profile", p.id, { sitesCsv: cleanCsv }, profExisting.has(p.id));
        fixed++;
      }
    }
    // 2. Normalize siteLocation across firm-scoped collections
    for (const col of FIRM_SCOPED_COLS) {
      const updates = [];
      for (const d of state[col] || []) {
        const patch = {};
        if (d.siteLocation) {
          const canon = canonicalSiteName(d.siteLocation);
          if (canon && canon !== d.siteLocation) patch.siteLocation = canon;
        }
        if (col === "candidates" && d.preferredSite) {
          const canon = canonicalSiteName(d.preferredSite);
          if (canon && canon !== d.preferredSite) patch.preferredSite = canon;
        }
        if (col === "employees" && d.firmId) {
          const normFirm = normalizeFirmId(d.firmId, d.firmName);
          if (normFirm && normFirm !== d.firmId) patch.firmId = normFirm;
        }
        if (Object.keys(patch).length) updates.push({ id: d.id, data: patch });
      }
      if (updates.length) {
        const existingSet = new Set((col === "employees" ? rawEmployeesCache : state[col]).map((x) => x.id));
        await batchUpsertDocs(user.uid, col, updates, existingSet);
        fixed += updates.length;
      }
    }
    // 3. Normalize worker_transfers fromSite / toSite
    const trUpdates = [];
    for (const t of state.worker_transfers || []) {
      const patch = {};
      if (t.fromSite) { const c = canonicalSiteName(t.fromSite); if (c && c !== t.fromSite) patch.fromSite = c; }
      if (t.toSite) { const c = canonicalSiteName(t.toSite); if (c && c !== t.toSite) patch.toSite = c; }
      if (Object.keys(patch).length) trUpdates.push({ id: t.id, data: patch });
    }
    if (trUpdates.length) {
      const existingSet = new Set(state.worker_transfers.map((x) => x.id));
      await batchUpsertDocs(user.uid, "worker_transfers", trUpdates, existingSet);
      fixed += trUpdates.length;
    }
    // 4. Normalize siteLocation inside cb_skill_registry
    let skillFixed = 0;
    const nextRegSkills = skillRegistryCache.skills.map((sk) => {
      if (!sk.siteLocation) return sk;
      const canon = canonicalSiteName(sk.siteLocation);
      if (canon && canon !== sk.siteLocation) {
        skillFixed++;
        return { ...sk, siteLocation: canon };
      }
      return sk;
    });
    if (skillFixed > 0) {
      await writeSkillRegistry({ skills: nextRegSkills, assignments: skillRegistryCache.assignments, empCompBreakups: skillRegistryCache.empCompBreakups });
      fixed += skillFixed;
    }
    if (manual || fixed > 0) {
      toast(fixed > 0 ? `Cleaned ${fixed} site typo(s) & verified firms!` : "All sites & firms are already clean & verified.", "ok");
    }
  } catch (err) {
    console.error("Site cleanup warning:", err);
    if (manual) toast(`Cleanup issue: ${err.message || err}`, "err");
  }
  return fixed;
}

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
    await cleanSiteTyposAndVerifyFirms(false);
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
  getFirms,
  getGstState: () => gstStateCache,
  getAiBriefing: () => aiBriefingCache,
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
  cleanSiteTypos: cleanSiteTyposAndVerifyFirms,
  resolveComplianceBreakup,
  getEmpCompBreakups: () => skillRegistryCache.empCompBreakups,
  saveEmployeeComplianceBreakup,
  saveBulkEmployeeComplianceBreakups,
  openInstallBookmark: () => openInstallBookmarkModal(),
  openModal,
  closeModal,
  confirm: showConfirmDialog,
  prompt: showPromptDialog,
  openAffectedWorkers,
  openHrLetterFlow: (emp, type = "OFFER", opts = {}) => openHrLetterFlow(ctx, emp, type, opts),
  openEmployeeModalWithPrefill: (prefill) => openEmployeeModal(ctx, null, prefill),
  toast,
  toastUndo: (msg, onUndo, opts = {}) => showToast(msg, opts.kind || "ok", { actionLabel: "Undo", onAction: onUndo, durationMs: opts.durationMs || 6000 }),
  copyText: async (text, okMsg = "Copied!") => {
    const ok = await copyText(text);
    toast(ok ? okMsg : "Could not copy automatically", ok ? "ok" : "err");
    return ok;
  },
  printHtml,
  openInvoiceDraft: (draft) => {
    pendingInvoiceDraft = draft;
    hubTabs.billing_hub = "documents";
    navigate("billing_hub");
  },
  consumePendingInvoiceDraft: () => {
    const d = pendingInvoiceDraft;
    pendingInvoiceDraft = null;
    return d;
  },
  signOut: () => signOutGoogle()
};

const activeFirmBadge = () => {
  if (firmId === ALL_FIRMS_ID) return { label: "ALL FIRMS", cls: "" };
  const f = getFirms().find((x) => x.id === firmId);
  const fs = gstStateCache?.settings?.byFirm?.[firmId] || {};
  const isTrader = String(fs.firmType || f?.firmType || "SERVICE_PROVIDER").toUpperCase() === "TRADER";
  return { label: isTrader ? "TRADER" : "SERVICE PROVIDER", cls: isTrader ? "trader" : "service" };
};

const renderBillingHubView = (el) => {
  const today = new Date().toISOString().slice(0, 10);
  const gk = computeGstKpis(gstStateCache);
  const docBadge = gk.overdueCount + gk.lowStockCount;
  const overdueRa = state.client_ra_bills.filter((b) => b.status !== "PAID" && b.dueDate && b.dueDate < today).length;
  const fb = activeFirmBadge();
  renderHubShell(el, {
    title: "Billing Hub",
    sub: "GST invoices, books, client RA bills, and site profitability — strictly scoped per firm",
    firmPill: fb.label,
    firmPillCls: fb.cls,
    tabs: [
      { id: "documents", label: "Invoices & Books", badge: docBadge ? String(docBadge) : "", badgeCls: docBadge ? "danger" : "" },
      { id: "ra_bills", label: "RA Bills", badge: overdueRa ? String(overdueRa) : "", badgeCls: overdueRa ? "danger" : "" },
      { id: "profit", label: "Site Profit" }
    ],
    activeTab: hubTabs.billing_hub,
    onSelectTab: (tab) => { hubTabs.billing_hub = tab; renderRoute(); },
    renderActive: (host, tab) => {
      if (tab === "ra_bills") renderRaBills(host, ctx);
      else if (tab === "profit") renderSiteProfit(host, ctx);
      else renderGstBilling(host, ctx);
    }
  });
};

const renderPayrollHubView = (el) => {
  const unpaidSlips = state.salary_slips.filter((s) => s.monthYear === month && s.paymentStatus === "PENDING").length;
  const fb = activeFirmBadge();
  renderHubShell(el, {
    title: "Payroll Hub",
    sub: "Monthly Actual & Compliance sheets, salary slips, advances, and bank NEFT payout",
    firmPill: fb.label,
    firmPillCls: fb.cls,
    tabs: [
      { id: "sheets", label: "Salary Sheets" },
      { id: "slips", label: "Salary Slips", badge: unpaidSlips ? String(unpaidSlips) : "", badgeCls: unpaidSlips ? "warn" : "" },
      { id: "advances", label: "Advances" },
      { id: "bank", label: "Bank Payout" }
    ],
    activeTab: hubTabs.payroll_hub,
    onSelectTab: (tab) => { hubTabs.payroll_hub = tab; renderRoute(); },
    quickLinks: [{ label: "PF / ESI Rules", onClick: () => navigate("rules") }],
    renderActive: (host, tab) => {
      if (tab === "slips") renderSlips(host, ctx);
      else if (tab === "advances") renderAdvances(host, ctx);
      else if (tab === "bank") renderBankPayout(host, ctx);
      else renderSalarySheets(host, ctx, "ACTUAL");
    }
  });
};

const renderComplianceHubView = (el) => {
  const limit30 = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const expDocs = state.compliance_records.filter((r) => r.status !== "FILED" && r.expiryDate && r.expiryDate <= limit30).length;
  const fb = activeFirmBadge();
  renderHubShell(el, {
    title: "Compliance Hub",
    sub: "EPFO/ESIC/PTRC/MLWF challans, CLRA registers, license vault, and bonus/gratuity",
    firmPill: fb.label,
    firmPillCls: fb.cls,
    tabs: [
      { id: "challan", label: "Challan" },
      { id: "clra", label: "CLRA Registers" },
      { id: "vault", label: "Vault & Calendar", badge: expDocs ? String(expDocs) : "", badgeCls: expDocs ? "warn" : "" },
      { id: "bonus", label: "Bonus & Gratuity" }
    ],
    activeTab: hubTabs.compliance_hub,
    onSelectTab: (tab) => { hubTabs.compliance_hub = tab; renderRoute(); },
    quickLinks: [
      { label: "PF / ESI Rules", onClick: () => navigate("rules") },
      { label: "Import ECR", onClick: () => navigate("importer") }
    ],
    renderActive: (host, tab) => {
      if (tab === "clra") renderClraRegisters(host, ctx);
      else if (tab === "vault") renderComplianceVault(host, ctx);
      else if (tab === "bonus") renderBonusGratuity(host, ctx);
      else renderChallan(host, ctx);
    }
  });
};

const renderSiteOpsHubView = (el) => {
  const unretPpe = state.ppe_issues.filter((p) => p.status === "ISSUED").length;
  const openInc = state.site_incidents.filter((i) => i.status !== "CLOSED").length;
  const showPpe = shouldShowOptionalModule(state.ppe_issues.length, siteOpsShowPpe);
  const showSafety = shouldShowOptionalModule(state.site_incidents.length, siteOpsShowSafety);
  const tabs = [{ id: "overview", label: "Command Overview" }];
  if (showPpe) tabs.push({ id: "ppe", label: "PPE & Uniform Log", badge: unretPpe ? String(unretPpe) : "" });
  if (showSafety) tabs.push({ id: "incidents", label: "HSE Safety", badge: openInc ? String(openInc) : "", badgeCls: openInc ? "danger" : "" });
  const quickLinks = [];
  if (!showPpe) quickLinks.push({ label: "+ PPE Log", onClick: () => { siteOpsShowPpe = true; hubTabs.site_ops = "ppe"; renderRoute(); } });
  if (!showSafety) quickLinks.push({ label: "+ HSE Safety", onClick: () => { siteOpsShowSafety = true; hubTabs.site_ops = "incidents"; renderRoute(); } });
  if (!tabs.some((t) => t.id === hubTabs.site_ops)) hubTabs.site_ops = "overview";
  renderHubShell(el, {
    title: "Site Ops Hub",
    sub: "Site command overview, PPE & uniform tracking, and HSE safety incidents",
    tabs,
    activeTab: hubTabs.site_ops,
    onSelectTab: (tab) => { hubTabs.site_ops = tab; renderRoute(); },
    quickLinks,
    renderActive: (host, tab) => {
      if (tab === "ppe") renderPpeLog(host, ctx);
      else if (tab === "incidents") renderIncidents(host, ctx);
      else renderSiteCommand(host, ctx);
    }
  });
};

const renderHrHubView = (el) => {
  const openFnf = state.exit_settlements.filter((f) => f.settlementStatus === "PENDING").length;
  const portalPend = state.employees.filter((e) => (e.employmentStatus === "INACTIVE" || e.dateOfExit) && ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked))).length;
  const openReqs = state.job_requisitions.filter((r) => r.status !== "FILLED" && r.status !== "CLOSED").length;
  renderHubShell(el, {
    title: "HR & Lifecycle Hub",
    sub: "Transfers, exits & F&F settlements, HR letters, gate passes, and client hiring",
    tabs: [
      { id: "lifecycle", label: "Lifecycle & F&F", badge: (openFnf + portalPend) ? String(openFnf + portalPend) : "", badgeCls: (openFnf + portalPend) ? "warn" : "" },
      { id: "hr_letters", label: "HR Letters & Gate Pass" },
      { id: "hiring", label: "Hiring Board", badge: openReqs ? String(openReqs) : "" }
    ],
    activeTab: hubTabs.hr_hub,
    onSelectTab: (tab) => { hubTabs.hr_hub = tab; renderRoute(); },
    renderActive: (host, tab) => {
      if (tab === "hr_letters") renderHrLetters(host, ctx);
      else if (tab === "hiring") renderHiringBoard(host, ctx);
      else renderLifecycle(host, ctx);
    }
  });
};

const ROUTE_META = {
  home: { title: "Executive Home", render: (el) => renderHome(el, ctx) },
  // Unified Hubs (v5.3)
  billing_hub: { title: "Billing Hub", render: renderBillingHubView },
  payroll_hub: { title: "Payroll Hub", render: renderPayrollHubView },
  compliance_hub: { title: "Compliance Hub", render: renderComplianceHubView },
  site_ops: { title: "Site Ops Hub", render: renderSiteOpsHubView },
  hr_hub: { title: "HR & Lifecycle Hub", render: renderHrHubView },
  // Core single-focus routes
  crew: { title: "Crew Directory", render: (el) => renderCrew(el, ctx) },
  skills: { title: "Skills & Rate Matrix", render: (el) => renderSkillLevels(el, ctx) },
  importer: { title: "Import Center", render: (el) => renderAllInOneImporter(el, ctx) },
  rules: { title: "Statutory PF / ESI Rules", render: (el) => renderDeductionRules(el, ctx) },
  settings: { title: "Firms & Settings", render: (el) => renderSettings(el, ctx) },
  // Legacy route aliases (transparently routed inside hubs so zero deep-links break)
  site_command: { title: "Site Ops Hub", render: renderSiteOpsHubView },
  sheets: { title: "Payroll Hub", render: renderPayrollHubView },
  sheets_actual: { title: "Payroll Hub", render: renderPayrollHubView },
  sheets_compliance: { title: "Payroll Hub", render: renderPayrollHubView },
  slips: { title: "Payroll Hub", render: renderPayrollHubView },
  lifecycle: { title: "HR & Lifecycle Hub", render: renderHrHubView },
  hr_letters: { title: "HR & Lifecycle Hub", render: renderHrHubView },
  hiring: { title: "HR & Lifecycle Hub", render: renderHrHubView },
  ppe: { title: "Site Ops Hub", render: renderSiteOpsHubView },
  advances: { title: "Payroll Hub", render: renderPayrollHubView },
  bank: { title: "Payroll Hub", render: renderPayrollHubView },
  rates: { title: "Import Center", render: (el) => renderAllInOneImporter(el, ctx, "ACTUAL_RATES") },
  rates_actual: { title: "Import Center", render: (el) => renderAllInOneImporter(el, ctx, "ACTUAL_RATES") },
  rates_compliance: { title: "Import Center", render: (el) => renderAllInOneImporter(el, ctx, "COMPLIANCE_RATES") },
  uploads: { title: "Import Center", render: (el) => renderAllInOneImporter(el, ctx, "MANDAYS") },
  gst_billing: { title: "Billing Hub", render: renderBillingHubView },
  ra_bills: { title: "Billing Hub", render: renderBillingHubView },
  profit: { title: "Billing Hub", render: renderBillingHubView },
  challan: { title: "Compliance Hub", render: renderComplianceHubView },
  clra: { title: "Compliance Hub", render: renderComplianceHubView },
  compliance: { title: "Compliance Hub", render: renderComplianceHubView },
  incidents: { title: "Site Ops Hub", render: renderSiteOpsHubView },
  bonus: { title: "Compliance Hub", render: renderComplianceHubView }
};

const NAV_ICONS = {
  home: `<path d="M3 10.5L12 3l9 7.5"/><path d="M5 9.5V20h14V9.5"/>`,
  site_ops: `<circle cx="12" cy="12" r="9"/><path d="M16.2 7.8l-2.1 6.3-6.3 2.1 2.1-6.3z"/>`,
  site_command: `<circle cx="12" cy="12" r="9"/><path d="M16.2 7.8l-2.1 6.3-6.3 2.1 2.1-6.3z"/>`,
  billing_hub: `<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8M8 17h5"/>`,
  payroll_hub: `<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20"/><path d="M6 15h4"/>`,
  compliance_hub: `<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M9 12l2 2 4-4"/>`,
  hr_hub: `<path d="M16 3h5v5"/><path d="M4 20L21 3"/><path d="M21 16v5h-5"/><path d="M15 15l6 6"/><path d="M4 4l5 5"/>`,
  crew: `<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>`,
  skills: `<path d="M12 2L2 7l10 5 10-5-10-5z"/><path d="M2 17l10 5 10-5"/><path d="M2 12l10 5 10-5"/>`,
  sheets: `<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18M9 21V9"/>`,
  sheets_actual: `<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18M9 21V9"/>`,
  sheets_compliance: `<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M9 12l2 2 4-4"/>`,
  slips: `<path d="M14 2H6a2 2 0 0 0-2 2v16l3-2 2 2 3-2 3 2 2-2 3 2V8z"/><path d="M8 10h8M8 14h5"/>`,
  lifecycle: `<path d="M16 3h5v5"/><path d="M4 20L21 3"/><path d="M21 16v5h-5"/><path d="M15 15l6 6"/><path d="M4 4l5 5"/>`,
  hr_letters: `<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 7l9 6 9-6"/>`,
  hiring: `<rect x="2" y="7" width="20" height="14" rx="2"/><path d="M16 7V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v2"/>`,
  ppe: `<path d="M12 3a7 7 0 0 0-7 7v4H3v3h18v-3h-2v-4a7 7 0 0 0-7-7z"/><path d="M12 3v7"/>`,
  advances: `<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20"/><path d="M6 15h4"/>`,
  bank: `<path d="M3 10h18M5 10v8M9 10v8M15 10v8M19 10v8M2 18h20M12 3l10 5H2z"/>`,
  importer: `<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="M17 8l-5-5-5 5"/><path d="M12 3v12"/>`,
  rates_actual: `<path d="M12 1v22"/><path d="M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6"/>`,
  rates_compliance: `<path d="M9 11l3 3L22 4"/><path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"/>`,
  uploads: `<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/><path d="M12 14v5M9.5 16.5L12 14l2.5 2.5"/>`,
  gst_billing: `<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8M8 17h5"/>`,
  ra_bills: `<path d="M4 2h16v20l-4-2-4 2-4-2-4 2z"/><path d="M8 8h8M8 12h8M8 16h5"/>`,
  profit: `<path d="M3 17l6-6 4 4 8-8"/><path d="M14 7h7v7"/>`,
  rules: `<path d="M12 3v18M4 7h16M6 7l-2 6h4zm12 0l-2 6h4z"/>`,
  challan: `<path d="M3 21h18M5 21V7l7-4 7 4v14"/><path d="M9 12h6M9 16h6"/>`,
  clra: `<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>`,
  compliance: `<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>`,
  incidents: `<path d="M10.3 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.7 3.86a2 2 0 0 0-3.4 0z"/><path d="M12 9v4M12 17h.01"/>`,
  bonus: `<path d="M20 12v10H4V12M2 7h20v5H2zM12 22V7"/><path d="M12 7H7.5a2.5 2.5 0 0 1 0-5C11 2 12 7 12 7zM12 7h4.5a2.5 2.5 0 0 0 0-5C13 2 12 7 12 7z"/>`,
  settings: `<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/>`
};
const navIconSvg = (id) =>
  `<svg class="nav-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${NAV_ICONS[id] || NAV_ICONS.home}</svg>`;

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

  const gk = computeGstKpis(gstStateCache);
  const billingAlerts = gk.overdueCount + gk.lowStockCount + overdueRa;
  const siteAlerts = openInc + unretPpe;
  const hrAlerts = openFnf + portalPend + openReqs;

  const groups = [
    {
      label: "Workspace",
      items: [
        ["home", "Home", critAlerts ? `${critAlerts}` : "", critAlerts ? "danger" : ""],
        ["site_ops", "Site Ops Hub", siteAlerts ? `${siteAlerts}` : "", openInc ? "danger" : ""]
      ]
    },
    {
      label: "Billing & Books",
      items: [
        ["billing_hub", "Billing Hub", billingAlerts ? `${billingAlerts}` : "", billingAlerts ? "danger" : ""]
      ]
    },
    {
      label: "Crew & Payroll",
      items: [
        ["crew", "Crew Directory", `${activeCrew}`, ""],
        ["payroll_hub", "Payroll Hub", unpaidSlips ? `${unpaidSlips}` : "", unpaidSlips ? "warn" : ""],
        ["skills", "Skills & Rates", `${(state.skill_levels || []).length || ""}`, ""]
      ]
    },
    {
      label: "Compliance & Admin",
      items: [
        ["compliance_hub", "Compliance Hub", expDocs ? `${expDocs}` : "", expDocs ? "warn" : ""],
        ["hr_hub", "HR & Lifecycle", hrAlerts ? `${hrAlerts}` : "", (openFnf + portalPend) ? "warn" : ""],
        ["importer", "Import Center", "", ""],
        ["settings", "Firms & Settings", "", ""]
      ]
    }
  ];

  const activeHub = resolveHubRoute(route).hub;
  const nav = document.querySelector("#sidebar-nav");
  nav.innerHTML = groups.map((g) => `
    <div class="nav-group-label">${esc(g.label)}</div>
    ${g.items.map(([id, label, badge, bcls]) => `
      <button class="nav-item ${activeHub === id || route === id ? "active" : ""}" data-nav="${id}" title="${esc(label)}">
        <span class="nav-item-main">${navIconSvg(id)}<span class="nav-label">${esc(label)}</span></span>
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
  const resolved = resolveHubRoute(next);
  if (resolved.tab && Object.prototype.hasOwnProperty.call(hubTabs, resolved.hub)) {
    hubTabs[resolved.hub] = resolved.tab;
    route = resolved.hub;
  } else {
    route = ROUTE_META[next] ? next : "home";
  }
  window.location.hash = route;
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

function animateCounters(root) {
  if (!root) return;
  const duration = 560;
  const start = performance.now();
  const inrEls = [...root.querySelectorAll("[data-count-inr]")];
  const intEls = [...root.querySelectorAll("[data-count-int]")];
  if (!inrEls.length && !intEls.length) return;
  const step = (now) => {
    const t = Math.min(1, (now - start) / duration);
    const eased = 1 - Math.pow(1 - t, 3);
    for (const el of inrEls) {
      const target = Number(el.dataset.countInr) || 0;
      el.textContent = formatInr(target * eased);
    }
    for (const el of intEls) {
      const target = Number(el.dataset.countInt) || 0;
      el.textContent = String(Math.round(target * eased));
    }
    if (t < 1) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

function renderRoute() {
  const meta = ROUTE_META[route] || ROUTE_META.home;
  document.querySelector("#page-title").textContent = meta.title;
  const content = document.querySelector("#page-content");
  content.classList.remove("view-enter");
  try {
    meta.render(content);
  } catch (err) {
    console.error(`Render error on route "${route}":`, err);
    renderErrorCard(content, `Could not load ${meta.title}`, err, {
      onRetry: () => renderRoute(),
      onHome: () => navigate("home")
    });
  }
  updateSyncPill();
  void content.offsetWidth;
  content.classList.add("view-enter");
  animateCounters(content);
}

// Boot
applyTheme(theme);
const sidebarEl = document.querySelector("#sidebar");
const collapseBtn = document.querySelector("#btn-sidebar-collapse");
const setSidebarCollapsed = (collapsed) => {
  if (!sidebarEl) return;
  sidebarEl.classList.toggle("collapsed", collapsed);
  if (collapseBtn) collapseBtn.title = collapsed ? "Expand sidebar" : "Collapse sidebar";
  localStorage.setItem("crewbook_sidebar_collapsed", collapsed ? "1" : "0");
};
if (localStorage.getItem("crewbook_sidebar_collapsed") === "1") setSidebarCollapsed(true);
collapseBtn?.addEventListener("click", () => {
  setSidebarCollapsed(!sidebarEl.classList.contains("collapsed"));
});

// Quick Jump Command Palette (Ctrl+K / Cmd+K) — Actions, Modules, Workers, Sites & GST
const qjRoot = document.querySelector("#quick-jump-root");
const qjInput = document.querySelector("#qj-input");
const qjList = document.querySelector("#qj-list");
let qjItems = [];
let qjActiveIdx = 0;

const renderQuickJumpList = (query = "") => {
  if (!qjList) return;
  const q = String(query || "").trim().toLowerCase();

  const quickActions = [
    { kind: "action", id: "new_worker", icon: "crew", tone: "tone-indigo", title: "Add New Worker", sub: "Open onboarding form immediately", badge: "Action" },
    { kind: "action", id: "new_gst_doc", icon: "gst_billing", tone: "tone-amber", title: "New Invoice / Quotation", sub: "Jump to Invoices, Books & Stock", badge: "Action" },
    { kind: "action", id: "run_actual", icon: "sheets", tone: "tone-emerald", title: "Run Salary Sheet", sub: "Open monthly Actual / Compliance payroll sheet", badge: "Action" },
    { kind: "action", id: "record_adv", icon: "advances", tone: "tone-sky", title: "Record Advance / Payout", sub: "Jump to Advances & Bulk Payout", badge: "Action" },
    { kind: "action", id: "clean_sites", icon: "site_command", tone: "tone-emerald", title: "Clean Site Typos & Verify Firms", sub: "Audit and normalize all site names", badge: "Tool" }
  ].filter((a) => !q || `${a.title} ${a.sub}`.toLowerCase().includes(q));

  const LEGACY_ALIASES = new Set(["rates", "rates_actual", "rates_compliance", "uploads", "sheets_actual", "sheets_compliance"]);
  const routeHits = Object.entries(ROUTE_META)
    .filter(([id, meta]) => !LEGACY_ALIASES.has(id) && (!q || meta.title.toLowerCase().includes(q) || id.toLowerCase().includes(q)))
    .slice(0, q ? 10 : 8)
    .map(([id, meta]) => ({ kind: "route", id, title: meta.title, sub: `#${id}`, badge: "Open" }));

  const workerHits = q
    ? (state.employees || [])
      .filter((e) => `${e.fullName || ""} ${e.empCode || ""} ${e.siteLocation || ""} ${e.mobile || ""} ${e.designation || ""}`.toLowerCase().includes(q))
      .slice(0, 8)
      .map((e) => ({
        kind: "worker", id: e.id, title: e.fullName || "Worker",
        sub: [e.empCode, e.siteLocation, e.designation].filter(Boolean).join(" • ") || "Profile",
        badge: "Worker"
      }))
    : [];

  const siteHits = q
    ? allSitesList(getFirms(), state.employees)
      .filter((s) => s.toLowerCase().includes(q))
      .slice(0, 6)
      .map((s) => ({ kind: "site", id: s, title: s, sub: "Filter workspace & open Site Command", badge: "Site" }))
    : [];

  const gstDocHits = q
    ? (gstStateCache.documents || [])
      .filter((d) => `${d.docNumber || ""} ${d.partyName || ""} ${d.docType || ""}`.toLowerCase().includes(q))
      .slice(0, 6)
      .map((d) => ({
        kind: "gst_route", id: d.id, title: d.docNumber || d.docType || "GST Document",
        sub: `${d.partyName || "Party"} • ${formatInr(d.grandTotal || 0)}`,
        badge: d.docType || "GST"
      }))
    : [];

  const gstPartyHits = q
    ? (gstStateCache.parties || [])
      .filter((p) => `${p.name || ""} ${p.gstin || ""} ${p.phone || ""}`.toLowerCase().includes(q))
      .slice(0, 5)
      .map((p) => ({
        kind: "gst_route", id: p.id, title: p.name || "Party",
        sub: [p.type, p.gstin || p.phone].filter(Boolean).join(" • "),
        badge: "Party"
      }))
    : [];

  const gstItemHits = q
    ? (gstStateCache.items || [])
      .filter((it) => `${it.name || ""} ${it.hsnSac || ""} ${it.sku || ""}`.toLowerCase().includes(q))
      .slice(0, 5)
      .map((it) => ({
        kind: "gst_route", id: it.id, title: it.name || "Item",
        sub: [it.hsnSac ? `HSN ${it.hsnSac}` : "", formatInr(it.salePrice || 0)].filter(Boolean).join(" • "),
        badge: "Item"
      }))
    : [];

  const groups = [
    { label: "Quick Actions", items: quickActions, pillCls: "ok", tone: "tone-emerald", icon: "home" },
    { label: "Modules", items: routeHits, pillCls: "", tone: null, icon: null },
    { label: "Crew Directory", items: workerHits, pillCls: "ok", tone: "tone-indigo", icon: "crew" },
    { label: "Sites", items: siteHits, pillCls: "", tone: "tone-sky", icon: "site_command" },
    { label: "Invoices & Bills", items: gstDocHits, pillCls: "warn", tone: "tone-amber", icon: "gst_billing" },
    { label: "Parties & Ledgers", items: gstPartyHits, pillCls: "", tone: "tone-amber", icon: "crew" },
    { label: "Items & Stock", items: gstItemHits, pillCls: "", tone: "tone-amber", icon: "skills" }
  ].filter((g) => g.items.length > 0);

  qjItems = groups.flatMap((g) => g.items);
  qjActiveIdx = 0;

  if (!qjItems.length) {
    qjList.innerHTML = `<div class="small muted" style="padding:20px;text-align:center">No matching actions, modules, workers, sites, or GST records for "${esc(query)}"</div>`;
    return;
  }

  const qjTone = (id) => {
    if (["crew", "lifecycle", "hr_letters", "hiring", "ppe"].includes(id)) return "tone-indigo";
    if (["gst_billing", "ra_bills", "rules", "challan", "clra", "compliance"].includes(id)) return "tone-amber";
    if (["incidents"].includes(id)) return "tone-rose";
    if (["importer", "rates_actual", "rates_compliance", "uploads"].includes(id)) return "tone-sky";
    if (["settings"].includes(id)) return "tone-slate";
    return "tone-emerald";
  };

  let cursor = 0;
  let html = "";
  for (const g of groups) {
    html += `<div class="qj-group">${esc(g.label)}</div>`;
    for (const it of g.items) {
      const idx = cursor++;
      const toneCls = it.tone || g.tone || qjTone(it.id);
      const ico = NAV_ICONS[it.icon || g.icon || it.id] || NAV_ICONS.home;
      html += `
        <button type="button" class="qj-item ${idx === qjActiveIdx ? "active" : ""}" data-qj-idx="${idx}">
          <span class="row" style="gap:10px;min-width:0;flex-wrap:nowrap">
            <span class="ico-tile sm ${toneCls}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ico}</svg></span>
            <span style="min-width:0"><div class="qj-item-title">${esc(it.title)}</div><div class="qj-item-sub">${esc(it.sub || "")}</div></span>
          </span>
          <span class="pill ${g.pillCls}">${esc(it.badge || "Open")}</span>
        </button>
      `;
    }
  }
  qjList.innerHTML = html;
  qjList.querySelectorAll("[data-qj-idx]").forEach((btn) => {
    btn.onclick = () => executeQuickJump(Number(btn.dataset.qjIdx));
  });
};

let qjReturnFocusEl = null;
const closeQuickJump = () => {
  if (!qjRoot) return;
  qjRoot.classList.add("hidden");
  if (qjInput) qjInput.value = "";
  if (qjReturnFocusEl && typeof qjReturnFocusEl.focus === "function") {
    try { qjReturnFocusEl.focus(); } catch {}
    qjReturnFocusEl = null;
  }
};

const executeQuickJump = (idx) => {
  const item = qjItems[idx];
  if (!item) return;
  qjReturnFocusEl = null;
  closeQuickJump();
  if (item.kind === "route") navigate(item.id);
  else if (item.kind === "worker") openEmployeeDetail(ctx, item.id);
  else if (item.kind === "site") {
    site = item.id;
    populateTopbar();
    navigate("site_command");
  } else if (item.kind === "gst_route") navigate("gst_billing");
  else if (item.kind === "action") {
    if (item.id === "new_worker") openEmployeeModal(ctx, null, {});
    else if (item.id === "new_gst_doc") navigate("gst_billing");
    else if (item.id === "run_actual") navigate("sheets");
    else if (item.id === "record_adv") navigate("advances");
    else if (item.id === "clean_sites") cleanSiteTyposAndVerifyFirms(true);
  }
};

const openQuickJump = () => {
  if (!qjRoot || !dataSyncActive) return;
  qjReturnFocusEl = document.activeElement;
  qjRoot.classList.remove("hidden");
  renderQuickJumpList("");
  requestAnimationFrame(() => qjInput?.focus());
};

document.querySelector("#btn-quick-jump")?.addEventListener("click", openQuickJump);
qjRoot?.addEventListener("click", (e) => { if (e.target === qjRoot) closeQuickJump(); });
qjInput?.addEventListener("input", (e) => renderQuickJumpList(e.target.value));
qjInput?.addEventListener("keydown", (e) => {
  if (e.key === "ArrowDown" && qjItems.length) {
    e.preventDefault();
    qjActiveIdx = (qjActiveIdx + 1) % qjItems.length;
    qjList.querySelectorAll(".qj-item").forEach((el, i) => el.classList.toggle("active", i === qjActiveIdx));
    qjList.querySelectorAll(".qj-item")[qjActiveIdx]?.scrollIntoView({ block: "nearest" });
  } else if (e.key === "ArrowUp" && qjItems.length) {
    e.preventDefault();
    qjActiveIdx = (qjActiveIdx - 1 + qjItems.length) % qjItems.length;
    qjList.querySelectorAll(".qj-item").forEach((el, i) => el.classList.toggle("active", i === qjActiveIdx));
    qjList.querySelectorAll(".qj-item")[qjActiveIdx]?.scrollIntoView({ block: "nearest" });
  } else if (e.key === "Enter" && qjItems.length) {
    e.preventDefault();
    executeQuickJump(qjActiveIdx);
  }
});

document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
    e.preventDefault();
    if (isDialogOpen()) return;
    if (qjRoot && !qjRoot.classList.contains("hidden")) closeQuickJump();
    else openQuickJump();
  } else if (e.key === "Escape" && qjRoot && !qjRoot.classList.contains("hidden") && !isDialogOpen()) {
    e.preventDefault();
    closeQuickJump();
  }
});

// Live Browser Online/Offline Events + Global Error Guard
window.addEventListener("online", () => {
  isBrowserOnline = true;
  lastWriteError = "";
  showRecoveredBanner = true;
  if (recoveredBannerTimer) clearTimeout(recoveredBannerTimer);
  recoveredBannerTimer = setTimeout(() => {
    showRecoveredBanner = false;
    updateSyncStatusBar();
  }, 2600);
  updateSyncPill();
});
window.addEventListener("offline", () => {
  isBrowserOnline = false;
  showRecoveredBanner = false;
  if (recoveredBannerTimer) clearTimeout(recoveredBannerTimer);
  updateSyncPill();
});
document.querySelector("#sync-status-retry")?.addEventListener("click", () => {
  lastWriteError = "";
  if (syncStatus === "error" && user) {
    stopDataSync();
    startDataSync();
  } else {
    updateSyncPill();
    renderRoute();
  }
});
installGlobalErrorBoundary({
  onError: (err) => {
    const msg = String(err?.message || "Unexpected error");
    if (!msg.toLowerCase().includes("firebase")) {
      showToast(`Recovered from issue: ${msg.slice(0, 90)}`, "err");
    }
  }
});

document.querySelector("#btn-theme-cycle").onclick = () => {
  const order = ["system", "light", "dark"];
  applyTheme(order[(order.indexOf(theme) + 1) % order.length]);
};
document.querySelector("#btn-version-badge").onclick = openChangelogModal;
document.querySelector("#btn-global-status")?.addEventListener("click", () => {
  navigate("home");
  setTimeout(() => document.querySelector("#home-action-inbox")?.scrollIntoView({ behavior: "smooth", block: "center" }), 120);
});
document.querySelector("#btn-mobile-menu").onclick = () => document.querySelector("#sidebar").classList.toggle("open");
document.querySelector("#global-firm").onchange = (e) => { firmId = e.target.value; site = ALL_SITES; populateTopbar(); renderSidebar(); updateSyncPill(); renderRoute(); };
document.querySelector("#global-site").onchange = (e) => { site = e.target.value; renderSidebar(); updateSyncPill(); renderRoute(); };
document.querySelector("#global-month").onchange = (e) => { if (e.target.value) { month = e.target.value; renderSidebar(); updateSyncPill(); renderRoute(); } };

// ---- Install / Bookmark / Desktop Shortcut Helpers ----
const LIVE_APP_URL = "https://sachinnwl.github.io/Crewbook/";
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
  aiBriefingCache = null;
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
      if (colName === "profile") {
        state.profile = docs;
        const regDoc = docs.find((d) => d.id === SKILL_REGISTRY_ID);
        skillRegistryCache = parseSkillRegistry(regDoc?.defaultSlipFooter || "");
        const aiDoc = docs.find((d) => d.id === AI_BRIEFING_DOC_ID);
        try {
          aiBriefingCache = aiDoc?.defaultSlipFooter ? JSON.parse(aiDoc.defaultSlipFooter) : null;
        } catch {
          aiBriefingCache = null;
        }
        gstStateCache = parseGstSnapshotFromProfileDocs(docs);
        rebuildMergedSkillViews();
      } else if (colName === "employees") {
        rawEmployeesCache = docs;
        rebuildMergedSkillViews();
      } else if (colName === "skill_levels") {
        rawSkillLevelsCache = docs;
        rebuildMergedSkillViews();
      } else {
        state[colName] = docs;
      }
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

// v4.4 Version Parity Guard — checks published version.json without blocking startup
(async function checkVersionParity() {
  try {
    const res = await fetch(`../version.json?t=${Date.now()}`, { cache: "no-store" });
    if (!res.ok) return;
    const remote = await res.json();
    const localCode = Number(CHANGELOG?.[0]?.versionCode || 0);
    const remoteCode = Number(remote?.versionCode || 0);
    if (remoteCode > localCode && !document.querySelector(".version-drift-banner")) {
      const bar = document.createElement("div");
      bar.className = "version-drift-banner";
      bar.innerHTML = `<span>Newer CrewBook release detected (v${esc(remote.versionName)} Build ${remoteCode} vs Desktop Build ${localCode}). Refresh to stay in sync.</span><button type="button" class="btn btn-sm btn-primary" id="btn-parity-refresh">Refresh Now</button>`;
      document.querySelector(".main-column")?.insertBefore(bar, document.querySelector("#page-content"));
      bar.querySelector("#btn-parity-refresh")?.addEventListener("click", () => window.location.reload());
    }
  } catch {}
})();
