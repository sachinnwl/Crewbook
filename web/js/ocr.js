// Private, browser-local Indian KYC OCR (Tesseract.js v5) — photos never leave the user's computer.
import { esc, normalizeIsoDate } from "./engines.js";

const FIELD_LABELS = {
  fullName: "Full Name",
  dateOfBirth: "Date of Birth",
  gender: "Gender",
  fatherOrSpouseName: "Father / Spouse Name",
  aadhaarNumber: "Aadhaar Number",
  panNumber: "PAN Number",
  address: "Address",
  bankName: "Bank Name",
  bankAccountNumber: "Bank Account No.",
  ifscCode: "IFSC Code"
};

const INDIAN_BANKS = [
  "STATE BANK OF INDIA", "SBI", "HDFC BANK", "ICICI BANK", "AXIS BANK",
  "KOTAK MAHINDRA BANK", "BANK OF BARODA", "PUNJAB NATIONAL BANK", "PNB",
  "CANARA BANK", "UNION BANK OF INDIA", "BANK OF INDIA", "INDUSIND BANK",
  "YES BANK", "IDFC FIRST BANK", "INDIAN BANK", "CENTRAL BANK OF INDIA",
  "UCO BANK", "BANK OF MAHARASHTRA", "FEDERAL BANK", "INDIAN OVERSEAS BANK",
  "SOUTH INDIAN BANK", "IDBI BANK", "RBL BANK", "BANDHAN BANK", "KARUR VYSYA BANK"
];

const toIsoDate = (d, m, y) => {
  const yyyy = String(y).length === 2 ? (Number(y) > 30 ? `19${y}` : `20${y}`) : String(y);
  const yi = Number(yyyy), mi = Number(m), di = Number(d);
  if (yi < 1930 || yi > 2026 || mi < 1 || mi > 12 || di < 1 || di > 31) return "";
  const dt = new Date(Date.UTC(yi, mi - 1, di));
  if (dt.getUTCFullYear() !== yi || dt.getUTCMonth() !== mi - 1 || dt.getUTCDate() !== di) return "";
  return `${yyyy}-${String(mi).padStart(2, "0")}-${String(di).padStart(2, "0")}`;
};

