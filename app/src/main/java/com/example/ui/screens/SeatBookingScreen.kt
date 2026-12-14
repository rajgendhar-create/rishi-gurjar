package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LunoraSampleData
import com.example.model.*
import com.example.ui.theme.*
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun SeatBookingScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    trip: CabTrip,
    modifier: Modifier = Modifier
) {
    val selectedSeatIds = uiState.selectedSeatIds
    val fare = viewModel.calculateCurrentFareBreakdown()
    val profile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val fleet = trip.vehicle.fleetType

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg)
    ) {
        // Top Trip Header Bar
        Surface(
            color = LunoraNavyDark,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.closeTripBooking() },
                    modifier = Modifier.testTag("back_from_seat_booking")
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${trip.fromCity} → ${trip.toCity}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${fleet.displayName} • Rate: Seat 1 ₹${fleet.seat1Price}, Others ₹${fleet.otherSeatsPrice}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (profile?.hasCrown == true) {
                    Text("👑", fontSize = 24.sp)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.bookingErrorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = Color(0xFFFFF7ED),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seat_booking_conflict_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uiState.bookingErrorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearBookingError() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss conflict message", tint = Color(0xFF92400E))
                            }
                        }
                    }
                }
            }

            // Vehicle Visual Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = fleet.imageRes),
                            contentDescription = fleet.displayName,
                            modifier = Modifier
                                .size(width = 100.dp, height = 65.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(fleet.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            Text(fleet.description, style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                            Text("Official Phone: ${trip.vehicle.driverPhone}", style = MaterialTheme.typography.labelSmall, color = LunoraEmerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Legend
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        LegendItem(color = LunoraEmerald, label = "Available")
                        LegendItem(color = LunoraGold, label = "Selected")
                        LegendItem(color = LunoraTextMuted, label = "Occupied")
                        LegendItem(color = Color(0xFF6366F1), label = "Seat 1 Special")
                    }
                }
            }

            // Dynamic Cabin Layout (4-Seater for Windsor / Dzire, 6-Seater for Ertiga Altica)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vehicle_cabin_card"),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Windshield / Front Hood
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(36.dp),
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                            color = LunoraNavyDark
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "${fleet.displayName.uppercase()} CABIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Legend
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            LegendItem(color = LunoraEmerald, label = "Free (${trip.availableSeatsCount})")
                            LegendItem(color = LunoraGold, label = "Selected")
                            LegendItem(color = Color(0xFFDC2626), label = "Booked (${trip.seats.size - trip.availableSeatsCount})")
                        }

                        // ROW 1: Seat 1 (Front Passenger) & Driver
                        val currentCustomerMobile = uiState.loginMobileInput.ifBlank { profile?.mobileNumber ?: "" }
                        Row(
                            modifier = Modifier.fillMaxWidth(0.85f),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val seat1 = trip.seats.find { it.id == 1 }
                            if (seat1 != null) {
                                SeatItem(
                                    seat = seat1,
                                    isSelected = selectedSeatIds.contains(1),
                                    currentCustomerMobile = currentCustomerMobile,
                                    onSeatClick = { viewModel.toggleSeat(1) }
                                )
                            }

                            DriverSeatItem(driverName = trip.vehicle.driverName)
                        }

                        Divider(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .padding(vertical = 12.dp),
                            color = LunoraBorder
                        )

                        if (fleet == CarFleetType.ERTIGA_6SEATER) {
                            // 6-SEATER ERTIGA / ALTURAS: ROW 2 Captain chairs + ROW 3 Rear row
                            Row(
                                modifier = Modifier.fillMaxWidth(0.85f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val seat2 = trip.seats.find { it.id == 2 }
                                val seat3 = trip.seats.find { it.id == 3 }

                                if (seat2 != null) {
                                    SeatItem(
                                        seat = seat2,
                                        isSelected = selectedSeatIds.contains(2),
                                        currentCustomerMobile = currentCustomerMobile,
                                        onSeatClick = { viewModel.toggleSeat(2) }
                                    )
                                }

                                Text("Aisle", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)

                                if (seat3 != null) {
                                    SeatItem(
                                        seat = seat3,
                                        isSelected = selectedSeatIds.contains(3),
                                        currentCustomerMobile = currentCustomerMobile,
                                        onSeatClick = { viewModel.toggleSeat(3) }
                                    )
                                }
                            }

                            Divider(
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .padding(vertical = 12.dp),
                                color = LunoraBorder
                            )

                            // ROW 3: Rear 3 seats (4, 5, 6)
                            Row(
                                modifier = Modifier.fillMaxWidth(0.9f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(4, 5, 6).forEach { id ->
                                    val seat = trip.seats.find { it.id == id }
                                    if (seat != null) {
                                        SeatItem(
                                            seat = seat,
                                            isSelected = selectedSeatIds.contains(id),
                                            currentCustomerMobile = currentCustomerMobile,
                                            onSeatClick = { viewModel.toggleSeat(id) }
                                        )
                                    }
                                }
                            }
                        } else {
                            // 4-SEATER (WINDSOR / SWIFT DZIRE): ROW 2 has Seats 2, 3, 4
                            Row(
                                modifier = Modifier.fillMaxWidth(0.9f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(2, 3, 4).forEach { id ->
                                    val seat = trip.seats.find { it.id == id }
                                    if (seat != null) {
                                        SeatItem(
                                            seat = seat,
                                            isSelected = selectedSeatIds.contains(id),
                                            currentCustomerMobile = currentCustomerMobile,
                                            onSeatClick = { viewModel.toggleSeat(id) }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Trunk deck
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(32.dp),
                            shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                            color = LunoraNavyCard
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Luggage, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("LUGGAGE BOOT SPACE", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Passenger Name and Details for Selected Seats
            if (selectedSeatIds.isNotEmpty()) {
                item {
                    Text(
                        text = "Traveler Information (${selectedSeatIds.size} Seat${if (selectedSeatIds.size > 1) "s" else ""})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                }

                items(selectedSeatIds.toList()) { seatId ->
                    val seat = trip.seats.find { it.id == seatId }
                    val defaultName = uiState.loginNameInput.ifBlank { profile?.fullName ?: "Traveler" }
                    val defaultPhone = uiState.loginMobileInput.ifBlank { profile?.mobileNumber ?: "" }
                    val passenger = uiState.passengersMap[seatId] ?: Passenger(
                        name = defaultName,
                        phone = defaultPhone,
                        gender = "Male",
                        seatId = seatId
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = if (seatId == 1) LunoraGold else LunoraNavyDark,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "Seat #$seatId",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (seatId == 1) LunoraNavyDark else Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (seatId == 1) "Seat 1 (Prime Front)" else "Seat $seatId",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "₹${seat?.basePrice ?: 0}",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = passenger.name,
                                onValueChange = { newName ->
                                    viewModel.updatePassenger(seatId, newName, passenger.phone, passenger.gender)
                                },
                                label = { Text("Passenger Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("passenger_name_input_$seatId")
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = passenger.phone,
                                    onValueChange = { newPhone ->
                                        viewModel.updatePassenger(seatId, passenger.name, newPhone, passenger.gender)
                                    },
                                    label = { Text("Contact Phone") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Male", "Female").forEach { g ->
                                        FilterChip(
                                            selected = passenger.gender == g,
                                            onClick = { viewModel.updatePassenger(seatId, passenger.name, passenger.phone, g) },
                                            label = { Text(g, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Action Bar
        Surface(
            color = Color.White,
            tonalElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (selectedSeatIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedSeatIds.size} Seat(s) Selected",
                                style = MaterialTheme.typography.labelMedium,
                                color = LunoraTextSecondary
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "₹${fare.totalPayable}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                if (fare.membershipDiscount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "(-₹${fare.membershipDiscount} 👑)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.openPaymentSheet() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("proceed_to_payment_button")
                        ) {
                            Text("Pay on PhonePe", fontWeight = FontWeight.Bold, color = LunoraGold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Payment, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tap free seats to book (Seat 1: ₹${fleet.seat1Price}, Others: ₹${fleet.otherSeatsPrice})",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraNavyDark,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SeatItem(
    seat: Seat,
    isSelected: Boolean,
    currentCustomerMobile: String,
    onSeatClick: () -> Unit
) {
    val isBooked = seat.status == SeatStatus.BOOKED_MALE || seat.status == SeatStatus.BOOKED_FEMALE
    val isBookedByMe = isBooked && currentCustomerMobile.isNotBlank() && seat.bookedByMobile == currentCustomerMobile

    val containerColor = when {
        isSelected -> LunoraGold
        isBookedByMe -> Color(0xFFDBEAFE)
        isBooked -> Color(0xFFFEE2E2)
        seat.id == 1 -> Color(0xFFFEF3C7)
        else -> Color.White
    }

    val borderColor = when {
        isSelected -> LunoraGoldDark
        isBookedByMe -> Color(0xFF2563EB)
        isBooked -> Color(0xFFDC2626)
        seat.id == 1 -> LunoraGoldDark
        else -> LunoraEmerald
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.testTag("seat_item_${seat.id}")
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(containerColor)
                .border(2.dp, borderColor, RoundedCornerShape(14.dp))
                .clickable { onSeatClick() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isBooked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Booked",
                        tint = if (isBookedByMe) Color(0xFF1D4ED8) else Color(0xFFDC2626),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isBookedByMe) "Booked (You)" else "Booked",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isBookedByMe) Color(0xFF1D4ED8) else Color(0xFFDC2626)
                    )
                } else if (isSelected) {
                    Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = LunoraNavyDark, modifier = Modifier.size(22.dp))
                    Text("Seat ${seat.id}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                } else {
                    Icon(
                        imageVector = Icons.Default.AirlineSeatReclineNormal,
                        contentDescription = "Seat ${seat.id}",
                        tint = if (seat.id == 1) LunoraGoldDark else LunoraEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text("Seat ${seat.id}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Text("₹${seat.basePrice}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = when {
                isBookedByMe -> "Your Seat"
                isBooked -> "Not Allowed"
                seat.id == 1 -> "Front Window"
                else -> "Free Seat"
            },
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = if (isBooked) Color(0xFFDC2626) else LunoraTextMuted
        )
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = LunoraTextMuted
        )
    }
}

@Composable
fun DriverSeatItem(driverName: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFE2E8F0))
                .border(2.dp, Color(0xFF94A3B8), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AirlineSeatReclineExtra,
                    contentDescription = "Driver Seat",
                    tint = LunoraNavyDark,
                    modifier = Modifier.size(20.dp)
                )
                Text("Driver", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                Text("Reserved", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = driverName.take(12),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = LunoraTextMuted
        )
    }
}
