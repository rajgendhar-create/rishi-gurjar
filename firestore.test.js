const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const OWNER_UID = "owner_9926666309";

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

function validBookingPayload(userId, status = "CONFIRMED") {
  const now = new Date();
  return {
    userId,
    pnr: "LNR-MP-84219",
    customerName: "Raj Gendhar",
    customerMobile: "9926666309",
    routeFrom: "Indore",
    routeTo: "Bhopal",
    pickupPoint: "Vijay Nagar Square",
    carModel: "Maruti Suzuki Ertiga (Altica)",
    seatNumbers: "Seat 1, Seat 2",
    seatCount: 2,
    totalFare: 1500,
    phonePeUtr: "992625313188",
    bookingStatus: status,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user: cannot read or create bookings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("bookings").get());
  await assertFails(
    unauthDb.collection("bookings").doc("b1").set(validBookingPayload(ALICE_UID))
  );
});

test("Authenticated user: can create and read their own booking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("bookings")
      .doc("booking_1")
      .set(validBookingPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("bookings").where("userId", "==", ALICE_UID).get()
  );
});

test("Authenticated user: cannot read another user's booking or spoof userId", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("bookings")
      .doc("bob_booking")
      .set(validBookingPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("bookings").doc("bob_booking").get());
  await assertFails(
    aliceDb
      .collection("bookings")
      .doc("spoof_booking")
      .set(validBookingPayload(BOB_UID))
  );
});

test("Shadow Update & Terminal State Locking: rejects ghost fields and completed updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("bookings")
      .doc("b_lock")
      .set(validBookingPayload(ALICE_UID, "CONFIRMED"))
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("bookings").doc("b_lock").update({
      bookingStatus: "IN_TRANSIT",
      isVerifiedGhost: true,
      updatedAt: new Date(),
    })
  );

  // Transition to COMPLETED succeeds
  await assertSucceeds(
    aliceDb.collection("bookings").doc("b_lock").update({
      bookingStatus: "COMPLETED",
      updatedAt: new Date(),
    })
  );

  // Further non-admin update on COMPLETED terminal state fails
  await assertFails(
    aliceDb.collection("bookings").doc("b_lock").update({
      bookingStatus: "CONFIRMED",
      updatedAt: new Date(),
    })
  );
});

test("Owner Authority: verified owner in /admins can list and update any booking", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("admins").doc(OWNER_UID).set({
      userId: OWNER_UID,
      ownerPhone: "9926666309",
      createdAt: new Date(),
    });
    await db
      .collection("bookings")
      .doc("alice_b1")
      .set(validBookingPayload(ALICE_UID, "CONFIRMED"));
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  await assertSucceeds(ownerDb.collection("bookings").get());
  await assertSucceeds(
    ownerDb.collection("bookings").doc("alice_b1").update({
      bookingStatus: "IN_TRANSIT",
      updatedAt: new Date(),
    })
  );
});

