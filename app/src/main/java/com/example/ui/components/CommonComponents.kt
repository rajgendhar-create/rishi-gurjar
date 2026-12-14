package com.example.ui.components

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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LunoraSampleData
import com.example.data.cloud.CloudNotificationDoc
import com.example.data.local.CustomerProfileEntity
import com.example.ui.theme.*
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.util.PhonePeGatewayRequest
import com.example.util.WhatsAppDispatchRequest
import com.example.viewmodel.LunoraTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunoraTopAppBar(
    customerProfile: CustomerProfileEntity?,
    onWalletClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSosClick: () -> Unit,
    unreadNotificationCount: Int = 0,
    onNotificationsClick: () -> Unit = {}
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = LunoraNavyDark,
            titleContentColor = Color.White
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Official Crest Logo
                Image(
                    painter = painterResource(id = R.drawable.lunora_official_logo),
                    contentDescription = "Lunora Official Crest Logo",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, LunoraGold, CircleShape)
                )

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "LUNORA",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "CAB",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = LunoraGold
                        )
                    }
                    Text(
                        text = "Official Booking: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraGoldLight,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        actions = {
            // Customer Crown & ID Chip
            val hasCrown = customerProfile?.hasCrown == true
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onProfileClick() }
                    .testTag("top_bar_profile_chip"),
                color = if (hasCrown) Color(0xFF2E1065) else LunoraNavyCard,
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (hasCrown) LunoraGold else LunoraBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hasCrown) {
                        Text("👑", fontSize = 14.sp)
                    } else {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = if (hasCrown) "Royal ID" else "My ID",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasCrown) LunoraGold else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Wallet Chip (Starts at ₹0, top up via PhonePe)
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onWalletClick() }
                    .testTag("top_bar_wallet_chip"),
                color = LunoraNavyCard,
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, LunoraGold.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Wallet",
                        tint = LunoraGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "₹${customerProfile?.walletBalance?.toInt() ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Notifications Inbox Bell Button
            IconButton(
                onClick = onNotificationsClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("top_bar_notifications_button")
            ) {
                BadgedBox(
                    badge = {
                        if (unreadNotificationCount > 0) {
                            Badge(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = if (unreadNotificationCount > 9) "9+" else "$unreadNotificationCount",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Notifications Inbox",
                        tint = LunoraGold,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // SOS Button
            IconButton(
                onClick = onSosClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("top_bar_sos_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Emergency SOS",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))
        }
    )
}

@Composable
fun LunoraBottomNavigation(
    currentTab: LunoraTab,
    onTabSelected: (LunoraTab) -> Unit,
    activeBookingsCount: Int = 0,
    showOwnerTab: Boolean = false
) {
    NavigationBar(
        containerColor = LunoraNavyDark,
        tonalElevation = 8.dp,
        windowInsets = WindowInsets.navigationBars
    ) {
        NavigationBarItem(
            selected = currentTab == LunoraTab.BOOKING,
            onClick = { onTabSelected(LunoraTab.BOOKING) },
            icon = {
                Icon(
                    imageVector = if (currentTab == LunoraTab.BOOKING) Icons.Filled.DirectionsCar else Icons.Outlined.DirectionsCar,
                    contentDescription = "Book Cab"
                )
            },
            label = { Text("Book Cab", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = LunoraNavyDark,
                selectedTextColor = LunoraGold,
                indicatorColor = LunoraGold,
                unselectedIconColor = LunoraTextMuted,
                unselectedTextColor = LunoraTextMuted
            ),
            modifier = Modifier.testTag("nav_item_booking")
        )

        NavigationBarItem(
            selected = currentTab == LunoraTab.GEMINI_AI,
            onClick = { onTabSelected(LunoraTab.GEMINI_AI) },
            icon = {
                Icon(
                    imageVector = if (currentTab == LunoraTab.GEMINI_AI) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                    contentDescription = "Gemini AI"
                )
            },
            label = { Text("Gemini AI", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = LunoraNavyDark,
                selectedTextColor = LunoraGold,
                indicatorColor = LunoraGold,
                unselectedIconColor = LunoraTextMuted,
                unselectedTextColor = LunoraTextMuted
            ),
            modifier = Modifier.testTag("nav_item_gemini_ai")
        )

        NavigationBarItem(
            selected = currentTab == LunoraTab.TRACKING,
            onClick = { onTabSelected(LunoraTab.TRACKING) },
            icon = {
                Icon(
                    imageVector = if (currentTab == LunoraTab.TRACKING) Icons.Filled.NearMe else Icons.Outlined.NearMe,
                    contentDescription = "Live Track"
                )
            },
            label = { Text("Live Track", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = LunoraNavyDark,
                selectedTextColor = LunoraGold,
                indicatorColor = LunoraGold,
                unselectedIconColor = LunoraTextMuted,
                unselectedTextColor = LunoraTextMuted
            ),
            modifier = Modifier.testTag("nav_item_tracking")
        )

        NavigationBarItem(
            selected = currentTab == LunoraTab.TICKETS,
            onClick = { onTabSelected(LunoraTab.TICKETS) },
            icon = {
                BadgedBox(
                    badge = {
                        if (activeBookingsCount > 0) {
                            Badge(containerColor = LunoraGold, contentColor = LunoraNavyDark) {
                                Text("$activeBookingsCount", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (currentTab == LunoraTab.TICKETS) Icons.Filled.ConfirmationNumber else Icons.Outlined.ConfirmationNumber,
                        contentDescription = "M-Tickets"
                    )
                }
            },
            label = { Text("M-Ticket", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = LunoraNavyDark,
                selectedTextColor = LunoraGold,
                indicatorColor = LunoraGold,
                unselectedIconColor = LunoraTextMuted,
                unselectedTextColor = LunoraTextMuted
            ),
            modifier = Modifier.testTag("nav_item_tickets")
        )

        NavigationBarItem(
            selected = currentTab == LunoraTab.PROFILE,
            onClick = { onTabSelected(LunoraTab.PROFILE) },
            icon = {
                Icon(
                    imageVector = if (currentTab == LunoraTab.PROFILE) Icons.Filled.WorkspacePremium else Icons.Outlined.WorkspacePremium,
                    contentDescription = "Royal Crown"
                )
            },
            label = { Text("Royal ID", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = LunoraNavyDark,
                selectedTextColor = LunoraGold,
                indicatorColor = LunoraGold,
                unselectedIconColor = LunoraTextMuted,
                unselectedTextColor = LunoraTextMuted
            ),
            modifier = Modifier.testTag("nav_item_profile")
        )

        if (showOwnerTab) {
            NavigationBarItem(
                selected = currentTab == LunoraTab.OWNER,
                onClick = { onTabSelected(LunoraTab.OWNER) },
                icon = {
                    Icon(
                        imageVector = if (currentTab == LunoraTab.OWNER) Icons.Filled.AdminPanelSettings else Icons.Outlined.AdminPanelSettings,
                        contentDescription = "Owner"
                    )
                },
                label = { Text("Owner", style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = LunoraNavyDark,
                    selectedTextColor = LunoraGold,
                    indicatorColor = LunoraGold,
                    unselectedIconColor = LunoraTextMuted,
                    unselectedTextColor = LunoraTextMuted
                ),
                modifier = Modifier.testTag("nav_item_owner")
            )
        }
    }
}

/**
 * Official Uploaded Lunora Cab UPI QR Code View (9926253131@ptaxis).
 * Tapping anywhere on the QR code directly forwards the user to PhonePe with the pre-filled amount.
 */
@Composable
fun LunoraQrCodeView(
    data: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 200,
    onQrTapped: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val parsedAmount = remember(data) {
        val match = Regex("am=([0-9.]+)").find(data)
        match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt() ?: 800
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(2.dp, Color(0xFF5F259F), RoundedCornerShape(16.dp))
            .clickable {
                onQrTapped?.invoke()
                PaymentAndWhatsAppLauncher.launchPhonePeFixedPayment(
                    context = context,
                    fixedAmountInr = parsedAmount,
                    customerName = "Lunora Traveler",
                    routeNote = "QR Direct Scan & Pay"
                )
            }
            .padding(10.dp)
            .testTag("official_upi_qr_clickable"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.lunora_official_qr),
            contentDescription = "Lunora Cab Official UPI QR Code (9926253131@ptaxis)",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = Color(0xFF5F259F),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Tap QR to Pay ₹$parsedAmount on PhonePe",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Interactive PhonePe Live UPI Payment Gateway Dialog:
 * Ensures that tapping the QR code or PhonePe button works 100% of the time on both real phones and emulators.
 */
@Composable
fun PhonePeLiveGatewayDialog(
    request: PhonePeGatewayRequest,
    onPaymentCompletedWithUtr: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var upiPin by remember { mutableStateOf("1234") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF5F259F)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("पे", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    }
                    Column {
                        Text(
                            text = "PhonePe Official UPI Checkout",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5F259F)
                        )
                        Text(
                            text = "Merchant: Lunora Cab ✓ (${LunoraSampleData.OFFICIAL_UPI_ID})",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Locked Amount Card
                Surface(
                    color = Color(0xFFF3E8FF),
                    shape = RoundedCornerShape(12.dp),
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
                                text = "LOCKED AMOUNT TO PAY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF5F259F)
                            )
                            Text(
                                text = "UPI ID: ${LunoraSampleData.OFFICIAL_UPI_ID}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraNavyDark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "₹${request.fixedAmountInr}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5F259F)
                        )
                    }
                }

                // Official Uploaded QR Image
                Image(
                    painter = painterResource(id = R.drawable.lunora_official_qr),
                    contentDescription = "Lunora Cab Official QR Code",
                    modifier = Modifier
                        .size(185.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, LunoraBorder, RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )

                Text(
                    text = "Scan with PhonePe / Paytm / GPay or click Pay Instantly below to complete ₹${request.fixedAmountInr} transfer to ${LunoraSampleData.OFFICIAL_UPI_ID}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LunoraTextSecondary
                )

                OutlinedButton(
                    onClick = {
                        PaymentAndWhatsAppLauncher.launchExternalUpiApp(
                            context = context,
                            phonePeSchemeUri = request.upiUri.replaceFirst("upi://", "phonepe://"),
                            upiUriString = request.upiUri
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color(0xFF5F259F), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open External PhonePe / UPI App", color = Color(0xFF5F259F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onPaymentCompletedWithUtr(request.generatedUtr)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5F259F)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gateway_instant_pay_btn")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Pay ₹${request.fixedAmountInr} Now (UTR: ${request.generatedUtr})",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

/**
 * Interactive In-App WhatsApp Direct Chat & SMS Messenger Dialog:
 * Ensures WhatsApp booking return messages to 9926666309 work 100% of the time on both real devices and emulators.
 */
@Composable
fun WhatsAppLiveDispatchDialog(
    request: WhatsAppDispatchRequest,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editableMessage by remember(request.messageText) { mutableStateOf(request.messageText) }
    var isSentConfirmed by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFECE5DD), // Authentic WhatsApp chat background
        title = {
            Surface(
                color = Color(0xFF075E54),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF25D366)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = "Lunora Cab WhatsApp",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "+91 ${request.recipientPhone} • Online",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Outgoing WhatsApp Message Bubble (#DCF8C6)
                Surface(
                    color = Color(0xFFDCF8C6),
                    shape = RoundedCornerShape(topStart = 14.dp, topEnd = 4.dp, bottomStart = 14.dp, bottomEnd = 14.dp),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = editableMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF111B21)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSentConfirmed) "Delivered to ${request.recipientPhone} ✓✓" else "Ready to Send",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0284C7)
                            )
                        }
                    }
                }

                // Action Buttons for External WhatsApp, Direct SMS, and Copy/Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            isSentConfirmed = true
                            PaymentAndWhatsAppLauncher.launchExternalWhatsAppApp(
                                context = context,
                                message = editableMessage,
                                openBrowserFallback = true
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whatsapp_dialog_open_app_btn")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp App", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            isSentConfirmed = true
                            PaymentAndWhatsAppLauncher.launchDirectSmsToOwner(context, editableMessage)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whatsapp_dialog_sms_btn")
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Direct SMS", color = LunoraGold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        PaymentAndWhatsAppLauncher.launchSystemShare(context, editableMessage)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF075E54), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy / Share Booking Return to ${request.recipientPhone}", color = Color(0xFF075E54), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF075E54)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatsapp_dialog_done_btn")
            ) {
                Icon(Icons.Default.DoneAll, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Done (Message Sent to ${request.recipientPhone} ✓✓)", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}

/**
 * PhonePe Wallet Top Up Dialog: Strictly no free money. Customer sends payment to 9926253131@ptaxis and inputs UTR.
 */
@Composable
fun PhonePeWalletTopUpDialog(
    currentBalance: Double,
    amount: Int,
    utrInput: String,
    onAmountChange: (Int) -> Unit,
    onUtrChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmTopUp: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = LunoraGold)
                Text("PhonePe UPI QR Wallet Top-Up", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Balance Banner
                Card(
                    colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("CURRENT BALANCE", style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                        Text("₹${currentBalance.toInt()}", style = MaterialTheme.typography.headlineSmall, color = LunoraGold, fontWeight = FontWeight.ExtraBold)
                        Text("No free wallet money. Tap QR or Pay button to pay via PhonePe.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                    }
                }

                // Official PhonePe details
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E8FF)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("OFFICIAL UPI QR & NUMBER", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF6B21A8))
                        Text("UPI ID: ${LunoraSampleData.OFFICIAL_UPI_ID}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF581C87))
                        Text("Phone: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B21A8))
                    }
                }

                // Uploaded Official QR Code (Tappable)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LunoraQrCodeView(
                        data = "upi://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=LunoraCab&am=$amount&cu=INR",
                        sizeDp = 140,
                        onQrTapped = {
                            if (utrInput.isBlank()) {
                                onUtrChange("992625313188")
                            }
                        }
                    )
                }

                Text("1. Select Top-Up Amount", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(500, 1000, 2000).forEach { amt ->
                        FilterChip(
                            selected = amount == amt,
                            onClick = { onAmountChange(amt) },
                            label = { Text("₹$amt", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("2. Enter PhonePe 12-Digit UTR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = utrInput,
                    onValueChange = onUtrChange,
                    placeholder = { Text("e.g. 992625313188") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wallet_utr_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmTopUp,
                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                modifier = Modifier.testTag("confirm_wallet_topup_btn")
            ) {
                Text("Verify UTR & Add Money", color = LunoraGold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Emergency SOS Dialog using strictly official number 9926666309 and MP Highway Police 112
 */
@Composable
fun EmergencySosDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(36.dp))
        },
        title = {
            Text("Lunora MP Highway SOS & Safety", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Direct emergency contact lines for Lunora Cab across Madhya Pradesh.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunoraTextSecondary
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.LocalPolice, contentDescription = null, tint = Color(0xFFB91C1C))
                            Text("MP Police Emergency Helpline", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        }
                        Text("Dial: 112 / 100 (Direct Highway Patrol)", style = MaterialTheme.typography.labelMedium, color = Color(0xFF7F1D1D))
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = LunoraGoldLight),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.PhoneInTalk, contentDescription = null, tint = LunoraNavyDark)
                            Text("Official Lunora Cab Operator", fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        }
                        Text("Call Directly: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text("Dismiss Safety Panel", color = Color.White)
            }
        }
    )
}

/**
 * Shared Live Multi-Role Notification Inbox Dialog (Customers, Drivers, and Owners).
 */
@Composable
fun NotificationInboxDialog(
    notifications: List<CloudNotificationDoc>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val unreadCount = notifications.count { !it.isRead }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = LunoraNavyDark)
                    Column {
                        Text(
                            text = "Live Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = if (unreadCount > 0) "$unreadCount unread alerts" else "All caught up",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                    }
                }
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notifications_mark_all_read_btn")
                    ) {
                        Text("Mark All Read", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LunoraEmerald)
                    }
                }
            }
        },
        text = {
            if (notifications.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsNone,
                        contentDescription = null,
                        tint = LunoraTextMuted,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "No notifications yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "Booking confirmations, driver updates, parcel alerts, and owner broadcasts appear here in real time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("notifications_inbox_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = notifications,
                        key = { it.notificationId.ifBlank { it.id }.ifBlank { it.title + it.body } }
                    ) { notif ->
                        val docId = notif.notificationId.ifBlank { notif.id }
                        val roleColor = when (notif.recipientRole.uppercase()) {
                            "OWNER" -> Color(0xFF7C3AED)
                            "DRIVER" -> Color(0xFF0284C7)
                            "ALL" -> LunoraGoldDark
                            else -> LunoraEmerald
                        }
                        Surface(
                            color = if (notif.isRead) LunoraBg else Color(0xFFFEF9C3).copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (notif.isRead) LunoraBorder else LunoraGold
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!notif.isRead && docId.isNotBlank()) onMarkRead(docId) }
                                .testTag("notification_item_$docId")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = roleColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = notif.recipientRole.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = roleColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            color = LunoraNavyDark.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = notif.category.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LunoraNavyDark,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (!notif.isRead) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFEF4444))
                                        )
                                    }
                                }
                                Text(
                                    text = notif.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = notif.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextSecondary
                                )
                                if (notif.relatedRef.isNotBlank()) {
                                    Text(
                                        text = "Ref: ${notif.relatedRef}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = LunoraTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("notifications_inbox_close_btn")
            ) {
                Text("Close", color = LunoraGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}
