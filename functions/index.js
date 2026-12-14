const {
  onDocumentCreated,
  onDocumentUpdated,
} = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { initializeApp } = require("firebase-admin/app");
const {
  getFirestore,
  FieldValue,
  Timestamp,
} = require("firebase-admin/firestore");

initializeApp();

const DATABASE_ID =
  "ai-studio-android-lunoraca-e2d9acb6-d8c9-4bec-aaea-649eaebb64bc";
const db = getFirestore(DATABASE_ID);

const CANONICAL_CARS = {
  "CAR-WINDSOR-01": { driverId: "DRV-101", totalSeats: 4 },
  "CAR-ERTIGA-02": { driverId: "DRV-102", totalSeats: 6 },
  "CAR-DZIRE-03": { driverId: "DRV-103", totalSeats: 4 },
};

function resolveCanonicalCarId(carId, carModel) {
  if (carId && CANONICAL_CARS[carId]) return carId;
  const m = (carModel || "").toLowerCase();
  if (m.includes("windsor")) return "CAR-WINDSOR-01";
  if (m.includes("ertiga") || m.includes("altica") || m.includes("alturas")) {
    return "CAR-ERTIGA-02";
  }
  return "CAR-DZIRE-03";
}

function parseSeatIds(seatNumbersCsv, totalSeats) {
  return String(seatNumbersCsv || "")
    .split(",")
    .map((part) => {
      const m = part.match(/\d+/);
      return m ? parseInt(m[0], 10) : NaN;
    })
    .filter((num) => Number.isInteger(num) && num >= 1 && num <= totalSeats);
}

function dailySummaryId(date = new Date()) {
  const iso = date.toISOString().slice(0, 10);
  return `DAILY_${iso}`;
}