test("Owner Authority: verified owner can update tariffs and cars, spoofed updatedBy and unverified email are rejected", async () => {
  const now = new Date();
  const tariffPayload = {
    tariffId: "DEFAULT_TARIFF",
    windsorPerKmRate: 20.0,
    dzirePerKmRate: 15.0,
    alticaPerKmRate: 18.0,
    fullCarMultiplier: 1.0,
    seasonalMultiplier: 1.0,
    seasonName: "Standard",
    updatedBy: "9926666309",
    updatedAt: now,
  };

  const spoofedCarPayload = {
    carId: "CAR-WINDSOR-01",
    modelName: "MG Windsor EV",
    fleetType: "MG_WINDSOR",
    plateNumber: "MP 09 ZC 4920",
    totalSeats: 4,
    isActive: true,
    blockedSeatsCsv: "",
    updatedBy: "9926666309",
    updatedAt: now,
  };

  // Alice spoofing updatedBy: "9926666309" MUST FAIL under strict RBAC
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("pricing_tariffs").doc("DEFAULT_TARIFF").set(tariffPayload));
  await assertFails(aliceDb.collection("fleet_cars").doc("CAR-WINDSOR-01").set(spoofedCarPayload));

  // Unverified owner email token MUST FAIL
  const unverifiedOwnerDb = testEnv.authenticatedContext("unverified_uid", {
    email: "rajgendhar@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedOwnerDb.collection("pricing_tariffs").doc("DEFAULT_TARIFF").set(tariffPayload));

  // Verified owner email token SUCCEEDS
  const verifiedOwnerDb = testEnv.authenticatedContext("verified_owner_uid", {
    email: "rajgendhar@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(verifiedOwnerDb.collection("pricing_tariffs").doc("DEFAULT_TARIFF").set(tariffPayload));
  await assertSucceeds(verifiedOwnerDb.collection("fleet_cars").doc("CAR-WINDSOR-01").set(spoofedCarPayload));

  // Alice can read them
  await assertSucceeds(aliceDb.collection("pricing_tariffs").doc("DEFAULT_TARIFF").get());
  await assertSucceeds(aliceDb.collection("fleet_cars").doc("CAR-WINDSOR-01").get());
});

test("Public collection listing: unauthenticated devices can list fleet_cars, discount_coupons, fleet_drivers, pricing_tariffs, and feedback", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("fleet_cars").get());
  await assertSucceeds(unauthDb.collection("discount_coupons").get());
  await assertSucceeds(unauthDb.collection("fleet_drivers").get());
  await assertSucceeds(unauthDb.collection("pricing_tariffs").get());
  await assertSucceeds(unauthDb.collection("feedback").get());
});

test("Trip Feedback: customers can submit valid feedback with ratings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const validFeedback = {
    feedbackId: "fb_LNR123_456",
    bookingPnr: "LNR-MP-84219",
    customerMobile: "9926666309",
    customerName: "Raj Gendhar",
    driverName: "Vikram Patel",
    carModel: "MG Windsor EV",
    driverRating: 5,
    vehicleRating: 5,
    comment: "Excellent EV ride, smooth and punctual!",
    createdAt: new Date(),
  };
  await assertSucceeds(aliceDb.collection("feedback").doc("fb_LNR123_456").set(validFeedback));
});

test("Strict 3-Vehicle & 3-Driver Roster: rejects unauthorized duplicate car or driver IDs even for verified Owner", async () => {
  const now = new Date();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "rajgendhar@gmail.com",
    email_verified: true,
  }).firestore();

  const duplicateCarPayload = {
    carId: "CAR-DUMMY-99",
    modelName: "Unauthorized Duplicate Car",
    fleetType: "SWIFT_DZIRE",
    plateNumber: "MP 09 XX 0000",
    totalSeats: 4,
    isActive: true,
    blockedSeatsCsv: "",
    updatedBy: "9926666309",
    updatedAt: now,
  };

  const duplicateDriverPayload = {
    driverId: "DRV-999",
    driverName: "Ghost Driver",
    driverPhone: "9926666309",
    assignedCarId: "CAR-WINDSOR-01",
    assignedCarModel: "MG Windsor EV",
    assignedPlateNumber: "MP 09 ZC 4920",
    currentLocation: "Indore",
    dutyStatus: "ON_DUTY",
    latitude: 22.7196,
    longitude: 75.8577,
    speedKmH: 45,
    headingDegrees: 90.0,
    updatedBy: "9926666309",
    updatedAt: now,
  };

  // Even for verified Owner, non-canonical car/driver IDs are strictly rejected
  await assertFails(verifiedOwnerDb.collection("fleet_cars").doc("CAR-DUMMY-99").set(duplicateCarPayload));
  await assertFails(verifiedOwnerDb.collection("fleet_drivers").doc("DRV-999").set(duplicateDriverPayload));

  // Canonical driver DRV-101 assigned to CAR-WINDSOR-01 succeeds
  const validDriverPayload = {
    ...duplicateDriverPayload,
    driverId: "DRV-101",
    driverName: "Rajesh Verma",
  };
  await assertSucceeds(verifiedOwnerDb.collection("fleet_drivers").doc("DRV-101").set(validDriverPayload));
});

