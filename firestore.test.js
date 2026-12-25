const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "contractor_alice";
const BOB_UID = "contractor_bob";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot access any CrewBook collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/employees`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/deduction_configs`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/attendance_entries`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/salary_slips`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/employees`).doc("emp_1").set({
      userId: ALICE_UID,
      fullName: "Ramesh Kumar",
      employmentStatus: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can manage firms with sitesCsv, Everest/Birlanu employees, dual rates, deduction configs, and attendance", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/profile`).doc("utility_eng").set({
      userId: ALICE_UID,
      companyName: "Utility Engineering Services",
      shortCode: "UES",
      sitesCsv: "Everest,Birlanu",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/deduction_configs`).doc("utility_eng_COMPLIANCE").set({
      userId: ALICE_UID,
      firmId: "utility_eng",
      sheetType: "COMPLIANCE",
      pfEnabled: true,
      pfPercent: 12,
      pfWageCap: 15000,
      esicEnabled: true,
      esicPercent: 0.75,
      esicWageCap: 21000,
      ptrcEnabled: true,
      ptrcMode: "SLAB",
      ptrcFixedAmount: 200,
      ptrcSlabLow: 7500,
      ptrcSlabMid: 10000,
      ptrcSlabMidAmt: 175,
      ptrcSlabHighAmt: 200,
      hoursPerDay: 8,
      otMultiplier: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/employees`).doc("emp_everest_1").set({
      userId: ALICE_UID,
      firmId: "utility_eng",
      firmName: "Utility Engineering Services",
      empCode: "UES-001",
      fullName: "Ramesh Kumar",
      siteLocation: "Everest",
      employmentStatus: "ACTIVE",
      uanNumber: "100123456789",
      actualDailyRate: 650,
      actualOtHourlyRate: 85,
      complianceDailyRate: 580,
      complianceOtHourlyRate: 145,
      pfApplicable: true,
      esicApplicable: true,
      ptrcApplicable: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/attendance_entries`).doc("2026-12_emp_everest_1").set({
      userId: ALICE_UID,
      firmId: "utility_eng",
      firmName: "Utility Engineering Services",
      siteLocation: "Everest",
      employeeId: "emp_everest_1",
      employeeName: "Ramesh Kumar",
      empCode: "UES-001",
      monthYear: "2026-12",
      totalWorkingDays: 26,
      presentDays: 25,
      otDays: 2,
      otHours: 12,
      actualAdvance: 1000,
      actualOtherDeduction: 0,
      complianceAdvance: 0,
      complianceOtherDeduction: 0,
      remarks: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user strictly denied
  await assertFails(bobDb.collection(`users/${ALICE_UID}/deduction_configs`).doc("utility_eng_COMPLIANCE").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/attendance_entries`).doc("2026-12_emp_everest_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/employees`).doc("emp_everest_1").get());

  // Invalid sheetType denied
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deduction_configs`).doc("bad_cfg").set({
      userId: ALICE_UID,
      firmId: "utility_eng",
      sheetType: "UNKNOWN",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Owner can store separate Actual and Compliance salary slips with PTRC deduction", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nowPast = new Date(Date.now() - 5000);

  for (const sheetType of ["ACTUAL", "COMPLIANCE"]) {
    await assertSucceeds(
      aliceDb.collection(`users/${ALICE_UID}/salary_slips`).doc(`slip_${sheetType}`).set({
        userId: ALICE_UID,
        firmId: "utility_eng",
        firmName: "Utility Engineering Services",
        sheetType,
        employeeId: "emp_everest_1",
        employeeName: "Ramesh Kumar",
        empCode: "UES-001",
        siteLocation: "Everest",
        monthYear: "2026-12",
        periodLabel: "December 2026",
        totalWorkingDays: 26,
        daysPresent: 25,
        otDays: 2,
        overtimeHours: 12,
        dailyRateUsed: sheetType === "ACTUAL" ? 650 : 580,
        basicSalary: sheetType === "ACTUAL" ? 16250 : 14500,
        overtimePay: 1020,
        pfDeduction: sheetType === "COMPLIANCE" ? 1740 : 0,
        esiDeduction: sheetType === "COMPLIANCE" ? 116 : 0,
        ptrcDeduction: sheetType === "COMPLIANCE" ? 200 : 0,
        advanceDeduction: sheetType === "ACTUAL" ? 1000 : 0,
        otherDeductions: 0,
        grossEarnings: sheetType === "ACTUAL" ? 17270 : 15520,
        totalDeductions: sheetType === "ACTUAL" ? 1000 : 2056,
        netPay: sheetType === "ACTUAL" ? 16270 : 13464,
        paymentStatus: "PENDING",
        createdAt: nowPast,
        updatedAt: nowPast,
      })
    );
  }
});

test("Owner can manage pc_access_config and pc_sessions; others and bad statuses are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 5000);
  const futureMs = Date.now() + 600000;

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/pc_access_config`).doc("default").set({
      userId: ALICE_UID,
      enabled: true,
      pairingCodeHash: "a".repeat(64),
      pairingExpiresAt: futureMs,
      ownerEmail: "sachin.nwl@gmail.com",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/pc_sessions`).doc("pc_win_1").set({
      userId: ALICE_UID,
      deviceLabel: "Windows • Chrome",
      matchCode: "4821",
      status: "PENDING",
      approvedVia: "",
      requestedAtMs: Date.now(),
      approvedAtMs: 0,
      expiresAtMs: 0,
      lastSeenAtMs: Date.now(),
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/pc_sessions`).doc("pc_win_1").set({
      userId: ALICE_UID,
      deviceLabel: "Windows • Chrome",
      matchCode: "4821",
      status: "APPROVED",
      approvedVia: "POPUP",
      requestedAtMs: Date.now(),
      approvedAtMs: Date.now(),
      expiresAtMs: futureMs,
      lastSeenAtMs: Date.now(),
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user and unauthenticated strictly denied
  await assertFails(bobDb.collection(`users/${ALICE_UID}/pc_access_config`).doc("default").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/pc_sessions`).doc("pc_win_1").get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/pc_sessions`).get());

  // Invalid status denied
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/pc_sessions`).doc("pc_bad").set({
      userId: ALICE_UID,
      deviceLabel: "Bad PC",
      matchCode: "0000",
      status: "HACKED",
      approvedVia: "",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Aligned RA Bill, Compliance Record, and Site Incident enums succeed on write", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/client_ra_bills`).doc("ra_1").set({
      userId: ALICE_UID,
      firmId: "utility_engineering",
      siteLocation: "Everest",
      monthYear: "2026-12",
      billNumber: "UES/RA/202612/01",
      grossWorkValue: 100000,
      receivedAmount: 0,
      status: "SUBMITTED",
      challanAttached: true,
      notes: "Test",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/compliance_records`).doc("comp_1").set({
      userId: ALICE_UID,
      firmId: "utility_engineering",
      siteLocation: "Everest",
      recordType: "LABOUR_LICENCE",
      title: "CLRA Licence 2026",
      status: "ACTIVE",
      maxHeadcount: 80,
      contractValue: 500000,
      note: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/site_incidents`).doc("inc_1").set({
      userId: ALICE_UID,
      firmId: "utility_engineering",
      siteLocation: "Everest",
      incidentDate: "2026-12-24",
      category: "NEAR_MISS",
      severity: "MODERATE",
      claimStatus: "NA",
      status: "OPEN",
      description: "Slippery walkway",
      actionTaken: "Cleaned immediately",
      createdAt: past,
      updatedAt: past,
    })
  );
});