function addNotificationToBatch(
  batch,
  {
    recipientRole,
    targetUserId = "",
    targetDriverId = "",
    targetPhone = "",
    title,
    body,
    category = "BOOKING",
    relatedRef = "",
    senderRole = "SYSTEM",
  }
) {
  const docRef = db.collection("notifications").doc();
  batch.set(docRef, {
    notificationId: docRef.id,
    recipientRole,
    targetUserId: String(targetUserId || ""),
    targetDriverId: ["DRV-101", "DRV-102", "DRV-103"].includes(targetDriverId)
      ? targetDriverId
      : "",
    targetPhone: String(targetPhone || "").slice(0, 20),
    title: String(title || "Lunora Cab Alert").slice(0, 120),
    body: String(body || "").slice(0, 500),
    category,
    relatedRef: String(relatedRef || "").slice(0, 80),
    isRead: false,
    createdByUid: "SYSTEM_CF",
    senderRole,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
}

/**
 * 1. Automatic Aggregation on Booking Creation:
 * - Updates /analytics_summary/GLOBAL_METRICS & DAILY_YYYY-MM-DD
 * - Increments customer /users/{userId} booking/spend counters
 * - Reconciles fleet_cars/{carId} blockedSeatsCsv if needed
 */
exports.onBookingCreated = onDocumentCreated(
  {
    document: "bookings/{bookingId}",
    database: DATABASE_ID,
    region: "asia-south1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const booking = snap.data();
    const carId = resolveCanonicalCarId(booking.carId, booking.carModel);
    const fare = Number(booking.totalFare || 0);
    const status = booking.bookingStatus || "CONFIRMED";

    const carField =
      carId === "CAR-WINDSOR-01"
        ? "windsorBookings"
        : carId === "CAR-ERTIGA-02"
          ? "ertigaBookings"
          : "dzireBookings";

    const statusField =
      status === "COMPLETED"
        ? "completedBookings"
        : status === "CANCELLED"
          ? "cancelledBookings"
          : status === "IN_TRANSIT"
            ? "inTransitBookings"
            : "confirmedBookings";

    const batch = db.batch();

    const globalRef = db.collection("analytics_summary").doc("GLOBAL_METRICS");
    batch.set(
      globalRef,
      {
        summaryId: "GLOBAL_METRICS",
        totalBookings: FieldValue.increment(1),
        [statusField]: FieldValue.increment(1),
        [carField]: FieldValue.increment(1),
        totalRevenueInr:
          status === "CANCELLED"
            ? FieldValue.increment(0)
            : FieldValue.increment(fare),
        schemaVersion: 2,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    const dayId = dailySummaryId();
    const dailyRef = db.collection("analytics_summary").doc(dayId);
    batch.set(
      dailyRef,
      {
        summaryId: dayId,
        totalBookings: FieldValue.increment(1),
        [statusField]: FieldValue.increment(1),
        [carField]: FieldValue.increment(1),
        totalRevenueInr:
          status === "CANCELLED"
            ? FieldValue.increment(0)
            : FieldValue.increment(fare),
        schemaVersion: 2,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    if (booking.userId) {
      const userRef = db.collection("users").doc(booking.userId);
      batch.set(
        userRef,
        {
          totalBookingsCount: FieldValue.increment(1),
          totalSpentInr:
            status === "CANCELLED"
              ? FieldValue.increment(0)
              : FieldValue.increment(fare),
          schemaVersion: 2,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      addNotificationToBatch(batch, {
        recipientRole: "USER",
        targetUserId: booking.userId,
        targetPhone: booking.customerMobile || "",
        title: `Booking Confirmed • ${booking.pnr || ""}`.trim(),
        body: `Your ${booking.carModel || "Lunora Cab"} (${booking.seatNumbers || ""}) from ${booking.routeFrom || "Indore"} to ${booking.routeTo || "Bhopal"} is ${status}.`,
        category: "BOOKING",
        relatedRef: booking.pnr || event.params.bookingId,
      });
    }

    const assignedDriverId =
      booking.driverId && CANONICAL_CARS[carId]
        ? booking.driverId
        : CANONICAL_CARS[carId]?.driverId || "DRV-101";

    addNotificationToBatch(batch, {
      recipientRole: "OWNER",
      title: `New Cab Booking • ${booking.pnr || ""}`.trim(),
      body: `${booking.customerName || "Passenger"} (${booking.customerMobile || ""}) booked ${booking.seatNumbers || ""} in ${booking.carModel || carId} (${booking.routeFrom || ""} → ${booking.routeTo || ""}) • ₹${fare}.`,
      category: "BOOKING",
      relatedRef: booking.pnr || event.params.bookingId,
    });

    addNotificationToBatch(batch, {
      recipientRole: "DRIVER",
      targetDriverId: assignedDriverId,
      title: `New Passenger Pickup • ${booking.routeFrom || "Indore"}`,
      body: `Passenger ${booking.customerName || "Customer"} (${booking.seatNumbers || ""}) assigned for pickup at ${booking.pickupPoint || "Main Hub"} → ${booking.routeTo || "Destination"}.`,
      category: "BOOKING",
      relatedRef: booking.pnr || event.params.bookingId,
    });

    await batch.commit();
  }
);

/**
 * 2. Automatic Status Aggregation & Seat Release on Booking Update:
 * - Reconciles analytics_summary status & revenue counters
 * - Increments completedTripsCount on FleetCar & FleetDriver when COMPLETED
 * - Automatically frees seats on FleetCar when a booking transitions to CANCELLED
 */
exports.onBookingUpdated = onDocumentUpdated(
  {
    document: "bookings/{bookingId}",
    database: DATABASE_ID,
    region: "asia-south1",
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const prevStatus = before.bookingStatus;
    const nextStatus = after.bookingStatus;
    if (prevStatus === nextStatus) return;

    const carId = resolveCanonicalCarId(after.carId, after.carModel);
    const carMeta = CANONICAL_CARS[carId];
    const fare = Number(after.totalFare || 0);

    const statusToField = {
      CONFIRMED: "confirmedBookings",
      IN_TRANSIT: "inTransitBookings",
      COMPLETED: "completedBookings",
      CANCELLED: "cancelledBookings",
    };

    const summaryUpdates = {
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (statusToField[prevStatus]) {
      summaryUpdates[statusToField[prevStatus]] = FieldValue.increment(-1);
    }
    if (statusToField[nextStatus]) {
      summaryUpdates[statusToField[nextStatus]] = FieldValue.increment(1);
    }
    if (prevStatus !== "CANCELLED" && nextStatus === "CANCELLED") {
      summaryUpdates.totalRevenueInr = FieldValue.increment(-fare);
    }

    const batch = db.batch();
    batch.set(
      db.collection("analytics_summary").doc("GLOBAL_METRICS"),
      summaryUpdates,
      { merge: true }
    );

    if (nextStatus === "COMPLETED" && prevStatus !== "COMPLETED") {
      batch.set(
        db.collection("fleet_cars").doc(carId),
        {
          completedTripsCount: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      if (carMeta?.driverId) {
        batch.set(
          db.collection("fleet_drivers").doc(carMeta.driverId),
          {
            completedTripsCount: FieldValue.increment(1),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    }

    const assignedDriverId =
      after.driverId && CANONICAL_CARS[carId]
        ? after.driverId
        : CANONICAL_CARS[carId]?.driverId || "DRV-101";

    if (after.userId) {
      addNotificationToBatch(batch, {
        recipientRole: "USER",
        targetUserId: after.userId,
        targetPhone: after.customerMobile || "",
        title: `Ride Status Updated: ${nextStatus}`,
        body: `Your Lunora Cab booking ${after.pnr || ""} (${after.routeFrom || ""} → ${after.routeTo || ""}) is now ${nextStatus}.`,
        category: "BOOKING",
        relatedRef: after.pnr || event.params.bookingId,
      });
    }

    addNotificationToBatch(batch, {
      recipientRole: "OWNER",
      title: `Booking ${after.pnr || ""} → ${nextStatus}`,
      body: `${after.customerName || "Passenger"} (${after.carModel || carId}) transitioned from ${prevStatus} to ${nextStatus}.`,
      category: "BOOKING",
      relatedRef: after.pnr || event.params.bookingId,
    });

    addNotificationToBatch(batch, {
      recipientRole: "DRIVER",
      targetDriverId: assignedDriverId,
      title: `Trip ${after.pnr || ""} Status: ${nextStatus}`,
      body: `${after.routeFrom || ""} → ${after.routeTo || ""} booking for ${after.customerName || "Passenger"} is now ${nextStatus}.`,
      category: "DRIVER_STATUS",
      relatedRef: after.pnr || event.params.bookingId,
    });

    await batch.commit();

    // Auto-release seats if booking was cancelled without clobbering other active bookings
    if (nextStatus === "CANCELLED" && prevStatus !== "CANCELLED") {
      const carRef = db.collection("fleet_cars").doc(carId);
      const activeSnap = await db
        .collection("bookings")
        .where("carId", "==", carId)
        .where("bookingStatus", "in", ["CONFIRMED", "IN_TRANSIT"])
        .get();

      await db.runTransaction(async (tx) => {
        const carSnap = await tx.get(carRef);
        if (!carSnap.exists) return;

        const carData = carSnap.data();
        const totalSeats = Number(carData.totalSeats || carMeta.totalSeats || 4);
        const currentBlocked = new Set(
          parseSeatIds(carData.blockedSeatsCsv || "", totalSeats)
        );
        const cancelledSeats = parseSeatIds(after.seatNumbers || "", totalSeats);

        const stillBookedElsewhere = new Set();
        for (const doc of activeSnap.docs) {
          if (doc.id === event.params.bookingId) continue;
          const otherSeats = parseSeatIds(
            doc.data().seatNumbers || "",
            totalSeats
          );
          otherSeats.forEach((s) => stillBookedElsewhere.add(s));
        }

        for (const seat of cancelledSeats) {
          if (!stillBookedElsewhere.has(seat)) {
            currentBlocked.delete(seat);
          }
        }

        const updatedBlocked = Array.from(currentBlocked).sort((a, b) => a - b);
        tx.update(carRef, {
          blockedSeatsCsv: updatedBlocked.join(","),
          isActive: updatedBlocked.length < totalSeats,
          updatedAt: FieldValue.serverTimestamp(),
        });
      });
    }
  }
);

/**
 * 3. Automatic Rolling Rating Aggregation on Trip Feedback Creation:
 * - Updates driverRating / ratingCount on /fleet_drivers/{driverId}
 * - Updates vehicleRating / ratingCount on /fleet_cars/{carId}
 * - Updates averageDriverRating / averageVehicleRating / feedbackCount on GLOBAL_METRICS
 */
exports.onFeedbackCreated = onDocumentCreated(
  {
    document: "feedback/{feedbackId}",
    database: DATABASE_ID,
    region: "asia-south1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const fb = snap.data();
    const carId = resolveCanonicalCarId(fb.carId, fb.carModel);
    const driverId =
      fb.driverId && CANONICAL_CARS[carId]
        ? fb.driverId
        : CANONICAL_CARS[carId]?.driverId || "DRV-101";

    const driverRating = Number(fb.driverRating || 5);
    const vehicleRating = Number(fb.vehicleRating || 5);

    const carRef = db.collection("fleet_cars").doc(carId);
    const driverRef = db.collection("fleet_drivers").doc(driverId);
    const summaryRef = db.collection("analytics_summary").doc("GLOBAL_METRICS");

    await db.runTransaction(async (tx) => {
      const [carSnap, driverSnap, summarySnap] = await Promise.all([
        tx.get(carRef),
        tx.get(driverRef),
        tx.get(summaryRef),
      ]);

      if (carSnap.exists) {
        const prevCount = Number(carSnap.get("ratingCount") || 0);
        const prevAvg = Number(carSnap.get("averageRating") || 0);
        const nextCount = prevCount + 1;
        const nextAvg = Number(
          (((prevAvg * prevCount) + vehicleRating) / nextCount).toFixed(2)
        );
        tx.update(carRef, {
          averageRating: nextAvg,
          ratingCount: nextCount,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      if (driverSnap.exists) {
        const prevCount = Number(driverSnap.get("ratingCount") || 0);
        const prevAvg = Number(driverSnap.get("averageRating") || 0);
        const nextCount = prevCount + 1;
        const nextAvg = Number(
          (((prevAvg * prevCount) + driverRating) / nextCount).toFixed(2)
        );
        tx.update(driverRef, {
          averageRating: nextAvg,
          ratingCount: nextCount,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      const prevFbCount = summarySnap.exists
        ? Number(summarySnap.get("feedbackCount") || 0)
        : 0;
      const prevDrvAvg = summarySnap.exists
        ? Number(summarySnap.get("averageDriverRating") || 0)
        : 0;
      const prevVehAvg = summarySnap.exists
        ? Number(summarySnap.get("averageVehicleRating") || 0)
        : 0;
      const nextFbCount = prevFbCount + 1;

      tx.set(
        summaryRef,
        {
          summaryId: "GLOBAL_METRICS",
          feedbackCount: nextFbCount,
          averageDriverRating: Number(
            (((prevDrvAvg * prevFbCount) + driverRating) / nextFbCount).toFixed(
              2
            )
          ),
          averageVehicleRating: Number(
            (((prevVehAvg * prevFbCount) + vehicleRating) / nextFbCount).toFixed(
              2
            )
          ),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    });

    const fbBatch = db.batch();
    addNotificationToBatch(fbBatch, {
      recipientRole: "OWNER",
      title: `New Trip Rating: ★${driverRating}/5`,
      body: `${fb.customerName || "Customer"} rated ${fb.driverName || "Captain"} ★${driverRating}/5 & ${fb.carModel || "Cab"} ★${vehicleRating}/5${fb.comment ? `: "${fb.comment}"` : "."}`,
      category: "FEEDBACK",
      relatedRef: fb.bookingPnr || event.params.feedbackId,
    });
    addNotificationToBatch(fbBatch, {
      recipientRole: "DRIVER",
      targetDriverId: driverId,
      title: `Passenger Rated Your Ride ★${driverRating}/5`,
      body: `${fb.customerName || "Customer"} reviewed PNR ${fb.bookingPnr || ""}: Driver ★${driverRating}/5, Cab ★${vehicleRating}/5.`,
      category: "FEEDBACK",
      relatedRef: fb.bookingPnr || event.params.feedbackId,
    });
    await fbBatch.commit();
  }
);

/**
 * 4. Automatic Parcel Metrics & User Parcel Counter
 */
exports.onParcelCreated = onDocumentCreated(
  {
    document: "parcels/{parcelId}",
    database: DATABASE_ID,
    region: "asia-south1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const parcel = snap.data();

    const batch = db.batch();
    batch.set(
      db.collection("analytics_summary").doc("GLOBAL_METRICS"),
      {
        summaryId: "GLOBAL_METRICS",
        totalParcels: FieldValue.increment(1),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    if (parcel.userId) {
      batch.set(
        db.collection("users").doc(parcel.userId),
        {
          totalParcelsCount: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      addNotificationToBatch(batch, {
        recipientRole: "USER",
        targetUserId: parcel.userId,
        targetPhone: parcel.senderPhone || "",
        title: `Express Parcel Booked • ${parcel.waybillNumber || ""}`.trim(),
        body: `Parcel from ${parcel.fromCity || ""} to ${parcel.toCity || ""} (${parcel.weightCategory || ""}) is scheduled for pickup.`,
        category: "PARCEL",
        relatedRef: parcel.waybillNumber || event.params.parcelId,
      });
    }

    addNotificationToBatch(batch, {
      recipientRole: "OWNER",
      title: `New Parcel Waybill • ${parcel.waybillNumber || ""}`.trim(),
      body: `${parcel.senderName || "Sender"} → ${parcel.receiverName || "Receiver"} (${parcel.fromCity || ""} to ${parcel.toCity || ""}) • ₹${Number(parcel.fare || 0)}.`,
      category: "PARCEL",
      relatedRef: parcel.waybillNumber || event.params.parcelId,
    });

    await batch.commit();
  }
);

exports.onParcelUpdated = onDocumentUpdated(
  {
    document: "parcels/{parcelId}",
    database: DATABASE_ID,
    region: "asia-south1",
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const batch = db.batch();
    let hasWrites = false;

    if (before.status !== "DELIVERED" && after.status === "DELIVERED") {
      batch.set(
        db.collection("analytics_summary").doc("GLOBAL_METRICS"),
        {
          summaryId: "GLOBAL_METRICS",
          deliveredParcels: FieldValue.increment(1),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      hasWrites = true;
    }

    if (before.status !== after.status) {
      if (after.userId) {
        addNotificationToBatch(batch, {
          recipientRole: "USER",
          targetUserId: after.userId,
          title: `Parcel ${after.waybillNumber || ""} → ${after.status}`,
          body: `Your express parcel (${after.fromCity || ""} → ${after.toCity || ""}) status updated to ${after.status}.`,
          category: "PARCEL",
          relatedRef: after.waybillNumber || event.params.parcelId,
        });
      }
      addNotificationToBatch(batch, {
        recipientRole: "OWNER",
        title: `Parcel ${after.waybillNumber || ""} Updated`,
        body: `Status changed from ${before.status} to ${after.status}.`,
        category: "PARCEL",
        relatedRef: after.waybillNumber || event.params.parcelId,
      });
      hasWrites = true;
    }

    if (hasWrites) {
      await batch.commit();
    }
  }
);

/**
 * 5. Scheduled Fleet & Booking Maintenance (Runs every 30 minutes without client intervention)
 * - Auto-completes IN_TRANSIT bookings older than 24 hours
 * - Resets stale driver speed telemetry if untouched for > 4 hours
 */
exports.scheduledFleetStatusMaintenance = onSchedule(
  {
    schedule: "every 30 minutes",
    region: "asia-south1",
  },
  async () => {
    const nowMs = Date.now();
    const bookingCutoff = Timestamp.fromMillis(nowMs - 24 * 60 * 60 * 1000);
    const driverCutoff = Timestamp.fromMillis(nowMs - 4 * 60 * 60 * 1000);

    const [staleBookingsSnap, staleDriversSnap] = await Promise.all([
      db
        .collection("bookings")
        .where("bookingStatus", "==", "IN_TRANSIT")
        .where("updatedAt", "<=", bookingCutoff)
        .limit(50)
        .get(),
      db
        .collection("fleet_drivers")
        .where("dutyStatus", "==", "IN_TRANSIT")
        .where("updatedAt", "<=", driverCutoff)
        .limit(10)
        .get(),
    ]);

    const batch = db.batch();
    let ops = 0;

    for (const doc of staleBookingsSnap.docs) {
      batch.update(doc.ref, {
        bookingStatus: "COMPLETED",
        updatedAt: FieldValue.serverTimestamp(),
      });
      ops += 1;
    }

    for (const doc of staleDriversSnap.docs) {
      batch.update(doc.ref, {
        dutyStatus: "ON_DUTY",
        speedKmH: 0,
        updatedAt: FieldValue.serverTimestamp(),
      });
      ops += 1;
    }

    if (ops > 0) {
      await batch.commit();
    }
  }
);
