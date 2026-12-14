package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BookingEntity
import com.example.data.local.DriverEntity
import com.example.ui.components.NotificationInboxDialog
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverDashboardScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    onExitDriverMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val driver = uiState.authenticatedDriver
    val allBookings by viewModel.roomBookings.collectAsStateWithLifecycle()
    val cloudNotifications by viewModel.cloudNotifications.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf("MANIFEST") } // "MANIFEST" or "TELEMETRY"

    // BackHandler safely returns from Driver Mode
    BackHandler {
        onExitDriverMode()
    }

    if (driver == null) {
        DriverLoginView(
            viewModel = viewModel,
            uiState = uiState,
            onBack = onExitDriverMode,
            modifier = modifier
        )
        return
    }

    // Filter bookings for this driver's assigned vehicle or all active intercity passengers
    val driverManifestBookings = remember(allBookings, driver.assignedCarModel) {
        val filtered = allBookings.filter { booking ->
            booking.bookingStatus != "CANCELLED" && (
                booking.carModel.contains(driver.assignedCarModel, ignoreCase = true) ||
                driver.assignedCarModel.contains(booking.carModel, ignoreCase = true) ||
                driver.assignedPlateNumber.contains(booking.carModel, ignoreCase = true)
            )
        }
        if (filtered.isNotEmpty()) filtered else allBookings.filter { it.bookingStatus != "CANCELLED" }.take(6)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Driver Console",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (driver.dutyStatus == "ON_DUTY") Color(0xFF10B981) else Color(0xFFF59E0B)
                            ) {
                                Text(
                                    text = if (driver.dutyStatus == "ON_DUTY") "ON DUTY" else "OFF DUTY",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${driver.driverName} • ${driver.assignedCarModel} (${driver.assignedPlateNumber})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onExitDriverMode,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("driver_back_button")
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Exit Driver Mode")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.openNotificationInbox() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("driver_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge(
                                        containerColor = Color(0xFFEF4444),
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = if (unreadNotificationsCount > 9) "9+" else "$unreadNotificationsCount",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Driver Notifications")
                        }
                    }
                    IconButton(
                        onClick = { viewModel.logoutDriver() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("driver_logout_button")
                    ) {
                        Icon(Icons.Default.ExitToApp, contentDescription = "Logout Driver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Driver Vehicle & Duty Status Header Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("driver_status_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = driver.driverName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Mobile: +91 ${driver.driverPhone}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFFD700),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "4.95",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                                Text(
                                    text = "${driver.totalTrips} Trips Completed",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }

                        Divider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))

                        // Duty Status Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Current Duty Shift",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.updateDriverDuty("ON_DUTY") },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (driver.dutyStatus == "ON_DUTY") Color(0xFF10B981) else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (driver.dutyStatus == "ON_DUTY") Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("driver_on_duty_button")
                                ) {
                                    Text("On Duty", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { viewModel.updateDriverDuty("OFF_DUTY") },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (driver.dutyStatus == "OFF_DUTY") Color(0xFFEF4444) else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (driver.dutyStatus == "OFF_DUTY") Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("driver_off_duty_button")
                                ) {
                                    Text("Off Duty", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Live Location Check-In Card (Tracked by Owner in Real-Time)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("driver_location_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Live Highway Check-in (Tracked by Owner)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Current: ${driver.currentLocation}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )

                        // Quick Highway Landmark Pills
                        Text(
                            text = "Quick Highway Landmarks:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val checkpoints = listOf(
                            "Indore Vijay Nagar Hub",
                            "Dewas Bypass Toll Plaza",
                            "Ashta Midway Food Court",
                            "Sehore Crescent Flyover",
                            "Bhopal Lalghati Terminal",
                            "Harda Main Stand"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            items(checkpoints) { checkpoint ->
                                FilterChip(
                                    selected = driver.currentLocation == checkpoint,
                                    onClick = {
                                        viewModel.checkInDriverLocation(checkpoint)
                                    },
                                    label = { Text(checkpoint, fontSize = 11.sp) }
                                )
                            }
                        }

                        // Custom Location input
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = uiState.driverCheckInLocationInput,
                                onValueChange = { viewModel.setDriverCheckInLocationInput(it) },
                                label = { Text("Custom Landmark / Toll", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).testTag("driver_custom_location_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(
                                onClick = {
                                    viewModel.checkInDriverLocation(uiState.driverCheckInLocationInput)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("driver_checkin_button")
                            ) {
                                Text("Check-In")
                            }
                        }
                    }
                }
            }

            // Passenger Pickup & Drop Section Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Passenger Pickup & Drop Manifest",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Where people are taking and where they have to go (${driverManifestBookings.size} active)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (driverManifestBookings.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.DirectionsCar,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "No active passengers assigned right now",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "When customers book your cab, their pickup point, drop destination, and seats will show here automatically.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            } else {
                items(driverManifestBookings) { booking ->
                    DriverPassengerManifestCard(
                        booking = booking,
                        driver = driver,
                        context = context,
                        onUpdateStatus = { newStatus ->
                            viewModel.updateOwnerBookingStatus(booking.pnr, newStatus)
                        }
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (uiState.showNotificationInboxDialog) {
        NotificationInboxDialog(
            notifications = cloudNotifications,
            onMarkRead = { id -> viewModel.markNotificationRead(id) },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onDismiss = { viewModel.closeNotificationInbox() }
        )
    }
}

@Composable
fun DriverPassengerManifestCard(
    booking: BookingEntity,
    driver: DriverEntity,
    context: Context,
    onUpdateStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("driver_passenger_card_${booking.pnr}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // PNR & Date Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "PNR: ${booking.pnr}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "PAID via PhonePe (UTR: ${booking.phonePeUtr.take(12)})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF047857),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Passenger Name & Seats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = booking.customerName.ifBlank { "Passenger (${booking.customerMobile})" },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "+91 ${booking.customerMobile}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "Seats: ${booking.seatNumbers}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Divider(Modifier.padding(vertical = 12.dp))

            // "Where the people are taking" (Pickup Point)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FlightTakeoff,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WHERE PEOPLE ARE TAKING (PICKUP POINT)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF059669)
                    )
                    Text(
                        text = "${booking.routeFrom} — Near Main Boarding Point (${booking.departureTime})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = {
                        val gmmIntentUri = Uri.parse("geo:0,0?q=${Uri.encode("${booking.routeFrom} Bus Stand")}")
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                            setPackage("com.google.android.apps.maps")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { context.startActivity(mapIntent) }.onFailure {
                            context.startActivity(Intent(Intent.ACTION_VIEW, gmmIntentUri).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = "Map Navigation", tint = Color(0xFF059669))
                }
            }

            Spacer(Modifier.height(10.dp))

            // "Where they have to go" (Drop Point)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FlightLand,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WHERE THEY HAVE TO GO (DROP DESTINATION)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFDC2626)
                    )
                    Text(
                        text = "${booking.routeTo} — City Center Drop",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = {
                        val gmmIntentUri = Uri.parse("geo:0,0?q=${Uri.encode("${booking.routeTo} City Center")}")
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                            setPackage("com.google.android.apps.maps")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { context.startActivity(mapIntent) }.onFailure {
                            context.startActivity(Intent(Intent.ACTION_VIEW, gmmIntentUri).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = "Map Navigation", tint = Color(0xFFDC2626))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Direct Communication Actions: Call & WhatsApp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${booking.customerMobile}")).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(callIntent)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Call Passenger", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        val message = "Hello ${booking.customerName.ifBlank { "Passenger" }}, I am your Lunora driver ${driver.driverName} driving ${driver.assignedCarModel} (${driver.assignedPlateNumber}). I am arriving at your pickup location (${booking.routeFrom}) for PNR ${booking.pnr}."
                        PaymentAndWhatsAppLauncher.openWhatsAppDirectChat(
                            context = context,
                            phone = booking.customerMobile,
                            message = message
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("WhatsApp Passenger", fontSize = 12.sp, color = Color.White)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Real-Time Ride Progress Actions for Driver (Live Synced with Customer Ticket & Owner Radar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when (booking.bookingStatus) {
                        "COMPLETED" -> Color(0xFF10B981).copy(alpha = 0.15f)
                        "IN_TRANSIT" -> Color(0xFF3B82F6).copy(alpha = 0.15f)
                        "CANCELLED" -> Color(0xFFEF4444).copy(alpha = 0.15f)
                        else -> Color(0xFFF59E0B).copy(alpha = 0.15f)
                    }
                ) {
                    Text(
                        text = "Trip Status: ${booking.bookingStatus}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (booking.bookingStatus) {
                            "COMPLETED" -> Color(0xFF047857)
                            "IN_TRANSIT" -> Color(0xFF1D4ED8)
                            "CANCELLED" -> Color(0xFFDC2626)
                            else -> Color(0xFFB45309)
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (booking.bookingStatus == "CONFIRMED") {
                    FilledTonalButton(
                        onClick = { onUpdateStatus("IN_TRANSIT") },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("▶ Start Trip", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (booking.bookingStatus == "IN_TRANSIT") {
                    Button(
                        onClick = { onUpdateStatus("COMPLETED") },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("✓ Mark Completed", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverLoginView(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Driver Verification Portal", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Badge,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Authorized Driver Login",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enter your registered driver mobile number to access your passenger manifest and live tracking console.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            OutlinedTextField(
                value = uiState.driverLoginPhoneInput,
                onValueChange = { viewModel.setDriverLoginPhoneInput(it) },
                label = { Text("Driver Mobile Number") },
                placeholder = { Text("e.g. 9826011111") },
                prefix = { Text("+91 ") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("driver_login_phone_input"),
                shape = RoundedCornerShape(12.dp)
            )

            if (uiState.driverLoginErrorMessage != null) {
                Text(
                    text = uiState.driverLoginErrorMessage,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    viewModel.verifyAndLoginDriver()
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("driver_verify_submit_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Verify & Open Driver Dashboard", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))

            // Quick Demo Helper
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Registered Fleet Drivers for instant access:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• 9826011111 (Mukesh Sharma - MG Windsor EV)\n• 9826022222 (Suresh Patel - Ertiga 6-Seater)\n• 9826033333 (Kailash Verma - Swift Dzire)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
