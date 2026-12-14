package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CabTrip
import com.example.ui.theme.*
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun CharterBookingScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    trip: CabTrip,
    modifier: Modifier = Modifier
) {
    val fare = viewModel.calculateCurrentFareBreakdown()

    var pickupAddress by remember { mutableStateOf(uiState.charterPickupAddress.ifBlank { "Doorstep Pickup, ${trip.fromCity}" }) }
    var dropAddress by remember { mutableStateOf(uiState.charterDropAddress.ifBlank { "Doorstep Drop, ${trip.toCity}" }) }
    var departureTime by remember { mutableStateOf(uiState.charterDepartureTime) }
    var luggageBags by remember { mutableStateOf(uiState.charterLuggageBags) }
    var petFriendly by remember { mutableStateOf(uiState.charterPetFriendly) }
    var selectedVehicle by remember { mutableStateOf(uiState.selectedCharterVehicleModel) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg)
    ) {
        // Top Header
        Surface(color = LunoraNavyDark, tonalElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.closeTripBooking() },
                    modifier = Modifier.testTag("back_from_charter")
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Full 6-Seater Cab Charter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${trip.fromCity} → ${trip.toCity} (Private Hire)", style = MaterialTheme.typography.labelSmall, color = LunoraGold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!uiState.bookingErrorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = Color(0xFFFFF7ED),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("charter_booking_conflict_banner")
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

            // Charter Info Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = LunoraNavyCard),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(LunoraGold),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Exclusive Private 6-Seater", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("No co-passengers. Doorstep pickup anywhere in ${trip.fromCity} & direct drop in ${trip.toCity}.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
            }

            // Doorstep Pickup & Drop Address
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Doorstep Locations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        OutlinedTextField(
                            value = pickupAddress,
                            onValueChange = {
                                pickupAddress = it
                                viewModel.updateCharterDetails(it, dropAddress, departureTime, luggageBags, petFriendly, selectedVehicle)
                            },
                            label = { Text("Exact Pickup Address in ${trip.fromCity}") },
                            leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, tint = LunoraEmerald) },
                            modifier = Modifier.fillMaxWidth().testTag("charter_pickup_input")
                        )

                        OutlinedTextField(
                            value = dropAddress,
                            onValueChange = {
                                dropAddress = it
                                viewModel.updateCharterDetails(pickupAddress, it, departureTime, luggageBags, petFriendly, selectedVehicle)
                            },
                            label = { Text("Exact Drop Address in ${trip.toCity}") },
                            leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = LunoraGoldDark) },
                            modifier = Modifier.fillMaxWidth().testTag("charter_drop_input")
                        )
                    }
                }
            }

            // Fixed Vehicle Selection (Locked from Outside Choice)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fixed_charter_car_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LunoraEmerald.copy(alpha = 0.15f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = LunoraEmerald, modifier = Modifier.size(26.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = trip.vehicle.modelName,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LunoraNavyDark
                                )
                                Surface(
                                    color = LunoraNavyDark,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "✓ FIXED VEHICLE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraGold,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Dedicated private hire • ${trip.vehicle.plateNumber} • Full vehicle charter locked",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )
                        }
                    }
                }
            }

            // Travel Customizations
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Charter Preferences", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        // Departure Time
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Departure Time", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Driver arrives 15 mins prior", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("07:00 AM", "09:30 AM", "01:00 PM", "05:00 PM").forEach { t ->
                                    FilterChip(
                                        selected = departureTime == t,
                                        onClick = {
                                            departureTime = t
                                            viewModel.updateCharterDetails(pickupAddress, dropAddress, t, luggageBags, petFriendly, selectedVehicle)
                                        },
                                        label = { Text(t, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = LunoraBorder)

                        // Luggage Bags Counter
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Large Luggage Bags", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Full 300L+ Boot capacity", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = {
                                        if (luggageBags > 1) {
                                            luggageBags--
                                            viewModel.updateCharterDetails(pickupAddress, dropAddress, departureTime, luggageBags, petFriendly, selectedVehicle)
                                        }
                                    },
                                    modifier = Modifier.size(48.dp).border(1.dp, LunoraBorder, CircleShape)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease luggage bags", modifier = Modifier.size(18.dp))
                                }
                                Text("$luggageBags Bags", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                IconButton(
                                    onClick = {
                                        if (luggageBags < 6) {
                                            luggageBags++
                                            viewModel.updateCharterDetails(pickupAddress, dropAddress, departureTime, luggageBags, petFriendly, selectedVehicle)
                                        }
                                    },
                                    modifier = Modifier.size(48.dp).border(1.dp, LunoraBorder, CircleShape)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase luggage bags", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        HorizontalDivider(color = LunoraBorder)

                        // Pet Friendly Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Pet Friendly Ride", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Bring cats/dogs with protective mat", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                            }
                            Switch(
                                checked = petFriendly,
                                onCheckedChange = {
                                    petFriendly = it
                                    viewModel.updateCharterDetails(pickupAddress, dropAddress, departureTime, luggageBags, it, selectedVehicle)
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = LunoraNavyDark, checkedTrackColor = LunoraGold)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Proceed Bar
        Surface(
            color = Color.White,
            tonalElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Total Full Charter Fare", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("₹${fare.totalPayable}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("(All 6 Seats)", style = MaterialTheme.typography.labelSmall, color = LunoraEmerald, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = { viewModel.openPaymentSheet() },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("charter_proceed_to_payment")
                ) {
                    Text("Review & Pay", fontWeight = FontWeight.Bold, color = LunoraGold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