const cleanPersonName = (raw) => {
  const cleaned = String(raw || "")
    .replace(/[^A-Za-z.\s]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  if (cleaned.length < 3 || cleaned.length > 60) return "";
  const bad = /(GOVERNMENT|INDIA|AUTHORITY|UNIQUE|IDENTIFICATION|INCOME|DEPARTMENT|PERMANENT|ACCOUNT|NUMBER|AADHAAR|MERA|PEHCHAN|MALE|FEMALE|DOB|YEAR|BIRTH|SIGNATURE|FATHER|ADDRESS|VALID|CARD|DATE)/i;
  if (bad.test(cleaned)) return "";
  return cleaned
    .split(" ")
    .filter(Boolean)
    .map((w) => w.length <= 2 ? w.toUpperCase() : w[0].toUpperCase() + w.slice(1).toLowerCase())
    .join(" ");
};

const extractDobIso = (text) => {
  const full = text.match(/\b(\d{1,2})[\/.\-](\d{1,2})[\/.\-](19\d{2}|20\d{2})\b/);
  if (full) return toIsoDate(full[1], full[2], full[3]);
  const yob = text.match(/(?:YOB|Year\s*of\s*Birth)\s*[:\-]?\s*(19\d{2}|20\d{2})/i);
  if (yob) return `${yob[1]}-01-01`;
  return "";
};

export function parseAadhaarText(rawText) {
  const text = String(rawText || "");
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const out = {};

  // 12-digit Aadhaar (avoid matching 16-digit VID)
  const aadhaarMatches = text.match(/\b([2-9]\d{3}[\s\-]?\d{4}[\s\-]?\d{4})\b/g) || [];
  for (const m of aadhaarMatches) {
    const digits = m.replace(/\D/g, "");
    if (digits.length === 12) {
      out.aadhaarNumber = `${digits.slice(0, 4)} ${digits.slice(4, 8)} ${digits.slice(8, 12)}`;
      break;
    }
  }

  const dob = extractDobIso(text);
  if (dob) out.dateOfBirth = dob;

  if (/\bFEMALE\b|\bMAHILA\b/i.test(text)) out.gender = "Female";
  else if (/\bMALE\b|\bPURUSH\b/i.test(text)) out.gender = "Male";

  const relMatch = text.match(/(?:S\/O|D\/O|W\/O|C\/O|Son of|Wife of|Daughter of)\s*[:\-]?\s*([A-Za-z.\s]{3,45})/i);
  if (relMatch) {
    const rel = cleanPersonName(relMatch[1].split(/,|\n/)[0]);
    if (rel) out.fatherOrSpouseName = rel;
  }

  // Name usually sits 1–2 lines above DOB/Year of Birth
  const dobIdx = lines.findIndex((l) => /DOB|Date\s*of\s*Birth|Year\s*of\s*Birth|YOB|\d{2}\/\d{2}\/\d{4}/i.test(l));
  if (dobIdx > 0) {
    for (let i = dobIdx - 1; i >= Math.max(0, dobIdx - 3); i--) {
      const candidate = cleanPersonName(lines[i]);
      if (candidate) { out.fullName = candidate; break; }
    }
  }
  if (!out.fullName) {
    for (const l of lines.slice(0, 6)) {
      const candidate = cleanPersonName(l);
      if (candidate && candidate.includes(" ")) { out.fullName = candidate; break; }
    }
  }

  const addrIdx = lines.findIndex((l) => /\bAddress\b|\bAddr\b/i.test(l));
  if (addrIdx >= 0) {
    const parts = lines.slice(addrIdx, addrIdx + 4)
      .join(", ")
      .replace(/^.*?(?:Address|Addr)\s*[:\-]?\s*/i, "")
      .replace(/\s+/g, " ")
      .trim();
    if (parts.length >= 10) out.address = parts.slice(0, 220);
  }

  return out;
}

export function parsePanText(rawText) {
  const text = String(rawText || "");
  const upper = text.toUpperCase();
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const out = {};

  const panMatch = upper.match(/\b([A-Z]{5}\d{4}[A-Z])\b/);
  if (panMatch) out.panNumber = panMatch[1];

  const dob = extractDobIso(text);
  if (dob) out.dateOfBirth = dob;

  // Label-based extraction (new e-PAN / standard layout)
  const nameIdx = lines.findIndex((l) => /\/\s*Name\b|^Name$/i.test(l));
  if (nameIdx >= 0 && lines[nameIdx + 1]) {
    const nm = cleanPersonName(lines[nameIdx + 1]);
    if (nm) out.fullName = nm;
  }
  const fatherIdx = lines.findIndex((l) => /Father'?s?\s*Name/i.test(l));
  if (fatherIdx >= 0 && lines[fatherIdx + 1]) {
    const fn = cleanPersonName(lines[fatherIdx + 1]);
    if (fn) out.fatherOrSpouseName = fn;
  }

  // Fallback: clean uppercase lines before DOB
  if (!out.fullName) {
    const dobIdx = lines.findIndex((l) => /\d{2}\/\d{2}\/\d{4}/.test(l));
    const searchLines = dobIdx > 0 ? lines.slice(0, dobIdx) : lines;
    const clean = searchLines.map(cleanPersonName).filter((c) => c && c.includes(" "));
    if (clean.length >= 1) out.fullName = clean[0];
    if (!out.fatherOrSpouseName && clean.length >= 2) out.fatherOrSpouseName = clean[1];
  }

  return out;
}

export function parsePassbookText(rawText) {
  const text = String(rawText || "");
  const upper = text.toUpperCase();
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const out = {};

  // IFSC (handle common OCR mistake O vs 0 in 5th char)
  const ifscRaw = upper.match(/\b([A-Z]{4})([0O])([A-Z0-9]{6})\b/);
  if (ifscRaw) out.ifscCode = `${ifscRaw[1]}0${ifscRaw[3]}`;

  // Account number: prefer lines mentioning A/C or Account
  const acctLine = lines.find((l) => /(?:A\/C|ACC|ACCOUNT|NO\.?)\s*[:\-#]?\s*\d{9,18}/i.test(l));
  if (acctLine) {
    const m = acctLine.replace(/\s+/g, "").match(/(\d{9,18})/);
    if (m) out.bankAccountNumber = m[1];
  }
  if (!out.bankAccountNumber) {
    const fallback = text.match(/\b(\d{9,18})\b/);
    if (fallback) out.bankAccountNumber = fallback[1];
  }

  for (const bank of INDIAN_BANKS) {
    if (upper.includes(bank)) {
      out.bankName = bank === "SBI" ? "State Bank of India"
        : bank === "PNB" ? "Punjab National Bank"
          : bank.split(" ").map((w) => w[0] + w.slice(1).toLowerCase()).join(" ");
      break;
    }
  }
  if (!out.bankName) {
    const bankLine = lines.find((l) => /\bBANK\b/i.test(l) && l.length <= 45);
    if (bankLine) out.bankName = bankLine.replace(/[^A-Za-z\s&]/g, "").trim();
  }

  return out;
}

export function parseKycText(docType, rawText) {
  const t = String(docType || "").toUpperCase();
  if (t === "PAN") return parsePanText(rawText);
  if (t === "PASSBOOK") return parsePassbookText(rawText);
  return parseAadhaarText(rawText);
}

export async function runLocalOcrScan(imageSource, docType, onProgress) {
  if (!window.Tesseract?.recognize) {
    throw new Error("On-device OCR engine is still loading. Check your internet once to cache Tesseract.js and try again.");
  }
  const src = typeof imageSource === "string" && !imageSource.startsWith("data:")
    ? `data:image/jpeg;base64,${imageSource}`
    : imageSource;

  const result = await window.Tesseract.recognize(src, "eng", {
    logger: (m) => {
      if (m.status === "recognizing text" && typeof onProgress === "function") {
        onProgress(Math.round((m.progress || 0) * 100), "Reading text locally…");
      } else if (typeof onProgress === "function" && m.status) {
        onProgress(Math.round((m.progress || 0) * 100), m.status);
      }
    }
  });
  const rawText = result?.data?.text || "";
  const extracted = parseKycText(docType, rawText);
  return { rawText, extracted };
}

export function openOcrReviewModal(ctx, { docType, rawText, extracted, currentValues = {}, title = "", onApply }) {
  const keys = Object.keys(FIELD_LABELS).filter((k) => extracted[k] || k === "fullName" && docType !== "PASSBOOK");
  const detectedKeys = keys.filter((k) => Boolean(extracted[k]));

  const rowsHtml = detectedKeys.length ? detectedKeys.map((k) => {
    const newVal = String(extracted[k] || "").trim();
    const curVal = String(currentValues[k] || "").trim();
    const isSame = curVal && curVal.toLowerCase() === newVal.toLowerCase();
    const isChange = curVal && !isSame;
    const badge = isSame ? `<span class="pill">SAME</span>`
      : isChange ? `<span class="pill warn">UPDATE</span>`
        : `<span class="pill ok">NEW</span>`;
    const checked = !isSame ? "checked" : "";
    return `
      <div class="ocr-row">
        <label class="row" style="align-items:flex-start;gap:10px;flex:1;flex-wrap:nowrap">
          <input type="checkbox" data-ocr-chk="${k}" ${checked} style="margin-top:6px" />
          <div style="flex:1;min-width:0">
            <div class="row-between" style="margin-bottom:3px">
              <span class="small bold">${esc(FIELD_LABELS[k])}</span>
              ${badge}
            </div>
            <input class="input mono" data-ocr-val="${k}" value="${esc(newVal)}" style="width:100%" />
            ${isChange ? `<div class="small muted" style="margin-top:2px">Current: ${esc(curVal)}</div>` : ""}
          </div>
        </label>
      </div>`;
  }).join("") : `<div class="pill warn" style="padding:10px 12px;width:100%">Could not auto-detect clear fields from this photo. Check the raw text below or enter manually.</div>`;

  // Render an overlay modal stacked cleanly even if Edit Worker modal is already open!
  const existingOverlay = document.querySelector("#ocr-overlay");
  if (existingOverlay) existingOverlay.remove();

  const overlay = document.createElement("div");
  overlay.id = "ocr-overlay";
  overlay.className = "modal-backdrop";
  overlay.style.zIndex = "75";
  overlay.innerHTML = `
    <div class="modal-panel" style="width:min(560px,100%)">
      <div class="row-between" style="margin-bottom:8px">
        <div>
          <h3 style="margin:0">Review Scanned ${esc(docType)} Details</h3>
          <div class="small muted">${esc(title || "Verify every field before applying")}</div>
        </div>
        <button type="button" class="btn btn-sm" id="ocr-close">Close</button>
      </div>
      <div class="pill info" style="margin-bottom:10px;width:100%;justify-content:center">
        Scanned privately on your computer — photo never sent to any AI server
      </div>
      <div class="col" style="gap:8px;max-height:48vh;overflow-y:auto">${rowsHtml}</div>
      <details style="margin-top:10px">
        <summary class="small muted" style="cursor:pointer">View raw OCR text</summary>
        <pre class="changelog-box mono small" style="white-space:pre-wrap;margin-top:6px">${esc(rawText || "(empty)")}</pre>
      </details>
      <div class="row" style="justify-content:flex-end;margin-top:14px">
        <button type="button" class="btn" id="ocr-cancel">Cancel</button>
        <button type="button" class="btn btn-primary" id="ocr-apply" ${detectedKeys.length ? "" : "disabled"}>Apply Checked Fields</button>
      </div>
    </div>
  `;
  document.body.appendChild(overlay);

  const close = () => {
    document.removeEventListener("keydown", onEsc);
    overlay.remove();
  };
  const onEsc = (e) => { if (e.key === "Escape") { e.stopPropagation(); close(); } };
  document.addEventListener("keydown", onEsc);

  let downOnBackdrop = false;
  overlay.onmousedown = (e) => { downOnBackdrop = e.target === overlay; };
  overlay.onclick = (e) => { if (downOnBackdrop && e.target === overlay) close(); };
  overlay.querySelector("#ocr-close").onclick = close;
  overlay.querySelector("#ocr-cancel").onclick = close;

  overlay.querySelector("#ocr-apply").onclick = async () => {
    const selected = {};
    overlay.querySelectorAll("[data-ocr-chk]").forEach((chk) => {
      if (!chk.checked) return;
      const k = chk.dataset.ocrChk;
      let val = String(overlay.querySelector(`[data-ocr-val="${k}"]`)?.value || "").trim();
      if (k === "dateOfBirth" && val) val = normalizeIsoDate(val);
      if (val) selected[k] = val;
    });
    close();
    if (Object.keys(selected).length && typeof onApply === "function") {
      await onApply(selected);
    }
  };
}
