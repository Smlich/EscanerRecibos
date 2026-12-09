const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_collector_1";
const BOB_UID = "bob_collector_2";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write months, receipts, or clients", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("months").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("receipts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("clients").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("receipts")
      .doc("rec_1")
      .set({
        monthKey: "2026-12",
        clientName: "Juan Perez",
        amount: 15000,
        status: "COLLECTED",
        scannedByAi: true,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("MonthlyBatch: owner create, partial update, read, and negative checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const monthRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("months")
    .doc("2026-12");

  // Valid create matching Kotlin MonthlyBatch payload
  await assertSucceeds(
    monthRef.set({
      monthKey: "2026-12",
      receivedReceiptsCount: 45,
      commissionPercent: 18.0,
      notes: "Tanda de diciembre",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner get & list succeed
  await assertSucceeds(monthRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("months").get()
  );

  // Valid partial update of receivedReceiptsCount
  await assertSucceeds(
    monthRef.update({
      receivedReceiptsCount: 50,
      updatedAt: updated,
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    monthRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject negative count
  await assertFails(
    monthRef.update({
      receivedReceiptsCount: -5,
      updatedAt: updated,
    })
  );

  // Reject shadow field
  await assertFails(
    monthRef.update({
      receivedReceiptsCount: 50,
      ghostField: true,
      updatedAt: updated,
    })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("months")
      .doc("2026-12")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("months")
      .doc("2026-12")
      .update({ receivedReceiptsCount: 99, updatedAt: updated })
  );
});

test("Receipt: owner create, status toggle, edit, query by monthKey, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const receiptsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("receipts");
  const recRef = receiptsCol.doc("rec_001");

  // Valid create matching Kotlin ReceiptRepository payload (no 'id' key)
  await assertSucceeds(
    recRef.set({
      monthKey: "2026-12",
      receiptNumber: "001-0452",
      clientId: "cli_maria",
      clientName: "Maria Gonzalez",
      clientAddress: "Av. Rivadavia 1420",
      clientZone: "Centro",
      amount: 24500.5,
      status: "COLLECTED",
      dueDateText: "15/12/2026",
      notes: "Pago en efectivo",
      scannedByAi: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Matching Kotlin query by monthKey
  await assertSucceeds(receiptsCol.where("monthKey", "==", "2026-12").get());
  await assertSucceeds(receiptsCol.get());

  // Action 1: Toggle status only
  await assertSucceeds(
    recRef.update({
      status: "TO_RETURN",
      updatedAt: updated,
    })
  );

  // Action 2: Edit full details
  await assertSucceeds(
    recRef.update({
      clientName: "Maria E. Gonzalez",
      amount: 25000.0,
      status: "COLLECTED",
      updatedAt: updated,
    })
  );

  // Reject invalid status enum
  await assertFails(
    recRef.update({
      status: "PAID_PARTIAL",
      updatedAt: updated,
    })
  );

  // Reject negative amount
  await assertFails(
    recRef.update({
      amount: -100,
      updatedAt: updated,
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    receiptsCol.doc("rec_future").set({
      monthKey: "2026-12",
      clientName: "Futuro",
      amount: 1000,
      status: "COLLECTED",
      scannedByAi: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject '@DocumentId' 'id' key in body
  await assertFails(
    receiptsCol.doc("rec_bad_id").set({
      id: "rec_bad_id",
      monthKey: "2026-12",
      clientName: "Carlos Lopez",
      amount: 1000,
      status: "COLLECTED",
      scannedByAi: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("receipts")
      .doc("rec_001")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("receipts")
      .doc("rec_001")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(recRef.delete());
});

test("ClientRecord: owner create, stats sync, profile edit, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const clientsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("clients");
  const clientRef = clientsCol.doc("cli_maria");

  // Valid create matching Kotlin ClientRepository payload
  await assertSucceeds(
    clientRef.set({
      name: "Maria Gonzalez",
      normalizedName: "maria gonzalez",
      address: "Av. Rivadavia 1420",
      zone: "Centro",
      phone: "11-5555-1234",
      routeOrder: 1,
      preferredDay: "Mananas del 1 al 5",
      notes: "Timbre azul",
      lastMonthKey: "2026-12",
      lastAmount: 24500.5,
      totalReceiptsCount: 1,
      collectedCount: 1,
      returnedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List clients succeeds for owner
  await assertSucceeds(clientsCol.get());

  // Action 1: Stats update when another receipt is scanned
  await assertSucceeds(
    clientRef.update({
      address: "Av. Rivadavia 1420 Piso 2",
      zone: "Centro",
      lastMonthKey: "2027-01",
      lastAmount: 26000.0,
      totalReceiptsCount: 2,
      collectedCount: 2,
      returnedCount: 0,
      updatedAt: updated,
    })
  );

  // Action 2: Edit profile / route organization
  await assertSucceeds(
    clientRef.update({
      name: "Maria Elena Gonzalez",
      normalizedName: "maria elena gonzalez",
      routeOrder: 3,
      preferredDay: "Lunes por la manana",
      phone: "11-5555-9999",
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    clientRef.update({
      routeOrder: 2,
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("clients").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("clients")
      .doc("cli_maria")
      .delete()
  );

  await assertSucceeds(clientRef.delete());
});
