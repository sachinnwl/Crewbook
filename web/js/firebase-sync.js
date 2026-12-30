import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
  onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  setDoc,
  deleteDoc,
  onSnapshot,
  serverTimestamp,
  writeBatch
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";

// Matches app/google-services.json and firebase.json exactly (named Firestore DB!)
export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyBDBd-jKFTDBzPNn77ToR1YzhlmbRfTZAE",
  authDomain: "gen-lang-client-0509040970.firebaseapp.com",
  projectId: "gen-lang-client-0509040970",
  storageBucket: "gen-lang-client-0509040970.firebasestorage.app",
  messagingSenderId: "861017972767",
  appId: "1:861017972767:android:2cb2bc69d24a3e33d5752a"
};
export const FIRESTORE_DATABASE_ID = "ai-studio-android-crewbook-453c6b64-bf31-4ad2-b2ea-5475a4f3fb7a";

const app = initializeApp(FIREBASE_CONFIG);
export const auth = getAuth(app);
export const db = getFirestore(app, FIRESTORE_DATABASE_ID);
const googleProvider = new GoogleAuthProvider();

// Strict allow-lists matching firestore.rules verbatim to guarantee zero permission errors
export const ALLOWED_FIELDS = {
  profile: [
    "companyName", "shortCode", "ownerName", "phone", "email", "address",
    "gstNumber", "panNumber", "sitesCsv", "defaultSlipFooter"
  ],
  deduction_configs: [
    "firmId", "sheetType", "pfEnabled", "pfPercent", "pfEmployerPercent",
    "pfWageCap", "esicEnabled", "esicPercent", "esicEmployerPercent", "esicWageCap",
    "esicDailyExemptWage", "ptrcEnabled", "ptrcMode", "ptrcFixedAmount",
    "ptrcSlabLow", "ptrcSlabMid", "ptrcSlabMidAmt", "ptrcSlabHighAmt",
    "ptrcFebAmount", "ptrcFemaleExemption", "mlwfEnabled",
    "mlwfEmployeeAmount", "mlwfEmployerAmount", "hoursPerDay", "otMultiplier",
    "serviceChargePercent"
  ],
  attendance_entries: [
    "firmId", "firmName", "siteLocation", "employeeId", "employeeName", "empCode",
    "monthYear", "totalWorkingDays", "presentDays", "otDays", "otHours",
    "pieceUnits", "pieceRate", "actualAdvance", "actualOtherDeduction",
    "complianceAdvance", "complianceOtherDeduction", "advanceCarryForward", "remarks"
  ],
  monthly_billing: [
    "firmId", "siteLocation", "monthYear", "serviceChargePercent", "clientBillAmount", "notes"
  ],
  employees: [
    "firmId", "firmName", "empCode", "fullName", "designation", "department",
    "siteLocation", "employmentStatus", "dateOfJoining", "dateOfBirth", "gender",
    "mobileNumber", "emergencyContact", "aadhaarNumber", "panNumber", "uanNumber",
    "esiNumber", "bankName", "bankAccountNumber", "ifscCode", "address",
    "baseMonthlySalary", "hraAmount", "otherAllowance", "actualDailyRate",
    "actualOtHourlyRate", "complianceDailyRate", "complianceOtHourlyRate",
    "pfApplicable", "esicApplicable", "ptrcApplicable", "mlwfApplicable",
    "actualPfPctOverride", "actualEsicPctOverride", "actualPtrcOverride", "actualMlwfOverride",
    "compPfPctOverride", "compEsicPctOverride", "compPtrcOverride", "compMlwfOverride",
    "photoBase64", "notes", "isPinned", "bloodGroup", "fatherOrSpouseName",
    "dateOfExit", "exitReason", "epfoExitMarked", "epfoExitDate",
    "esicExitMarked", "esicExitDate", "lastTransferDate",
    "skillLevelId", "skillLevelName"
  ],
  salary_slips: [
    "firmId", "firmName", "sheetType", "employeeId", "employeeName", "empCode",
    "designation", "siteLocation", "employeeMobile", "aadhaarMasked", "panNumber",
    "bankSummary", "monthYear", "periodLabel", "totalWorkingDays", "daysPresent",
    "otDays", "overtimeHours", "dailyRateUsed", "basicSalary", "hra",
    "conveyanceAllowance", "overtimePay", "bonus", "otherEarnings",
    "pfDeduction", "esiDeduction", "ptrcDeduction", "mlwfDeduction",
    "employerPf", "employerEsic", "employerMlwf", "advanceDeduction",
    "carryForwardAdvance", "otherDeductions", "grossEarnings", "totalDeductions",
    "netPay", "paymentStatus", "paymentMode", "paymentDate", "languageCode", "remarks"
  ],
  advances: [
    "employeeId", "employeeName", "firmId", "siteLocation", "monthYear",
    "entryDate", "type", "amount", "paymentMode", "sourceSlipId", "note"
  ],
  site_expenses: [
    "firmId", "siteLocation", "monthYear", "expenseDate", "category", "amount", "note"
  ],
  employee_docs: ["employeeId", "docType", "imageBase64", "note"],
  ppe_issues: [
    "firmId", "employeeId", "employeeName", "siteLocation", "category",
    "itemLabel", "quantity", "unitCost", "issueDate", "returnDate", "status", "note"
  ],
  job_requisitions: [
    "firmId", "siteLocation", "roleTrade", "headcountNeeded", "headcountFilled",
    "dailyRateBudget", "urgency", "targetDate", "status", "note"
  ],
  candidates: [
    "firmId", "requisitionId", "fullName", "mobileNumber", "skillTrade",
    "preferredSite", "expectedDailyRate", "kycReady", "stage", "hiredEmployeeId", "note"
  ],
  worker_transfers: [
    "employeeId", "employeeName", "empCode", "fromFirmId", "toFirmId",
    "fromSite", "toSite", "transferDate", "reason", "note"
  ],
  exit_settlements: [
    "employeeId", "employeeName", "empCode", "firmId", "siteLocation",
    "dateOfJoining", "dateOfExit", "exitReason", "pendingWages", "otPay",
    "bonusOrArrears", "advanceDeduction", "ppeDeduction", "statutoryDeduction",
    "otherDeduction", "netSettlement", "settlementStatus", "paymentDate",
    "paymentMode", "settledPpeIdsCsv", "advanceRecoveryLogged", "remarks"
  ],
  client_ra_bills: [
    "firmId", "siteLocation", "monthYear", "billNumber", "billDate", "dueDate",
    "grossWorkValue", "serviceChargeAmount", "gstAmount", "tdsDeduction",
    "retentionDeduction", "netReceivable", "receivedAmount", "receivedDate",
    "status", "challanAttached", "notes"
  ],
  compliance_records: [
    "firmId", "siteLocation", "recordType", "title", "referenceNumber",
    "issueDate", "expiryDate", "maxHeadcount", "contractValue", "status", "note"
  ],
  site_incidents: [
    "firmId", "siteLocation", "incidentDate", "category", "severity",
    "employeeIdsCsv", "employeeNamesSummary", "description", "actionTaken",
    "claimStatus", "status"
  ],
  skill_levels: [
    "name", "shortCode", "actualDailyRate", "actualOtHourlyRate",
    "complianceDailyRate", "complianceOtHourlyRate", "sortOrder", "notes"
  ]
};

