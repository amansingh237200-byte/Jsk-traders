const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CUSTOMER_ALICE = "alice_123";
const CUSTOMER_BOB = "bob_456";
const ADMIN_UID = "admin_aman";
const ADMIN_EMAIL = "amansingh237200@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProductPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    sku: "JSK-HW-101",
    name: "Industrial Steel Bolts M10",
    description: "Box of 100 stainless M10 hex bolts.",
    category: "Hardware",
    unitLabel: "Box of 100",
    price: 850,
    stockQty: 50,
    lowStockThreshold: 10,
    imageKey: "hardware",
    active: true,
    createdBy: uid,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    orderNumber: "JSK-2041",
    userId: uid,
    customerName: "Alice Stores",
    customerEmail: "alice@example.com",
    customerPhone: "+919876543210",
    deliveryAddress: "42 Industrial Estate, Sector 8",
    paymentMethod: "UPI",
    notes: "Call before unloading",
    status: "PENDING",
    items: [
      {
        productId: "prod_1",
        sku: "JSK-HW-101",
        name: "Industrial Steel Bolts M10",
        unitLabel: "Box of 100",
        unitPrice: 850,
        quantity: 2,
        lineTotal: 1700,
      },
    ],
    itemCount: 2,
    totalAmount: 1700,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated users cannot read or write users, products, or orders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("products").get());
  await assertFails(unauthDb.collection("orders").get());
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_ALICE).get());
  await assertFails(unauthDb.collection("orders").doc("ord_1").set(validOrderPayload(CUSTOMER_ALICE)));
});

test("Email spoofing test: unverified admin email is rejected for admin writes", async () => {
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  await assertFails(
    spoofedDb.collection("products").doc("prod_1").set(validProductPayload("spoof_uid"))
  );
});

test("Product catalog: admin creates/updates products; customer can browse and only decrement stock", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(CUSTOMER_ALICE, { email: "alice@example.com", email_verified: true })
    .firestore();

  // Admin creates product
  await assertSucceeds(
    adminDb.collection("products").doc("prod_1").set(validProductPayload(ADMIN_UID))
  );

  // Customer cannot create product or inject ghost field
  await assertFails(
    aliceDb.collection("products").doc("prod_2").set(validProductPayload(CUSTOMER_ALICE))
  );

  // Customer can list/read products
  await assertSucceeds(aliceDb.collection("products").get());
  await assertSucceeds(aliceDb.collection("products").doc("prod_1").get());

  // Customer can decrement stock during checkout
  await assertSucceeds(
    aliceDb.collection("products").doc("prod_1").update({
      stockQty: 48,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer cannot increase stock or alter price
  await assertFails(
    aliceDb.collection("products").doc("prod_1").update({
      stockQty: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("products").doc("prod_1").update({
      price: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Orders: customer places PENDING order, queries own history, cannot tamper status or view Bob's order", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(CUSTOMER_ALICE, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(CUSTOMER_BOB, { email: "bob@example.com", email_verified: true })
    .firestore();

  // Alice creates valid PENDING order (without @DocumentId 'id')
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_alice_1").set(validOrderPayload(CUSTOMER_ALICE))
  );

  // Reject order created directly as DELIVERED or with id/adminNote ghost fields
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_status").set(
      validOrderPayload(CUSTOMER_ALICE, { status: "DELIVERED" })
    )
  );
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_id").set(
      validOrderPayload(CUSTOMER_ALICE, { id: "ord_bad_id" })
    )
  );
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_note").set(
      validOrderPayload(CUSTOMER_ALICE, { adminNote: "Free shipping" })
    )
  );

  // Filtered query by userId succeeds; unfiltered list fails for customer
  await assertSucceeds(
    aliceDb.collection("orders").where("userId", "==", CUSTOMER_ALICE).get()
  );
  await assertFails(aliceDb.collection("orders").get());

  // Bob cannot read or cancel Alice's order
  await assertFails(bobDb.collection("orders").doc("ord_alice_1").get());
  await assertFails(
    bobDb.collection("orders").doc("ord_alice_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot confirm her own order
  await assertFails(
    aliceDb.collection("orders").doc("ord_alice_1").update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list all orders and update order status + adminNote
  await assertSucceeds(adminDb.collection("orders").get());
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_alice_1").update({
      status: "CONFIRMED",
      adminNote: "Dispatched from Warehouse B",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Once CONFIRMED, Alice can no longer cancel
  await assertFails(
    aliceDb.collection("orders").doc("ord_alice_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Customer can cancel own PENDING order; future timestamps are rejected", async () => {
  const aliceDb = testEnv
    .authenticatedContext(CUSTOMER_ALICE, { email: "alice@example.com", email_verified: true })
    .firestore();

  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_pending").set(validOrderPayload(CUSTOMER_ALICE))
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("orders").doc("ord_pending").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid cancel succeeds
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_pending").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User profiles: owner reads/updates own profile without PII leakage across users", async () => {
  const aliceDb = testEnv
    .authenticatedContext(CUSTOMER_ALICE, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(CUSTOMER_BOB, { email: "bob@example.com", email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(CUSTOMER_ALICE).set({
      userId: CUSTOMER_ALICE,
      displayName: "Alice Verma",
      email: "alice@example.com",
      phone: "+919876543210",
      businessName: "Verma Hardware",
      deliveryAddress: "14 Market Road",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(CUSTOMER_ALICE).get());
  await assertFails(bobDb.collection("users").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(CUSTOMER_ALICE).update({
      deliveryAddress: "22 Industrial Area",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
