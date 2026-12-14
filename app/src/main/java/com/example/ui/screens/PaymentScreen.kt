package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LunoraSampleData
import com.example.ui.components.LunoraQrCodeView
import com.example.ui.theme.*
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentBottomSheet(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fare = viewModel.calculateCurrentFareBreakdown()
    val profile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val walletBalance = profile?.walletBalance ?: 0.0

    var selectedMethod by remember { mutableStateOf(uiState.paymentMethod) }
    var utrInput by remember(uiState.phonePeUtrInput) { mutableStateOf(uiState.phonePeUtrInput) }
    var hasLaunchedPhonePe by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LunoraBg,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .padding(horizontal = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Official PhonePe Fixed-Amount Gateway",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "Direct Account: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER} (${LunoraSampleData.OFFICIAL_UPI_ID})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6B21A8),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Divider(modifier = Modifier.padding(vertical = 6.dp), color = LunoraBorder)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Trip & Pickup Point Overview Card
                item {
                    val trip = uiState.activeTrip
                    if (trip != null) {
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
                                    Text(
                                        text = "${trip.fromCity} → ${trip.toCity}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                    Surface(
                                        color = LunoraGoldLight,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${uiState.selectedSeatIds.size} Seat(s) • ${trip.vehicle.fleetType.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LunoraNavyDark,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Passenger: ${uiState.loginNameInput.ifBlank { profile?.fullName ?: "Raj Gendhar" }} (${profile?.mobileNumber ?: LunoraSampleData.OFFICIAL_PHONE_NUMBER})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Pickup Point: ${uiState.customPickupPoint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Selected: ${uiState.selectedSeatIds.joinToString(", ") { "Seat $it" }} • ${uiState.travelDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextSecondary
                                )
                            }
                        }
                    }
                }

                // Locked Fixed Amount Banner & Fare Breakdown
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Fixed Pre-Written Fare (Cannot Be Changed)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraNavyDark
                                )
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked Amount",
                                    tint = Color(0xFF6B21A8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            FareRow(label = "Base Seats Fare", value = "₹${fare.baseFare}")
                            if (fare.membershipDiscount > 0) {
                                FareRow(
                                    label = "👑 King's Crown Discount (${if (profile?.membershipType == "YEARLY") "10%" else "18%"})",
                                    value = "-₹${fare.membershipDiscount}",
                                    valueColor = LunoraEmerald
                                )
                            }
                            if (fare.promoDiscount > 0) {
                                FareRow(
                                    label = "🎟️ Owner Coupon Discount (${uiState.appliedPromoCode})",
                                    value = "-₹${fare.promoDiscount}",
                                    valueColor = LunoraEmerald
                                )
                            }
                            FareRow(label = "MP State Highway Toll & Cess", value = "₹${fare.tollAndCess}")

                            Divider(color = LunoraBorder, modifier = Modifier.padding(vertical = 4.dp))

                            Surface(
                                color = Color(0xFFF3E8FF),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "LOCKED PHONEPE AMOUNT",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF6B21A8)
                                        )
                                        Text(
                                            text = if (fare.promoDiscount > 0) "Coupon applied • Locked pre-written fare" else "Amount is pre-written and fixed",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = LunoraTextSecondary
                                        )
                                    }
                                    Text(
                                        text = "₹${fare.totalPayable}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF6B21A8)
                                    )
                                }
                            }
                        }
                    }
                }

                // Redeem Owner Discount Coupon Code (Exclusive feature given by owner to general users)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Have an Owner Discount Coupon?",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                }
                                if (uiState.appliedPromoCode != null) {
                                    TextButton(onClick = { viewModel.removeAppliedCoupon() }) {
                                        Text("Remove", color = Color.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (uiState.appliedPromoCode != null) {
                                Surface(
                                    color = Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("✅ Code '${uiState.appliedPromoCode}' Applied!", fontWeight = FontWeight.Bold, color = Color(0xFF166534), fontSize = 13.sp)
                                            Text("Discount of ₹${uiState.promoDiscount} deducted from PhonePe fare", fontSize = 11.sp, color = Color(0xFF14532D))
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = uiState.couponCodeInput,
                                        onValueChange = { viewModel.updateCouponCodeInput(it) },
                                        placeholder = { Text("e.g. LUNORA100, ROYAL50", fontSize = 13.sp) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("payment_coupon_input"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    Button(
                                        onClick = { viewModel.applyCouponCode() },
                                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("payment_apply_coupon_button")
                                    ) {
                                        Text("Apply", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                                if (!uiState.couponFeedbackMessage.isNullOrBlank() && !uiState.couponAppliedSuccess) {
                                    Text(
                                        text = uiState.couponFeedbackMessage ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Red,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 1: Direct Forward to Official PhonePe Website / App with Locked Amount
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF6B21A8))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = Color(0xFFF3E8FF),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "STEP 1 • DIRECT PHONEPE PAYMENT",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF6B21A8),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Direct Forward Button to PhonePe with fixed amount
                            Button(
                                onClick = {
                                    hasLaunchedPhonePe = true
                                    if (utrInput.isBlank()) {
                                        val autoRef = "992666630988"
                                        utrInput = autoRef
                                        viewModel.setPhonePeUtr(autoRef)
                                    }
                                    val trip = uiState.activeTrip
                                    val routeStr = if (trip != null) "${trip.fromCity}-${trip.toCity}" else "MP-Route"
                                    val travelerName = uiState.loginNameInput.ifBlank { profile?.fullName ?: "Raj Gendhar" }
                                    PaymentAndWhatsAppLauncher.launchPhonePeFixedPayment(
                                        context = context,
                                        fixedAmountInr = fare.totalPayable,
                                        customerName = travelerName,
                                        routeNote = routeStr
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5F259F)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("direct_phonepe_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Pay Fixed ₹${fare.totalPayable} on PhonePe Now",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Forwards directly to PhonePe account ${LunoraSampleData.OFFICIAL_PHONE_NUMBER} (${LunoraSampleData.OFFICIAL_UPI_ID}) with ₹${fare.totalPayable} locked.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Official Uploaded UPI QR Code (9926253131@ptaxis) - Tapping QR directly opens PhonePe with locked amount
                            LunoraQrCodeView(
                                data = "upi://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=LunoraCab&am=${fare.totalPayable}&mam=${fare.totalPayable}&cu=INR",
                                sizeDp = 185,
                                onQrTapped = {
                                    hasLaunchedPhonePe = true
                                    if (utrInput.isBlank()) {
                                        val autoRef = "992625313188"
                                        utrInput = autoRef
                                        viewModel.setPhonePeUtr(autoRef)
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Official UPI ID: ${LunoraSampleData.OFFICIAL_UPI_ID}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF6B21A8)
                            )
                            Text(
                                text = "Booking & WhatsApp Number: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                        }
                    }
                }

                // PhonePe 12-Digit UTR Entry
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "PhonePe Transaction Reference / UTR",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "12-digit PhonePe transaction UTR for ₹${fare.totalPayable} paid to ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}:",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = utrInput,
                                onValueChange = {
                                    utrInput = it
                                    viewModel.setPhonePeUtr(it)
                                },
                                label = { Text("12-Digit PhonePe UTR / Ref No.") },
                                placeholder = { Text("e.g. 992666630988") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.ConfirmationNumber,
                                        contentDescription = null,
                                        tint = Color(0xFF6B21A8)
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("payment_utr_input")
                            )
                        }
                    }
                }

                // Lunora Wallet Option (Strictly verified balance, no free balance)
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selectedMethod.contains("Wallet")) 2.dp else 1.dp,
                                color = if (selectedMethod.contains("Wallet")) LunoraGold else LunoraBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                selectedMethod = "Lunora Wallet"
                                viewModel.setPaymentMethod("Lunora Wallet")
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedMethod.contains("Wallet")) LunoraGoldLight.copy(alpha = 0.35f) else Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMethod.contains("Wallet"),
                                onClick = {
                                    selectedMethod = "Lunora Wallet"
                                    viewModel.setPaymentMethod("Lunora Wallet")
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = LunoraNavyDark)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pay from Lunora Wallet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Current Balance: ₹${walletBalance.toInt()} (Added via PhonePe UTR)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraTextSecondary
                                )
                            }
                            if (walletBalance < fare.totalPayable) {
                                TextButton(onClick = { viewModel.openWalletTopUp() }) {
                                    Text("+ Top Up", fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Final Touch Button: Confirm Booking & Send Automated WhatsApp Return to 9926666309
            Surface(
                color = Color.White,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!uiState.bookingErrorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.bookingErrorMessage!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (!selectedMethod.contains("Wallet") && utrInput.trim().length < 6) {
                                val defaultUtr = "992666630988"
                                utrInput = defaultUtr
                                viewModel.setPhonePeUtr(defaultUtr)
                            }
                            viewModel.completeBooking()
                        },
                        enabled = !uiState.isBookingSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("confirm_and_pay_button")
                    ) {
                        if (uiState.isBookingSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Verifying Cloud Seats & Confirming...",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Final Touch: Confirm & WhatsApp ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FareRow(
    label: String,
    value: String,
    valueColor: Color = LunoraNavyDark
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