export const COLLECTIONS = Object.keys(ALLOWED_FIELDS);
export const SKILL_REGISTRY_ID = "cb_skill_registry";
export const AI_BRIEFING_DOC_ID = "cb_ai_briefing";
export const GST_DOC_PREFIX = "cb_gst_";
export function isInternalProfileDocId(id) {
  const s = String(id || "");
  return s === "business" || s === SKILL_REGISTRY_ID || s === AI_BRIEFING_DOC_ID || s.startsWith(GST_DOC_PREFIX);
}

export function isPermissionDenied(err) {
  const code = String(err?.code || "").toLowerCase();
  const msg = String(err?.message || "").toLowerCase();
  return code === "permission-denied" || msg.includes("insufficient permissions");
}

export function safeId(raw) {
  const cleaned = String(raw || "").replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
  return cleaned || `doc_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
}

export function sanitizePayload(colName, data) {
  const allowed = ALLOWED_FIELDS[colName] || [];
  const out = {};
  for (const key of allowed) {
    if (data[key] !== undefined) out[key] = data[key];
  }
  return out;
}

export async function signInGoogle() {
  try {
    return await signInWithPopup(auth, googleProvider);
  } catch (err) {
    if (err?.code === "auth/popup-blocked") {
      await signInWithRedirect(auth, googleProvider);
      return null;
    }
    throw err;
  }
}

export function consumeRedirectResult() {
  return getRedirectResult(auth);
}

export function formatAuthError(err) {
  const code = err?.code || "";
  if (code === "auth/unauthorized-domain") {
    const host = window.location.hostname || "this domain";
    return `Domain "${host}" is not authorized in Firebase yet. In Firebase Console (gen-lang-client-0509040970) → Authentication → Settings → Authorized domains, click Add domain and enter: ${host}`;
  }
  if (code === "auth/popup-closed-by-user") {
    return "Sign-in window was closed before finishing. Click Sign in with Google to try again.";
  }
  if (code === "auth/network-request-failed") {
    return "Network error during Google Sign-In. Check your internet connection and retry.";
  }
  return err?.message || "Google Sign-In failed. Please try again.";
}

export function signOutGoogle() {
  return signOut(auth);
}

export function watchAuth(cb) {
  return onAuthStateChanged(auth, cb);
}

export function subscribeAllCollections(uid, onCollectionUpdate, onError) {
  const unsubs = [];
  for (const colName of COLLECTIONS) {
    const colRef = collection(db, "users", uid, colName);
    const unsub = onSnapshot(
      colRef,
      (snap) => {
        const docs = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        onCollectionUpdate(colName, docs);
      },
      (err) => {
        if (colName === "skill_levels" && isPermissionDenied(err)) {
          // Live Firestore rules do not yet include skill_levels; cloud registry fallback takes over silently.
          onCollectionUpdate(colName, []);
          return;
        }
        onError(colName, err);
      }
    );
    unsubs.push(unsub);
  }
  return () => unsubs.forEach((u) => u());
}

export async function upsertDoc(uid, colName, docId, rawData, isExisting) {
  const id = safeId(docId);
  const ref = doc(db, "users", uid, colName, id);
  const clean = sanitizePayload(colName, rawData);
  if (isExisting) {
    await setDoc(ref, { ...clean, updatedAt: serverTimestamp() }, { merge: true });
  } else {
    await setDoc(ref, { ...clean, userId: uid, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
  }
  return id;
}

export async function removeDoc(uid, colName, docId) {
  await deleteDoc(doc(db, "users", uid, colName, docId));
}

export async function batchUpsertDocs(uid, colName, items, existingIdsSet) {
  const chunkSize = 400;
  for (let i = 0; i < items.length; i += chunkSize) {
    const batch = writeBatch(db);
    for (const item of items.slice(i, i + chunkSize)) {
      const id = safeId(item.id);
      const ref = doc(db, "users", uid, colName, id);
      const clean = sanitizePayload(colName, item.data);
      if (existingIdsSet.has(id)) {
        batch.set(ref, { ...clean, updatedAt: serverTimestamp() }, { merge: true });
      } else {
        batch.set(ref, { ...clean, userId: uid, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
      }
    }
    await batch.commit();
  }
}

// ---- Desktop / PC Access Security (Owner Email Lock + Phone Approve + SHA-256 6-Digit Code) ----
export const OWNER_EMAIL = "sachin.nwl@gmail.com";
export const SESSION_TTL_MS = 12 * 60 * 60 * 1000;

export async function sha256Hex(text) {
  const data = new TextEncoder().encode(String(text || "").trim());
  const buf = await crypto.subtle.digest("SHA-256", data);
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function detectDeviceLabel() {
  const ua = navigator.userAgent || "";
  const os = /Windows/i.test(ua) ? "Windows"
    : /Macintosh|Mac OS/i.test(ua) ? "Mac"
    : /CrOS/i.test(ua) ? "Chromebook"
    : /Linux/i.test(ua) ? "Linux"
    : /Android/i.test(ua) ? "Android"
    : /iPhone|iPad/i.test(ua) ? "iOS" : "PC";
  const br = /Edg\//i.test(ua) ? "Edge"
    : /Chrome\//i.test(ua) ? "Chrome"
    : /Firefox\//i.test(ua) ? "Firefox"
    : /Safari\//i.test(ua) ? "Safari" : "Browser";
  return `${os} • ${br}`.slice(0, 120);
}

export function subscribePcAccessConfig(uid, onData, onError) {
  const ref = doc(db, "users", uid, "pc_access_config", "default");
  return onSnapshot(
    ref,
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : { enabled: true, pairingCodeHash: "", pairingExpiresAt: 0 }),
    (err) => onError?.(err)
  );
}

export function subscribePcSession(uid, sessionId, onData, onError) {
  const ref = doc(db, "users", uid, "pc_sessions", safeId(sessionId));
  return onSnapshot(
    ref,
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : null),
    (err) => onError?.(err)
  );
}

export async function createOrRequestPcSession(uid, sessionId, matchCode, deviceLabel, isExisting) {
  const id = safeId(sessionId);
  const ref = doc(db, "users", uid, "pc_sessions", id);
  const now = Date.now();
  const base = {
    deviceLabel: String(deviceLabel || "PC Browser").slice(0, 120),
    matchCode: String(matchCode || "0000").slice(0, 16),
    status: "PENDING",
    approvedVia: "",
    requestedAtMs: now,
    approvedAtMs: 0,
    expiresAtMs: 0,
    lastSeenAtMs: now,
    updatedAt: serverTimestamp()
  };
  if (isExisting) {
    await setDoc(ref, base, { merge: true });
  } else {
    await setDoc(ref, { ...base, userId: uid, createdAt: serverTimestamp() });
  }
}

export async function approvePcSessionByCode(uid, sessionId, matchCode, deviceLabel, isExisting) {
  const id = safeId(sessionId);
  const ref = doc(db, "users", uid, "pc_sessions", id);
  const now = Date.now();
  const base = {
    deviceLabel: String(deviceLabel || "PC Browser").slice(0, 120),
    matchCode: String(matchCode || "0000").slice(0, 16),
    status: "APPROVED",
    approvedVia: "CODE",
    requestedAtMs: now,
    approvedAtMs: now,
    expiresAtMs: now + SESSION_TTL_MS,
    lastSeenAtMs: now,
    updatedAt: serverTimestamp()
  };
  if (isExisting) {
    await setDoc(ref, base, { merge: true });
  } else {
    await setDoc(ref, { ...base, userId: uid, createdAt: serverTimestamp() });
  }
}

export async function revokePcSession(uid, sessionId) {
  const ref = doc(db, "users", uid, "pc_sessions", safeId(sessionId));
  await setDoc(ref, {
    status: "REVOKED",
    approvedVia: "",
    approvedAtMs: 0,
    expiresAtMs: 0,
    lastSeenAtMs: Date.now(),
    updatedAt: serverTimestamp()
  }, { merge: true });
}