test("User Profile Synchronization: authenticated user can create and update displayName, mobile, email, and address", async () => {
  const now = new Date();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const initialProfile = {
    userId: ALICE_UID,
    fullName: "Aarav Sharma",
    mobileNumber: "9876543210",
    email: "aarav@example.com",
    currentAddress: "Vijay Nagar, Indore",
    membershipType: "NONE",
    hasCrown: false,
    walletBalance: 0,
    updatedAt: now,
    createdAt: now,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(initialProfile));

  // Updating allowed editable profile fields (excluding createdAt mutation) succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Aarav Verma",
      mobileNumber: "9876501234",
      email: "aarav.verma@example.com",
      currentAddress: "Bhanwarkuan Square, Indore",
      updatedAt: new Date(),
    })
  );

  // Attempting to spoof an unauthorized field like role/isAdmin on update fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(),
    })
  );

  // Another user cannot edit Alice's profile
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hacker",
      updatedAt: new Date(),
    })
  );
});

test("Atomic Customer Seat Locking: customer can update only blockedSeatsCsv, isActive, and updatedAt on canonical fleet_cars", async () => {
  const now = new Date();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("fleet_cars").doc("CAR-WINDSOR-01").set({
      carId: "CAR-WINDSOR-01",
      modelName: "MG Windsor EV",
      fleetType: "MG_WINDSOR",
      plateNumber: "MP 09 ZC 4920",
      totalSeats: 4,
      isActive: true,
      blockedSeatsCsv: "",
      updatedBy: "9926666309",
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Customer atomic booking transaction updates only allowed seat-lock fields
  await assertSucceeds(
    aliceDb.collection("fleet_cars").doc("CAR-WINDSOR-01").update({
      blockedSeatsCsv: "1,2",
      isActive: true,
      updatedAt: new Date(),
    })
  );

  // Customer cannot tamper with plateNumber, totalSeats, or updatedBy
  await assertFails(
    aliceDb.collection("fleet_cars").doc("CAR-WINDSOR-01").update({
      blockedSeatsCsv: "1,2,3",
      totalSeats: 10,
      updatedAt: new Date(),
    })
  );
});

test("User RBAC & Backward Compatibility: rejects role/counter self-escalation and updates v1 profiles seamlessly", async () => {
  const now = new Date();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject creating profile with privileged role or tampered counters
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Hacker",
      mobileNumber: "9876543210",
      role: "OWNER",
      membershipType: "NONE",
      hasCrown: false,
      walletBalance: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Hacker",
      mobileNumber: "9876543210",
      membershipType: "NONE",
      hasCrown: false,
      walletBalance: 0,
      totalBookingsCount: 999,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed legacy v1 user doc (missing createdAt, role, schemaVersion) and verify seamless v2 update
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Legacy Alice",
      mobileNumber: "9876543210",
      membershipType: "YEARLY",
      hasCrown: true,
      walletBalance: 500,
      updatedAt: now,
    });
  });

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Alice V2",
      schemaVersion: 2,
      updatedAt: new Date(),
    })
  );
});

test("Express Parcels (/parcels): per-user isolation, status lifecycle, and owner authority", async () => {
  const now = new Date();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "rajgendhar@gmail.com",
    email_verified: true,
  }).firestore();

  const parcelPayload = {
    userId: ALICE_UID,
    waybillNumber: "LNR-WB-7788",
    senderName: "Alice",
    senderPhone: "9876543210",
    receiverName: "Ravi",
    receiverPhone: "9826112233",
    fromCity: "Indore",
    toCity: "Bhopal",
    pickupAddress: "Vijay Nagar Square",
    deliveryAddress: "MP Nagar Zone 1",
    category: "Documents",
    weightCategory: "Up to 2 kg",
    fare: 209,
    pickupOtp: "1234",
    deliveryOtp: "5678",
    status: "BOOKED",
    assignedCarId: "CAR-ERTIGA-02",
    assignedCabPlate: "MP 09 WX 8421",
    estimatedArrival: "Today, 4 hours",
    schemaVersion: 2,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("parcels").doc("LNR-WB-7788").set(parcelPayload));
  await assertSucceeds(aliceDb.collection("parcels").doc("LNR-WB-7788").get());
  await assertFails(bobDb.collection("parcels").doc("LNR-WB-7788").get());
  await assertFails(bobDb.collection("parcels").doc("LNR-WB-9999").set({ ...parcelPayload, waybillNumber: "LNR-WB-9999" }));

  // Owner can list & advance parcel to DELIVERED
  await assertSucceeds(verifiedOwnerDb.collection("parcels").get());
  await assertSucceeds(
    verifiedOwnerDb.collection("parcels").doc("LNR-WB-7788").update({
      status: "DELIVERED",
      updatedAt: new Date(),
    })
  );

  // Customer cannot mutate a terminal DELIVERED parcel
  await assertFails(
    aliceDb.collection("parcels").doc("LNR-WB-7788").update({
      status: "BOOKED",
      updatedAt: new Date(),
    })
  );
});

