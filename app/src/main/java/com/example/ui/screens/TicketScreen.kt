package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.LunoraSampleData
import com.example.data.local.BookingEntity
import com.example.data.local.FleetCarEntity
import com.example.data.local.TripFeedbackEntity
import com.example.model.*
import com.example.ui.components.BookingsDashboard
import com.example.ui.components.LunoraQrCodeView
import com.example.ui.theme.*
import com.example.viewmodel.LunoraTab
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TicketScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val myPersonalBookings by viewModel.myPersonalBookings.collectAsStateWithLifecycle()
    val allBookings by viewModel.roomBookings.collectAsStateWithLifecycle()
    val parcels by viewModel.parcels.collectAsStateWithLifecycle()
    val customerProfile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val fleetCars by viewModel.fleetCars.collectAsStateWithLifecycle()
    val allTripFeedbacks by viewModel.allTripFeedbacks.collectAsStateWithLifecycle()

    var selectedDashboardSection by remember { mutableStateOf("ALL") } // "ALL", "UPCOMING", "PNR", "PARCELS", "FEEDBACK"
    var selectedFilter by remember { mutableStateOf("ACTIVE") }
    var showCancelDialogForPnr by remember { mutableStateOf<String?>(null) }
    var showShareReceiptDialog by remember { mutableStateOf<BookingEntity?>(null) }
    var showQuickParcelDialog by remember { mutableStateOf(false) }

    val signedInName = uiState.loginNameInput.ifBlank { customerProfile?.fullName ?: "Logged-In Traveler" }
    val signedInMobile = uiState.loginMobileInput.ifBlank { customerProfile?.mobileNumber ?: LunoraSampleData.OFFICIAL_PHONE_NUMBER }

    val upcomingBookingsCount = myPersonalBookings.count {
        it.bookingStatus == "CONFIRMED" || it.bookingStatus == "IN_TRANSIT"
    }

    val filteredBookings = myPersonalBookings.filter { booking ->
        val matchesPnr = if (uiState.searchPnrQuery.isNotBlank()) {
            booking.pnr.contains(uiState.searchPnrQuery.trim(), ignoreCase = true) ||
                booking.routeFrom.contains(uiState.searchPnrQuery.trim(), ignoreCase = true) ||
                booking.routeTo.contains(uiState.searchPnrQuery.trim(), ignoreCase = true)
        } else true

        val matchesFilter = if (selectedFilter == "ACTIVE") {
            booking.bookingStatus != "CANCELLED" && booking.bookingStatus != "COMPLETED"
        } else {
            booking.bookingStatus == "CANCELLED" || booking.bookingStatus == "COMPLETED"
        }
        matchesPnr && matchesFilter
    }

    // PNR Lookup matches either personal bookings or exact PNR search across bookings
    val pnrLookupMatch: BookingEntity? = remember(uiState.searchPnrQuery, myPersonalBookings, allBookings) {
        val query = uiState.searchPnrQuery.trim()
        if (query.isNotBlank()) {
            myPersonalBookings.find { it.pnr.contains(query, ignoreCase = true) }
                ?: allBookings.find { it.pnr.equals(query, ignoreCase = true) }
        } else {
            myPersonalBookings.firstOrNull()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg)
            .testTag("centralized_user_dashboard"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. CENTRALIZED USER DASHBOARD EXECUTIVE HEADER
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_dashboard_header_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.lunora_official_logo),
                                contentDescription = "Lunora Official Logo",
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, LunoraGold, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Traveler Command Dashboard",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    if (customerProfile?.hasCrown == true) {
                                        Text("👑", fontSize = 14.sp)
                                    }
                                }
                                Text(
                                    text = "$signedInName • ID: $signedInMobile",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraGoldLight,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Surface(
                            color = LunoraEmerald.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraEmerald)
                        ) {
                            Text(
                                text = "LIVE SYNC",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraEmeraldLight,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3 Real-Time Dashboard KPI Tiles: Upcoming Cabs, PNR Status, Parcel Deliveries
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashboardKpiMiniCard(
                            title = "UPCOMING CABS",
                            value = "$upcomingBookingsCount",
                            subtitle = "${fleetCars.size} Fleet Active",
                            accentColor = LunoraGold,
                            icon = Icons.Default.DirectionsCar,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDashboardSection = "UPCOMING" }
                        )
                        DashboardKpiMiniCard(
                            title = "PNR STATUS",
                            value = pnrLookupMatch?.bookingStatus ?: "READY",
                            subtitle = pnrLookupMatch?.pnr ?: "Instant Check",
                            accentColor = LunoraEmeraldLight,
                            icon = Icons.Default.ConfirmationNumber,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDashboardSection = "PNR" }
                        )
                        DashboardKpiMiniCard(
                            title = "PARCEL TRACK",
                            value = "${parcels.size} Active",
                            subtitle = parcels.firstOrNull()?.status?.label ?: "Cab Courier",
                            accentColor = Color(0xFF38BDF8),
                            icon = Icons.Default.LocalShipping,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDashboardSection = "PARCELS" }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Dashboard Section Filter Pills
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val tabs = listOf(
                            "ALL" to "Unified View",
                            "UPCOMING" to "Upcoming Bookings ($upcomingBookingsCount)",
                            "PNR" to "PNR Status Tracker",
                            "PARCELS" to "Parcel Tracking (${parcels.size})",
                            "FEEDBACK" to "Post-Ride Feedback (${allTripFeedbacks.size})"
                        )
                        items(tabs) { (key, label) ->
                            val isSelected = selectedDashboardSection == key
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) LunoraGold else LunoraNavyCard,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedDashboardSection = key }
                                    .testTag("dashboard_section_$key")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) LunoraNavyDark else Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1B. REAL-TIME UPCOMING RIDES DASHBOARD (Firestore + Offline Sync)
        if (selectedDashboardSection == "ALL" || selectedDashboardSection == "UPCOMING") {
            item {
                BookingsDashboard(
                    bookingsRepository = viewModel.getCloudBookingsRepository(),
                    localFallbackBookings = myPersonalBookings,
                    onTrackRide = { viewModel.selectTab(LunoraTab.TRACKING) },
                    onCancelRide = { pnr -> showCancelDialogForPnr = pnr },
                    onBookNewRide = { viewModel.selectTab(LunoraTab.BOOKING) }
                )
            }
        }

        // 2. LIVE PNR STATUS LOOKUP & TICKET FILTER CARD
        if (selectedDashboardSection == "ALL" || selectedDashboardSection == "PNR" || selectedDashboardSection == "UPCOMING") {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pnr_status_tracker_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = LunoraNavyDark,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Live PNR Status & Boarding Pass Verification",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "Real-time seat, vehicle plate & PhonePe UTR status",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraEmerald,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = uiState.searchPnrQuery,
                            onValueChange = { viewModel.setSearchPnr(it) },
                            placeholder = { Text("Enter PNR (e.g. LNR-MP-...) or route city...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LunoraNavyLight) },
                            trailingIcon = {
                                if (uiState.searchPnrQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchPnr("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pnr_search_input")
                        )

                        // Live PNR Breakdown Banner when a PNR exists or is searched
                        if (pnrLookupMatch != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            PnrLiveStatusBreakdownCard(
                                booking = pnrLookupMatch,
                                onTrackLive = { viewModel.selectTab(LunoraTab.TRACKING) }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Filter Tabs: Active vs Past
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LunoraBg)
                                .padding(2.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedFilter = "ACTIVE" },
                                color = if (selectedFilter == "ACTIVE") LunoraNavyDark else Color.Transparent
                            ) {
                                Text(
                                    text = "Upcoming Cab Bookings ($upcomingBookingsCount)",
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedFilter == "ACTIVE") LunoraGold else LunoraTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedFilter = "PAST" },
                                color = if (selectedFilter == "PAST") LunoraNavyDark else Color.Transparent
                            ) {
                                Text(
                                    text = "Completed & Cancelled",
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedFilter == "PAST") LunoraGold else LunoraTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. UPCOMING CAB BOOKINGS & BOARDING PASSES SECTION
        if (selectedDashboardSection == "ALL" || selectedDashboardSection == "UPCOMING" || selectedDashboardSection == "PNR") {
            if (filteredBookings.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = LunoraNavyDark,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No Upcoming Cab Bookings Under This Filter",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "Book a seat on our 3 official fleet vehicles — MG Windsor EV (4 Seats), Altica/Ertiga (6 Seats), or Swift Dzire (4 Seats) — for instant PNR confirmation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.selectTab(LunoraTab.BOOKING) },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.EventSeat, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Book Cab Seat Now", color = LunoraGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(filteredBookings, key = { it.pnr }) { booking ->
                    RoomMTicketCard(
                        booking = booking,
                        onTrackCab = { viewModel.selectTab(LunoraTab.TRACKING) },
                        onCancelClick = { showCancelDialogForPnr = booking.pnr },
                        onShareReceipt = { showShareReceiptDialog = booking },
                        onRateTrip = { viewModel.openTripFeedbackDialog(booking) }
                    )
                }
            }
        }

        // 4. CURRENT PARCEL DELIVERY TRACKING SECTION
        if (selectedDashboardSection == "ALL" || selectedDashboardSection == "PARCELS") {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_parcel_tracking_header")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(LunoraNavyDark),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalShipping,
                                    contentDescription = null,
                                    tint = LunoraGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Current Parcel Delivery Tracking (${parcels.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Same-day intercity cab trunk courier with OTP security",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraTextSecondary
                                )
                            }
                        }

                        Button(
                            onClick = { showQuickParcelDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("dashboard_new_parcel_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Send Parcel", color = LunoraGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            items(parcels, key = { it.waybillNumber }) { parcel ->
                ParcelCard(parcel = parcel)
            }
        }

        // 5. POST-RIDE FEEDBACK & JOURNEY RATING SECTION (Synced with Firestore 'feedback')
        if (selectedDashboardSection == "ALL" || selectedDashboardSection == "FEEDBACK") {
            item {
                DashboardPostRideFeedbackSection(
                    personalBookings = myPersonalBookings,
                    fleetCars = fleetCars,
                    feedbacks = allTripFeedbacks,
                    onSubmitFeedback = { targetPnr, driverStars, vehicleStars, commentText ->
                        viewModel.submitTripFeedback(
                            pnr = targetPnr,
                            driverRating = driverStars,
                            vehicleRating = vehicleStars,
                            comment = commentText
                        )
                    }
                )
            }
        }
    }

    // Quick Send Parcel Modal Dialog inside Centralized Dashboard
    if (showQuickParcelDialog) {
        AlertDialog(
            onDismissRequest = { showQuickParcelDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.LocalShipping, contentDescription = null, tint = LunoraGold)
                    Text("Book Cab Trunk Parcel", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dispatch a same-day parcel on the next departing Lunora cab (${uiState.fromCity} → ${uiState.toCity}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary
                    )
                    OutlinedTextField(
                        value = uiState.parcelSenderName,
                        onValueChange = { viewModel.updateParcelForm(senderName = it) },
                        label = { Text("Sender Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.parcelReceiverName,
                        onValueChange = { viewModel.updateParcelForm(receiverName = it) },
                        label = { Text("Receiver Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.parcelFromCity,
                            onValueChange = { viewModel.updateParcelForm(fromCity = it) },
                            label = { Text("From City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.parcelToCity,
                            onValueChange = { viewModel.updateParcelForm(toCity = it) },
                            label = { Text("To City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Estimated Courier Fare: ₹${viewModel.calculateParcelFare()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitParcelBooking()
                        showQuickParcelDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark)
                ) {
                    Text("Generate Waybill & Track", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickParcelDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Cancel Booking Dialog
    if (showCancelDialogForPnr != null) {
        val pnr = showCancelDialogForPnr!!
        AlertDialog(
            onDismissRequest = { showCancelDialogForPnr = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444)) },
            title = { Text("Cancel Booking $pnr?") },
            text = {
                Text("Confirm cancellation for booking $pnr. Operator contact: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelTicket(pnr)
                        showCancelDialogForPnr = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier.testTag("confirm_cancel_ticket_button")
                ) {
                    Text("Confirm Cancellation", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialogForPnr = null }) {
                    Text("Keep Booking")
                }
            }
        )
    }

    // Share Receipt Modal Dialog
    if (showShareReceiptDialog != null) {
        val booking = showShareReceiptDialog!!
        AlertDialog(
            onDismissRequest = { showShareReceiptDialog = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = LunoraGold)
                    Text("Digital Boarding Pass Receipt", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("PNR: ${booking.pnr}", fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                    Text("Route: ${booking.routeFrom} to ${booking.routeTo}", style = MaterialTheme.typography.bodyMedium)
                    Text("Vehicle: ${booking.carModel}", style = MaterialTheme.typography.bodySmall)
                    Text("Seats: ${booking.seatNumbers} (${booking.seatCount} Seat(s))", style = MaterialTheme.typography.bodySmall)
                    Text("Traveler(s): ${booking.travelerDetailsJson}", style = MaterialTheme.typography.bodySmall)
                    Text("PhonePe UTR: ${booking.phonePeUtr}", fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8))
                    Text("Contact Phone: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}", style = MaterialTheme.typography.bodySmall)
                    Divider(color = LunoraBorder)
                    Text("Total Paid: ₹${booking.totalFare.toInt()} via ${booking.paymentMethod}", fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showShareReceiptDialog = null },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark)
                ) {
                    Text("Close Receipt", color = LunoraGold)
                }
            }
        )
    }

    // Trip Feedback & Rating Dialog (Stores in Room & Firestore feedback collection)
    if (uiState.showTripFeedbackDialog && uiState.feedbackTargetBooking != null) {
        val booking = uiState.feedbackTargetBooking!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissTripFeedbackDialog() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = LunoraGold)
                    Text("Rate Trip & Captain", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PNR: ${booking.pnr} • ${booking.carModel}", style = MaterialTheme.typography.bodySmall, color = LunoraTextMuted)

                    Text("Captain / Driver Rating:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { viewModel.setFeedbackDriverRating(star) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (star <= uiState.feedbackDriverRating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$star stars",
                                    tint = if (star <= uiState.feedbackDriverRating) LunoraGold else LunoraBorder
                                )
                            }
                        }
                    }

                    Text("Vehicle Cleanliness & Ride Comfort:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { viewModel.setFeedbackVehicleRating(star) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (star <= uiState.feedbackVehicleRating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$star stars",
                                    tint = if (star <= uiState.feedbackVehicleRating) LunoraGold else LunoraBorder
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.feedbackCommentInput,
                        onValueChange = { viewModel.setFeedbackCommentInput(it) },
                        label = { Text("Trip Feedback & Experience (Optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitCurrentTripFeedback() },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("submit_trip_feedback_button")
                ) {
                    Text("Save Feedback ⭐", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissTripFeedbackDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DashboardKpiMiniCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LunoraNavyCard,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.7f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = subtitle,
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PnrLiveStatusBreakdownCard(
    booking: BookingEntity,
    onTrackLive: () -> Unit
) {
    val isConfirmed = booking.bookingStatus == "CONFIRMED" || booking.bookingStatus == "IN_TRANSIT"
    Surface(
        color = LunoraBg,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isConfirmed) LunoraEmerald.copy(alpha = 0.5f) else LunoraBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pnr_live_status_banner_${booking.pnr}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = if (isConfirmed) Icons.Default.Verified else Icons.Default.Info,
                        contentDescription = null,
                        tint = if (isConfirmed) LunoraEmerald else Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "PNR: ${booking.pnr}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                }

                Surface(
                    color = if (isConfirmed) LunoraEmeraldLight else Color(0xFFFEE2E2),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "STATUS: ${booking.bookingStatus}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isConfirmed) LunoraEmerald else Color(0xFFDC2626),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${booking.routeFrom} → ${booking.routeTo} (${booking.departureTime})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "${booking.carModel} • Seats: ${booking.seatNumbers} • UTR: ${booking.phonePeUtr}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                }

                if (isConfirmed) {
                    TextButton(onClick = onTrackLive) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("GPS Radar", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                    }
                }
            }
        }
    }
}

@Composable
fun RoomMTicketCard(
    booking: BookingEntity,
    onTrackCab: () -> Unit,
    onCancelClick: () -> Unit,
    onShareReceipt: () -> Unit,
    onRateTrip: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ticket_card_${booking.pnr}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Surface(
                color = LunoraNavyDark,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.lunora_official_logo),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("LUNORA M-TICKET (VERIFIED PNR)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = LunoraGold)
                            Text("PNR: ${booking.pnr}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    val isConfirmed = booking.bookingStatus == "CONFIRMED"
                    Surface(
                        color = if (isConfirmed) LunoraEmerald.copy(alpha = 0.2f) else Color(0xFFEF4444).copy(alpha = 0.2f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isConfirmed) LunoraEmerald else Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = booking.bookingStatus,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isConfirmed) LunoraEmerald else Color(0xFFEF4444),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Body
            Column(modifier = Modifier.padding(16.dp)) {
                // Route & Times
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(booking.departureTime, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        Text(booking.routeFrom, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(24.dp))
                        Text(booking.travelDate, style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Arrival Hub", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        Text(booking.routeTo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = LunoraBorder)

                // QR Code and Details
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LunoraQrCodeView(
                            data = "PNR:${booking.pnr}|SEATS:${booking.seatNumbers}|PHONE:${LunoraSampleData.OFFICIAL_PHONE_NUMBER}|UTR:${booking.phonePeUtr}",
                            sizeDp = 130
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Scan at Boarding", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                    }

                    Column(
                        modifier = Modifier.weight(1f).padding(start = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(color = LunoraBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("ASSIGNED SEATS", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                                Text(booking.seatNumbers, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            }
                        }

                        Surface(color = LunoraBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("VEHICLE & PHONEPE UTR", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                                Text(booking.carModel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                Text("UTR: ${booking.phonePeUtr}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Total Paid:", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                            Text("₹${booking.totalFare.toInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        }
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = LunoraBorder)

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (booking.bookingStatus == "CONFIRMED") {
                        Button(
                            onClick = onTrackCab,
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1.1f).testTag("track_ticket_${booking.pnr}")
                        ) {
                            Icon(Icons.Default.NearMe, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Track", color = LunoraGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onShareReceipt,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Receipt", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    FilledTonalButton(
                        onClick = onRateTrip,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = LunoraGold.copy(alpha = 0.2f)),
                        modifier = Modifier.weight(1f).testTag("rate_trip_button_${booking.pnr}")
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rate", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    }

                    if (booking.bookingStatus == "CONFIRMED") {
                        IconButton(
                            onClick = onCancelClick,
                            modifier = Modifier.testTag("cancel_booking_btn_${booking.pnr}")
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = "Cancel", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardPostRideFeedbackSection(
    personalBookings: List<BookingEntity>,
    fleetCars: List<FleetCarEntity>,
    feedbacks: List<TripFeedbackEntity>,
    onSubmitFeedback: (String, Int, Int, String) -> Unit
) {
    val rideOptions = remember(personalBookings, fleetCars) {
        if (personalBookings.isNotEmpty()) {
            personalBookings.map {
                Triple(
                    it.pnr,
                    "${it.pnr} • ${it.routeFrom} → ${it.routeTo}",
                    it.carModel
                )
            }
        } else {
            val sourceCars = if (fleetCars.isNotEmpty()) {
                fleetCars
            } else {
                listOf(
                    FleetCarEntity(
                        carId = "CAR-WINDSOR-01",
                        modelName = "MG Windsor EV",
                        plateNumber = "MP-09-EV-2026",
                        fleetTypeName = "MG_WINDSOR",
                        totalSeats = 4,
                        seat1Price = 1200,
                        otherSeatsPrice = 1000,
                        charterPrice = 4200,
                        driverId = "DRV-101",
                        driverName = "Rajesh Sharma",
                        driverPhone = "9926666309",
                        currentLocation = "Indore Vijay Nagar",
                        departureTime = "07:00 AM",
                        arrivalTime = "10:15 AM"
                    ),
                    FleetCarEntity(
                        carId = "CAR-ERTIGA-02",
                        modelName = "Maruti Suzuki Ertiga (Altica)",
                        plateNumber = "MP-09-CR-4545",
                        fleetTypeName = "ERTIGA_6SEATER",
                        totalSeats = 6,
                        seat1Price = 800,
                        otherSeatsPrice = 700,
                        charterPrice = 4300,
                        driverId = "DRV-102",
                        driverName = "Vikram Rathore",
                        driverPhone = "9926731515",
                        currentLocation = "Indore Radisson Square",
                        departureTime = "08:00 AM",
                        arrivalTime = "11:20 AM"
                    ),
                    FleetCarEntity(
                        carId = "CAR-DZIRE-03",
                        modelName = "Maruti Suzuki Swift Dzire",
                        plateNumber = "MP-09-TA-7788",
                        fleetTypeName = "SWIFT_DZIRE",
                        totalSeats = 4,
                        seat1Price = 800,
                        otherSeatsPrice = 700,
                        charterPrice = 2900,
                        driverId = "DRV-103",
                        driverName = "Anil Patidar",
                        driverPhone = "9926253131",
                        currentLocation = "Bhopal ISBT Hub",
                        departureTime = "09:15 AM",
                        arrivalTime = "12:30 PM"
                    )
                )
            }
            sourceCars.map { car ->
                Triple("RIDE-${car.carId}", "${car.modelName} (${car.plateNumber})", car.modelName)
            }
        }
    }

    var selectedRidePnr by remember(rideOptions) {
        mutableStateOf(rideOptions.firstOrNull()?.first ?: "RIDE-CAR-WINDSOR-01")
    }
    var driverRating by remember { mutableIntStateOf(5) }
    var vehicleRating by remember { mutableIntStateOf(5) }
    var commentText by remember { mutableStateOf("") }
    var submittedBanner by remember { mutableStateOf<String?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_post_ride_feedback_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(LunoraNavyDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.RateReview,
                            contentDescription = null,
                            tint = LunoraGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Post-Ride Feedback & Journey Rating",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Rate your cab driver & comfort — synced live with Firestore",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                    }
                }
            }

            // Ride / Vehicle selector chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Select Ride PNR / Official Cab",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = LunoraNavyDark
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rideOptions, key = { it.first }) { (pnrKey, label, _) ->
                        FilterChip(
                            selected = selectedRidePnr == pnrKey,
                            onClick = { selectedRidePnr = pnrKey },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunoraNavyDark,
                                selectedLabelColor = LunoraGold
                            ),
                            modifier = Modifier.testTag("dashboard_feedback_ride_chip_$pnrKey")
                        )
                    }
                }
            }

            // Driver rating row (48dp touch targets)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Captain / Driver Rating ($driverRating/5)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = LunoraNavyDark
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { driverRating = star },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dashboard_feedback_driver_star_$star")
                        ) {
                            Icon(
                                imageVector = if (star <= driverRating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Rate driver $star stars",
                                tint = if (star <= driverRating) LunoraGold else LunoraBorder,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            // Vehicle cleanliness & comfort rating row (48dp touch targets)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Vehicle Cleanliness & Ride Comfort ($vehicleRating/5)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = LunoraNavyDark
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { vehicleRating = star },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dashboard_feedback_vehicle_star_$star")
                        ) {
                            Icon(
                                imageVector = if (star <= vehicleRating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Rate vehicle $star stars",
                                tint = if (star <= vehicleRating) LunoraGold else LunoraBorder,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = commentText,
                onValueChange = { commentText = it },
                label = { Text("Share your ride experience, captain behaviour, or suggestions") },
                placeholder = { Text("Smooth ride on Indore–Bhopal highway, clean cab...") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_feedback_comment_input")
            )

            Button(
                onClick = {
                    val cleanComment = commentText.trim()
                    onSubmitFeedback(selectedRidePnr, driverRating, vehicleRating, cleanComment)
                    submittedBanner = "Thank you! Rating ($driverRating★ Driver / $vehicleRating★ Cab) for $selectedRidePnr synced to Cloud Firestore."
                    commentText = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("dashboard_submit_feedback_btn")
            ) {
                Icon(Icons.Default.CloudDone, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Submit Journey Feedback to Cloud", color = LunoraGold, fontWeight = FontWeight.ExtraBold)
            }

            if (!submittedBanner.isNullOrBlank()) {
                Surface(
                    color = LunoraEmeraldLight,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = submittedBanner!!,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraEmerald,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (feedbacks.isNotEmpty()) {
                Divider(color = LunoraBorder)
                Text(
                    text = "Submitted Ride Reviews (${feedbacks.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraNavyDark
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_feedback_list")
                ) {
                    feedbacks.take(5).forEach { fb ->
                        val dateStr = remember(fb.createdAt) {
                            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(fb.createdAt))
                        }
                        Surface(
                            color = LunoraBg,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${fb.bookingPnr} • ${fb.carModel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = dateStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraTextMuted
                                    )
                                }
                                Text(
                                    text = "Driver ${fb.driverRating}★ (${fb.driverName}) • Vehicle ${fb.vehicleRating}★",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraEmerald
                                )
                                if (fb.comment.isNotBlank()) {
                                    Text(
                                        text = "\"${fb.comment}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunoraTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

