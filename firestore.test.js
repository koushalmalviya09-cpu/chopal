const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_chopal_owner";
const BOB_UID = "bob_other_owner";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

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

function sampleConfig(userId) {
  const ts = nowPast(10000);
  return {
    userId,
    restaurantName: "Chopal",
    tagline: "Royal North Indian Kitchen & Tandoor",
    address: "14 Heritage Lane, Indore",
    phone: "+91 98765 43210",
    gstin: "23ABCDE1234F1Z5",
    fssai: "11424001000123",
    websiteUrl: "https://chopalrestaurant.com",
    invoiceFooter: "Thank you for dining at Chopal!",
    currencySymbol: "₹",
    gstRatePercent: 5.0,
    gstInclusive: false,
    serviceChargePercent: 0.0,
    packingCharge: 20.0,
    roundOffEnabled: true,
    discountPresets: [5, 10, 15, 20],
    acceptCash: true,
    acceptUpi: true,
    acceptCard: true,
    kotPrinterName: "",
    kotPrinterAddress: "",
    billPrinterName: "",
    billPrinterAddress: "",
    separatePrinters: false,
    paperWidthMm: 58,
    printCopies: 1,
    autoCut: true,
    openCashDrawer: false,
    showGstBreakdown: true,
    showFssai: true,
    showWebsiteUrl: true,
    showKotNotes: true,
    accentKey: "AMBER",
    gridDensity: "COMFORTABLE",
    hapticEnabled: true,
    soundEnabled: true,
    nextOrderSeq: 101,
    nextKotSeq: 1,
    nextBillSeq: 1001,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write Chopal restaurant data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("restaurants").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("restaurants").doc(ALICE_UID).set(sampleConfig(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("restaurants").doc(ALICE_UID).collection("menu_items").get()
  );
  await assertFails(
    unauthDb.collection("restaurants").doc(ALICE_UID).collection("orders").get()
  );
});

test("Restaurant config: owner create, partial update, immutable guards, cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).set(sampleConfig(ALICE_UID))
  );

  // List on root restaurants collection is forbidden
  await assertFails(aliceDb.collection("restaurants").get());

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("restaurants").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("restaurants").doc(ALICE_UID).update({
      restaurantName: "Hijacked",
      updatedAt: nowPast(1000),
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).update({
      websiteUrl: "https://order.chopal.in",
      gstRatePercent: 5.0,
      paperWidthMm: 80,
      updatedAt: nowPast(1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("restaurants").doc(ALICE_UID).update({
      restaurantName: "Chopal Prime",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid paperWidthMm
  await assertFails(
    aliceDb.collection("restaurants").doc(ALICE_UID).update({
      paperWidthMm: 72,
      updatedAt: nowPast(500),
    })
  );

  // Reject immutable userId / createdAt change
  await assertFails(
    aliceDb.collection("restaurants").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: nowPast(500),
    })
  );
});

test("Categories & Menu items: CRUD, empty list, veg flag, ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(10000);

  // Empty subcollection list succeeds for owner
  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    bobDb.collection("restaurants").doc(ALICE_UID).collection("categories").get()
  );

  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).collection("categories").doc("cat_starters").set({
      name: "Tandoor Starters",
      sortOrder: 0,
      prepStation: "TANDOOR",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create menu item (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).collection("menu_items").doc("item_paneer_tikka").set({
      name: "Paneer Tikka Angara",
      categoryId: "cat_starters",
      description: "Char-grilled cottage cheese in spiced yogurt",
      price: 320.0,
      halfPrice: 190.0,
      veg: true,
      available: true,
      prepStation: "TANDOOR",
      modifiers: ["Extra Mint Chutney", "Less Spicy", "Jain"],
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject extra `id` field
  await assertFails(
    aliceDb.collection("restaurants").doc(ALICE_UID).collection("menu_items").doc("item_bad").set({
      id: "item_bad",
      name: "Bad Dish",
      categoryId: "cat_starters",
      price: 100.0,
      veg: true,
      available: true,
      prepStation: "KITCHEN",
      sortOrder: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update on stock toggle
  await assertSucceeds(
    aliceDb.collection("restaurants").doc(ALICE_UID).collection("menu_items").doc("item_paneer_tikka").update({
      available: false,
      updatedAt: nowPast(1000),
    })
  );
});

test("Tables, Orders & Bills: lifecycle, delta KOT, terminal lock, void transition", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(10000);

  const tableRef = aliceDb.collection("restaurants").doc(ALICE_UID).collection("tables").doc("tbl_t1");
  await assertSucceeds(
    tableRef.set({
      code: "T1",
      name: "Table 1",
      zone: "Main Hall",
      capacity: 4,
      status: "AVAILABLE",
      guests: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const orderRef = aliceDb.collection("restaurants").doc(ALICE_UID).collection("orders").doc("ord_101");
  await assertSucceeds(
    orderRef.set({
      orderNumber: 101,
      orderType: "DINE_IN",
      status: "OPEN",
      tableId: "tbl_t1",
      tableCode: "T1",
      items: [
        {
          lineId: "l1",
          menuItemId: "item_dal",
          name: "Dal Makhani",
          unitPrice: 340,
          quantity: 1,
          sentToKitchenQty: 0,
          veg: true,
          prepStation: "KITCHEN",
          modifiers: [],
          note: "",
        },
      ],
      kotBatches: [],
      discountType: "NONE",
      discountValue: 0,
      gstRateApplied: 5.0,
      packingChargeApplied: 0,
      serviceChargeApplied: 0,
      subtotal: 340,
      discountAmount: 0,
      taxableAmount: 340,
      cgstAmount: 8.5,
      sgstAmount: 8.5,
      roundOffAmount: 0,
      grandTotal: 357,
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject percent discount above 100%
  await assertFails(
    orderRef.update({
      discountType: "PERCENT",
      discountValue: 150,
      updatedAt: nowPast(2500),
    })
  );

  // Send KOT & settle order
  await assertSucceeds(
    orderRef.update({
      status: "PREPARING",
      kotBatches: [{ kotNumber: 1, printedAtMillis: Date.now() - 1000, lines: ["1x Dal Makhani"] }],
      updatedAt: nowPast(2000),
    })
  );

  // Cannot delete order once KOT has been sent
  await assertFails(orderRef.delete());

  // Settle order
  await assertSucceeds(
    orderRef.update({
      status: "SETTLED",
      billNumber: "CH-1001",
      updatedAt: nowPast(1000),
    })
  );

  // Terminal state lock: settled order cannot be mutated
  await assertFails(
    orderRef.update({
      status: "OPEN",
      updatedAt: nowPast(500),
    })
  );

  // Create bill and void it
  const billRef = aliceDb.collection("restaurants").doc(ALICE_UID).collection("bills").doc("bill_1001");
  await assertSucceeds(
    billRef.set({
      billNumber: "CH-1001",
      orderId: "ord_101",
      orderNumber: 101,
      orderType: "DINE_IN",
      tableCode: "T1",
      itemCount: 1,
      itemsSummary: [{ name: "Dal Makhani", qty: 1, price: 340, amount: 340 }],
      subtotal: 340,
      discountAmount: 0,
      gstRateApplied: 5.0,
      packingCharge: 0,
      serviceCharge: 0,
      cgstAmount: 8.5,
      sgstAmount: 8.5,
      roundOffAmount: 0,
      grandTotal: 357,
      paymentMode: "UPI",
      cashPaid: 0,
      upiPaid: 357,
      cardPaid: 0,
      status: "PAID",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user cannot read bills
  await assertFails(bobDb.collection("restaurants").doc(ALICE_UID).collection("bills").get());

  // Cannot delete bills
  await assertFails(billRef.delete());

  // Valid void transition
  await assertSucceeds(
    billRef.update({
      status: "VOID",
      voidReason: "Customer billed under wrong table",
      updatedAt: nowPast(500),
    })
  );

  // Cannot un-void
  await assertFails(
    billRef.update({
      status: "PAID",
      updatedAt: nowPast(200),
    })
  );
});