test("Analytics Summary & Admins Isolation: restricted strictly to verified Owner and admins collection locked", async () => {
  const now = new Date();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "rajgendhar@gmail.com",
    email_verified: true,
  }).firestore();

  const summaryPayload = {
    summaryId: "GLOBAL_METRICS",
    totalBookings: 5,
    totalRevenueInr: 7200,
    totalParcels: 2,
    updatedAt: now,
  };

  await assertFails(aliceDb.collection("analytics_summary").doc("GLOBAL_METRICS").set(summaryPayload));
  await assertSucceeds(verifiedOwnerDb.collection("analytics_summary").doc("GLOBAL_METRICS").set(summaryPayload));
  await assertFails(aliceDb.collection("analytics_summary").doc("GLOBAL_METRICS").get());
  await assertSucceeds(verifiedOwnerDb.collection("analytics_summary").doc("GLOBAL_METRICS").get());

  // /admins is never client-writable
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ userId: ALICE_UID }));
  await assertFails(verifiedOwnerDb.collection("admins").doc(OWNER_UID).set({ userId: OWNER_UID }));
});

test("Multi-role Notifications (/notifications): Owners, Users, and Drivers scoping, spoofing prevention, and read receipts", async () => {
  const now = new Date();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const driverDb = testEnv.authenticatedContext("DRV-101").firestore();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "rajgendhar@gmail.com",
    email_verified: true,
  }).firestore();

  const aliceToOwnerPayload = {
    notificationId: "notif_owner_1",
    recipientRole: "OWNER",
    targetUserId: "",
    targetDriverId: "",
    targetPhone: "9926666309",
    title: "New Cab Booking LNR-MP-90001",
    body: "Alice booked Seat 1 in MG Windsor EV (Indore -> Bhopal)",
    category: "BOOKING",
    relatedRef: "LNR-MP-90001",
    isRead: false,
    createdByUid: ALICE_UID,
    senderRole: "USER",
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated cannot read or write notifications
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("notifications").get());
  await assertFails(unauthDb.collection("notifications").doc("notif_owner_1").set(aliceToOwnerPayload));

  // Customer can create an OWNER or DRIVER booking notification (and self USER notification)
  await assertSucceeds(aliceDb.collection("notifications").doc("notif_owner_1").set(aliceToOwnerPayload));
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_drv_1").set({
      ...aliceToOwnerPayload,
      notificationId: "notif_drv_1",
      recipientRole: "DRIVER",
      targetDriverId: "DRV-101",
    })
  );
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_self_1").set({
      ...aliceToOwnerPayload,
      notificationId: "notif_self_1",
      recipientRole: "USER",
      targetUserId: ALICE_UID,
    })
  );

  // Customer CANNOT spoof a global ALL broadcast or target another customer UID
  await assertFails(
    aliceDb.collection("notifications").doc("notif_spoof_all").set({
      ...aliceToOwnerPayload,
      notificationId: "notif_spoof_all",
      recipientRole: "ALL",
    })
  );
  await assertFails(
    aliceDb.collection("notifications").doc("notif_spoof_bob").set({
      ...aliceToOwnerPayload,
      notificationId: "notif_spoof_bob",
      recipientRole: "USER",
      targetUserId: BOB_UID,
    })
  );

  // Owner can broadcast to ALL, DRIVER, USER, or OWNER
  await assertSucceeds(
    verifiedOwnerDb.collection("notifications").doc("notif_broadcast_1").set({
      notificationId: "notif_broadcast_1",
      recipientRole: "ALL",
      targetUserId: "",
      targetDriverId: "",
      targetPhone: "",
      title: "Monsoon Highway Schedule",
      body: "All Indore <-> Bhopal & Harda cabs running on schedule.",
      category: "BROADCAST",
      relatedRef: "OWNER_BROADCAST",
      isRead: false,
      createdByUid: OWNER_UID,
      senderRole: "OWNER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can broadcast to USER-only (BROADCAST_USERS) as well
  await assertSucceeds(
    verifiedOwnerDb.collection("notifications").doc("notif_user_broadcast_1").set({
      notificationId: "notif_user_broadcast_1",
      recipientRole: "USER",
      targetUserId: "BROADCAST_USERS",
      targetDriverId: "",
      targetPhone: "",
      title: "Customer Discount Alert",
      body: "Use code INDORE100 on MG Windsor EV bookings today.",
      category: "BROADCAST",
      relatedRef: "OWNER_BROADCAST",
      isRead: false,
      createdByUid: OWNER_UID,
      senderRole: "OWNER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Role-scoped read queries: Alice reads own + BROADCAST_USERS + ALL, Driver reads DRIVER + ALL, Owner reads all
  await assertSucceeds(aliceDb.collection("notifications").where("targetUserId", "in", [ALICE_UID, "BROADCAST_USERS"]).get());
  await assertSucceeds(aliceDb.collection("notifications").where("recipientRole", "==", "ALL").get());
  await assertSucceeds(driverDb.collection("notifications").where("recipientRole", "in", ["DRIVER", "ALL"]).get());
  await assertSucceeds(verifiedOwnerDb.collection("notifications").get());

  // Customer/Driver cannot read OWNER-only notification or another customer's notification
  await assertFails(aliceDb.collection("notifications").doc("notif_owner_1").get());
  await assertFails(bobDb.collection("notifications").doc("notif_self_1").get());

  // Recipient can mark notification as read (only isRead & updatedAt), cannot alter body
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_self_1").update({
      isRead: true,
      updatedAt: new Date(),
    })
  );
  await assertFails(
    aliceDb.collection("notifications").doc("notif_self_1").update({
      body: "Tampered message",
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(
    driverDb.collection("notifications").doc("notif_drv_1").update({
      isRead: true,
      updatedAt: new Date(),
    })
  );
});

test("UserProfileScreen: authenticated phone user can save name and emergency contact details, unauthenticated and cross-user fail", async () => {
  const now = new Date();
  const phoneUid = "phone_auth_uid_9826012345";
  const phoneUserDb = testEnv.authenticatedContext(phoneUid, {
    phone_number: "+919826012345",
  }).firestore();

  const initialDoc = {
    userId: phoneUid,
    fullName: "Aarav Sharma",
    mobileNumber: "9826012345",
    emergencyContactName: "Priya Sharma",
    emergencyContactPhone: "9826054321",
    emergencyContactRelation: "Spouse",
    membershipType: "NONE",
    hasCrown: false,
    walletBalance: 0,
    role: "CUSTOMER",
    schemaVersion: 2,
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated cannot create or read user profile
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(phoneUid).set(initialDoc));
  await assertFails(unauthDb.collection("users").doc(phoneUid).get());

  // Phone-authenticated user creates profile with name & emergency contact
  await assertSucceeds(phoneUserDb.collection("users").doc(phoneUid).set(initialDoc));

  // Phone-authenticated user updates name & emergency contact details
  await assertSucceeds(
    phoneUserDb.collection("users").doc(phoneUid).update({
      fullName: "Aarav Verma",
      emergencyContactName: "Rajesh Verma",
      emergencyContactPhone: "9926011223",
      emergencyContactRelation: "Parent",
      updatedAt: new Date(),
    })
  );

  // Another user cannot tamper with phoneUid's emergency contact
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(phoneUid).update({
      emergencyContactPhone: "9000000000",
      updatedAt: new Date(),
    })
  );
});

