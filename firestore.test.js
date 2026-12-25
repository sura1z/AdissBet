const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_landlord_1";
const BOB_UID = "bob_tenant_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPropertyPayload(ownerId, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    ownerId,
    ownerName: "Dawit Bekele",
    ownerPhone: "+251911223344",
    title: "Modern 2BR Apartment in Bole",
    description: "Bright corner unit with elevator, backup generator, and balcony view near Bole Atlas.",
    purpose: "RENT",
    propertyType: "APARTMENT",
    subCity: "Bole",
    neighborhood: "Bole Atlas",
    address: "Cameroon Street, Floor 4",
    priceEtb: 45000,
    bedrooms: 2,
    bathrooms: 2,
    areaSqm: 115,
    furnished: true,
    parkingAvailable: true,
    listingStatus: "active",
    photos: [],
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write profiles, saved items, or properties", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("properties").where("listingStatus", "==", "active").get());
  await assertFails(unauthDb.collection("properties").doc("prop_1").set(validPropertyPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("saved").get());
});

test("Private user profiles are strictly isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Tadesse",
      phoneNumber: "+251911001122",
      preferredRole: "BOTH",
      defaultSubCity: "Bole",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "+251922334455",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read or mutate Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ fullName: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Future Test",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner creates valid property; seekers can browse active only; non-owners cannot edit or delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("properties").doc("prop_active").set(validPropertyPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("properties").doc("prop_rented").set(
      validPropertyPayload(ALICE_UID, { listingStatus: "rented", title: "Already Rented Flat" })
    )
  );

  // Reject ghost field / @DocumentId id field
  await assertFails(
    aliceDb.collection("properties").doc("prop_bad_id").set(
      validPropertyPayload(ALICE_UID, { id: "prop_bad_id" })
    )
  );

  // Reject spoofed ownerId
  await assertFails(
    bobDb.collection("properties").doc("prop_spoof").set(validPropertyPayload(ALICE_UID))
  );

  // Bob's Kotlin query aligned with allow list (listingStatus == 'active') succeeds
  await assertSucceeds(
    bobDb.collection("properties").where("listingStatus", "==", "active").get()
  );

  // Unfiltered list fails
  await assertFails(bobDb.collection("properties").get());

  // Bob cannot read rented listing owned by Alice
  await assertFails(bobDb.collection("properties").doc("prop_rented").get());

  // Alice can query her own listings regardless of status
  await assertSucceeds(
    aliceDb.collection("properties").where("ownerId", "==", ALICE_UID).get()
  );

  // Bob cannot update or delete Alice's property
  await assertFails(
    bobDb.collection("properties").doc("prop_active").update({
      priceEtb: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("properties").doc("prop_active").delete());

  // Owner status update succeeds; immutable field update fails
  await assertSucceeds(
    aliceDb.collection("properties").doc("prop_active").update({
      listingStatus: "sold",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("properties").doc("prop_active").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Saved properties subcollection is isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("saved").doc("prop_1").set({
      propertyId: "prop_1",
      titleSnapshot: "Modern 2BR Apartment in Bole",
      priceEtbSnapshot: 45000,
      subCitySnapshot: "Bole",
      purposeSnapshot: "RENT",
      createdAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("saved").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("saved").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("saved").doc("prop_1").delete());

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("saved").doc("prop_1").delete()
  );
});
