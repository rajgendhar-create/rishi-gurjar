package com.example.ui.screens

import androidx.compose.animation.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LunoraSampleData
import com.example.model.ParcelBooking
import com.example.model.ParcelStatus
import com.example.ui.components.LunoraQrCodeView
import com.example.ui.theme.*
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun ParcelScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val parcels by viewModel.parcels.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf("SEND") } // "SEND" or "TRACK"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Express Parcel Banner Header
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = LunoraGold, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "SAME-DAY CAB TRUNK COURIER",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Icon(Icons.Default.LocalShipping, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(24.dp))
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Lunora MP Express Parcel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Same-day city-to-city parcel delivery utilizing high-frequency 6-seater cab luggage trunks across Madhya Pradesh.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))

                    Spacer(modifier = Modifier.height(14.dp))

                    // Mode Selector (Send vs Track)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LunoraNavyCard)
                            .padding(4.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = "SEND" }
                                .testTag("parcel_tab_send"),
                            color = if (selectedTab == "SEND") LunoraGold else Color.Transparent
                        ) {
                            Text(
                                text = "Send Parcel",
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTab == "SEND") LunoraNavyDark else Color.White,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = "TRACK" }
                                .testTag("parcel_tab_track"),
                            color = if (selectedTab == "TRACK") LunoraGold else Color.Transparent
                        ) {
                            Text(
                                text = "Active Shipments (${parcels.size})",
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTab == "TRACK") LunoraNavyDark else Color.White,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        if (selectedTab == "SEND") {
            // Sender Details
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("1. Sender Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.parcelSenderName,
                                onValueChange = { viewModel.updateParcelForm(senderName = it) },
                                label = { Text("Sender Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("parcel_sender_name")
                            )
                            OutlinedTextField(
                                value = uiState.parcelSenderPhone,
                                onValueChange = { viewModel.updateParcelForm(senderPhone = it) },
                                label = { Text("Mobile") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.parcelFromCity,
                                onValueChange = { viewModel.updateParcelForm(fromCity = it) },
                                label = { Text("Origin City in MP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = uiState.parcelPickupAddress,
                                onValueChange = { viewModel.updateParcelForm(pickupAddr = it) },
                                label = { Text("Pickup Address") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Receiver Details
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("2. Receiver Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.parcelReceiverName,
                                onValueChange = { viewModel.updateParcelForm(receiverName = it) },
                                label = { Text("Receiver Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("parcel_receiver_name")
                            )
                            OutlinedTextField(
                                value = uiState.parcelReceiverPhone,
                                onValueChange = { viewModel.updateParcelForm(receiverPhone = it) },
                                label = { Text("Mobile") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.parcelToCity,
                                onValueChange = { viewModel.updateParcelForm(toCity = it) },
                                label = { Text("Destination City in MP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = uiState.parcelDeliveryAddress,
                                onValueChange = { viewModel.updateParcelForm(deliveryAddr = it) },
                                label = { Text("Delivery Address") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Parcel Category & Weight Selection
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("3. Category & Package Weight", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        Text("Select Category", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Delicacies/Namkeen", "Documents", "Medicines", "Electronics").forEach { cat ->
                                FilterChip(
                                    selected = uiState.parcelCategory.contains(cat),
                                    onClick = { viewModel.updateParcelForm(category = cat) },
                                    label = { Text(cat, fontSize = 11.sp) }
                                )
                            }
                        }

                        Divider(color = LunoraBorder)

                        Text("Weight Bracket", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "Up to 2 kg" to "₹149",
                                "2 - 5 kg" to "₹249",
                                "5 - 15 kg" to "₹399",
                                "15 - 30 kg" to "₹649"
                            ).forEach { (w, p) ->
                                val isSelected = uiState.parcelWeight == w
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) LunoraGold else LunoraBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { viewModel.updateParcelForm(weight = w) },
                                    color = if (isSelected) LunoraGoldLight else LunoraBg
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(w, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(p, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                                    }
                                }
                            }
                        }

                        Divider(color = LunoraBorder)

                        // Rush Delivery Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Express Same-Day Dispatch (+₹60)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text("Loaded onto the very next departing 6-seater cab", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                            }
                            Switch(
                                checked = uiState.isRushDelivery,
                                onCheckedChange = { viewModel.updateParcelForm(rush = it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = LunoraNavyDark, checkedTrackColor = LunoraGold)
                            )
                        }
                    }
                }
            }

            // Fare & Book Parcel Button
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Courier Rate", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                                Text("₹${viewModel.calculateParcelFare()}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                            }

                            Button(
                                onClick = {
                                    viewModel.submitParcelBooking()
                                    selectedTab = "TRACK"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("book_parcel_button")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Book Express Courier", fontWeight = FontWeight.Bold, color = LunoraGold)
                            }
                        }
                    }
                }
            }
        } else {
            // Track Active Parcels
            items(parcels) { parcel ->
                ParcelCard(parcel = parcel)
            }
        }
    }

    // Parcel Success Dialog
    if (uiState.showParcelSuccessDialog && uiState.latestBookedParcel != null) {
        val parcel = uiState.latestBookedParcel
        AlertDialog(
            onDismissRequest = { viewModel.dismissParcelSuccess() },
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LunoraEmerald, modifier = Modifier.size(42.dp)) },
            title = { Text("Parcel Booked Successfully!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Waybill: ${parcel.waybillNumber}", fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                    Text("Assigned Cab: ${parcel.assignedCabPlate}", style = MaterialTheme.typography.bodyMedium)
                    Text("Pickup OTP: ${parcel.pickupOtp} • Delivery OTP: ${parcel.deliveryOtp}", fontWeight = FontWeight.Bold, color = LunoraGoldDark)
                    Text("The cab driver will collect the parcel from ${parcel.fromCity} and deliver to ${parcel.toCity}.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissParcelSuccess() },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark)
                ) {
                    Text("View Tracking Timeline", color = LunoraGold)
                }
            }
        )
    }
}

@Composable
fun ParcelCard(parcel: ParcelBooking) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth().testTag("parcel_card_${parcel.waybillNumber}")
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
                        Icon(Icons.Default.LocalShipping, contentDescription = null, tint = LunoraGold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("WAYBILL", style = MaterialTheme.typography.labelSmall, color = LunoraGold, fontWeight = FontWeight.Bold)
                            Text(parcel.waybillNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Surface(
                        color = LunoraEmeraldLight,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = parcel.status.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Body
            Column(modifier = Modifier.padding(16.dp)) {
                // Route
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(parcel.fromCity, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        Text(parcel.senderName, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
                    }
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(20.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(parcel.toCity, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        Text(parcel.receiverName, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // OTPs & Assigned Cab Plate
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = LunoraBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("PICKUP OTP", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                            Text(parcel.pickupOtp, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        }
                    }

                    Surface(
                        color = LunoraBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("DELIVERY OTP", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                            Text(parcel.deliveryOtp, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = LunoraGoldDark)
                        }
                    }

                    Surface(
                        color = LunoraBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("ASSIGNED CAB", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                            Text(parcel.assignedCabPlate, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        }
                    }
                }

                Divider(modifier = Modifier.padding(vertical = 12.dp), color = LunoraBorder)

                // Timeline
                Text("Delivery Status Timeline", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                Spacer(modifier = Modifier.height(8.dp))

                parcel.timeline.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (step.isCompleted) LunoraEmerald else if (step.isCurrent) LunoraGold else LunoraBorder),
                            contentAlignment = Alignment.Center
                        ) {
                            if (step.isCompleted) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(step.title, style = MaterialTheme.typography.bodySmall, fontWeight = if (step.isCurrent) FontWeight.Bold else FontWeight.Normal)
                            Text("${step.location} • ${step.time}", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                        }
                    }
                }
            }
        }
    }
}
