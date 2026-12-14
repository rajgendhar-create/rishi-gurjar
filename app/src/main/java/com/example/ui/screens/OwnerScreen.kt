package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.LunoraSampleData
import com.example.data.local.BookingEntity
import com.example.data.local.CustomerProfileEntity
import com.example.data.local.DiscountCouponEntity
import com.example.data.local.DriverEntity
import com.example.data.local.FleetCarEntity
import com.example.model.CarFleetType
import com.example.ui.theme.*
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun OwnerScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customerProfile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val isOwnerIdentityMatched by viewModel.isOwnerIdentityMatched.collectAsStateWithLifecycle()
    val isAuthorized by viewModel.isCurrentOwnerAuthorized.collectAsStateWithLifecycle()
    val allBookings by viewModel.roomBookings.collectAsStateWithLifecycle()
    val allProfiles by viewModel.allProfiles.collectAsStateWithLifecycle()
    val fleetCars by viewModel.fleetCars.collectAsStateWithLifecycle()
    val fleetDrivers by viewModel.fleetDrivers.collectAsStateWithLifecycle()
    val discountCoupons by viewModel.allDiscountCoupons.collectAsStateWithLifecycle()
    val tripFeedbacks by viewModel.allTripFeedbacks.collectAsStateWithLifecycle()
    val liveStats by viewModel.liveNetworkStats.collectAsStateWithLifecycle()
    val currentTariff by viewModel.pricingTariff.collectAsStateWithLifecycle()
    val activeDestinations by viewModel.activeDestinations.collectAsStateWithLifecycle()
    val analyticsSummary by viewModel.analyticsSummary.collectAsStateWithLifecycle()
    val parcels by viewModel.parcels.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()

    val currentOwnerMobile = customerProfile?.mobileNumber?.ifBlank { uiState.loginMobileInput } ?: uiState.loginMobileInput
    var selectedSubTab by remember { mutableStateOf("ANALYTICS") }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showUtrAuditDialogForBooking by remember { mutableStateOf<BookingEntity?>(null) }
    var showOwnerSwitchDialog by remember { mutableStateOf(false) }
    var showAddCarDialog by remember { mutableStateOf(false) }
    var editingCar by remember { mutableStateOf<FleetCarEntity?>(null) }
    var showAddDriverDialog by remember { mutableStateOf<DriverEntity?>(null) }
    var isAddDriverDialogOpen by remember { mutableStateOf(false) }
    var showAddCouponDialog by remember { mutableStateOf(false) }
    var newCouponCodeInput by remember { mutableStateOf("") }
    var newCouponAmountInput by remember { mutableStateOf("100") }
    var newCouponDescInput by remember { mutableStateOf("₹100 Off on Intercity Cab Booking") }
    var newCityNameInput by remember { mutableStateOf("") }

    // Security Guard: If not an owner identity or PIN not verified yet, show Owner PIN Verification Gate
    if (!isAuthorized) {
        OwnerPinVerificationGate(
            currentMobile = currentOwnerMobile,
            isIdentityMatched = isOwnerIdentityMatched,
            pinInput = uiState.ownerSecurityPinInput,
            onPinChange = { viewModel.updateOwnerSecurityPinInput(it) },
            onVerifyPin = { viewModel.verifyOwnerSecurityPin(uiState.ownerSecurityPinInput) },
            onAuthenticateOwner = { ownerMobile, pin ->
                viewModel.switchOwnerAccount(ownerMobile, pin)
            }
        )
        return
    }

    // 100% REAL DATABASE METRICS (Updated every 1s with zero fake data)
    val totalSavedPeopleCount = allProfiles.size
    val googleSignInPeopleCount = remember(allProfiles) {
        allProfiles.count { it.authMethod.equals("GOOGLE", ignoreCase = true) }
    }
    val phoneSignInPeopleCount = remember(allProfiles) {
        allProfiles.count { !it.authMethod.equals("GOOGLE", ignoreCase = true) }
    }
    val activeYearlyVipCount = remember(allProfiles) {
        allProfiles.count { it.membershipType.equals("YEARLY", ignoreCase = true) }
    }
    val lifetimeRoyalCount = remember(allProfiles) {
        allProfiles.count { it.membershipType.equals("LIFETIME", ignoreCase = true) }
    }
    val bookingRevenue = remember(allBookings) {
        allBookings.filter { it.bookingStatus != "CANCELLED" }.sumOf { it.totalFare }.toInt()
    }
    val membershipRevenue = remember(activeYearlyVipCount, lifetimeRoyalCount) {
        (activeYearlyVipCount * 1000) + (lifetimeRoyalCount * 5000)
    }
    val totalVerifiedRevenue = bookingRevenue + membershipRevenue

    val filteredBookings = remember(allBookings, searchQuery, statusFilter) {
        allBookings.filter { booking ->
            val matchesQuery = searchQuery.isBlank() ||
                booking.pnr.contains(searchQuery, ignoreCase = true) ||
                booking.customerName.contains(searchQuery, ignoreCase = true) ||
                booking.customerMobile.contains(searchQuery) ||
                booking.carModel.contains(searchQuery, ignoreCase = true) ||
                booking.phonePeUtr.contains(searchQuery)

            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                else -> booking.bookingStatus.equals(statusFilter, ignoreCase = true)
            }
            matchesQuery && matchesStatus
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Owner Executive Header Banner with Real Database Metrics
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_header_card"),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = LunoraGold,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "👑 OWNER AUTHORITY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = LunoraEmeraldLight,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "REAL DB SYNC • ${liveStats.lastUpdatedTimeFormatted}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { showOwnerSwitchDialog = true },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LunoraNavyCard)
                                .testTag("owner_switch_account_button")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Owner", tint = LunoraGold, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Lunora Master Operations & Real-Data Terminal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Verified Owner: $currentOwnerMobile • 100% Real DB (1s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraGoldLight,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.forceCloudSync() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("owner_header_force_sync_button")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("⚡ Sync All Devices", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Row 1: Saved Details & Google Sign-In Accounts
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OwnerKpiCard(
                            label = "Saved App Profiles",
                            value = "$totalSavedPeopleCount",
                            subtitle = "People Keeping Details in App",
                            icon = Icons.Default.People,
                            color = LunoraGold,
                            modifier = Modifier.weight(1f).testTag("kpi_saved_profiles")
                        )
                        OwnerKpiCard(
                            label = "Google Sign-Ins",
                            value = "$googleSignInPeopleCount",
                            subtitle = "$phoneSignInPeopleCount Phone ID Sign-Ins",
                            icon = Icons.Default.AccountCircle,
                            color = Color(0xFF60A5FA),
                            modifier = Modifier.weight(1f).testTag("kpi_google_signins")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Row 2: Active Yearly Plan & Lifetime Royal vs Yearly VIP
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OwnerKpiCard(
                            label = "Active Yearly VIP",
                            value = "$activeYearlyVipCount",
                            subtitle = "₹1,000 Yearly Plan Members",
                            icon = Icons.Default.Verified,
                            color = LunoraEmerald,
                            modifier = Modifier.weight(1f).testTag("kpi_yearly_vip")
                        )
                        OwnerKpiCard(
                            label = "Lifetime vs Yearly",
                            value = "$lifetimeRoyalCount Royal / $activeYearlyVipCount VIP",
                            subtitle = "₹5,000 Lifetime • ₹$totalVerifiedRevenue Total Rev",
                            icon = Icons.Default.WorkspacePremium,
                            color = Color(0xFFA78BFA),
                            modifier = Modifier.weight(1f).testTag("kpi_lifetime_vs_yearly")
                        )
                    }
                }
            }
        }

        // APK Version & Multi-Device Update Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF10B981)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("owner_apk_version_update_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFDCFCE7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Android, contentDescription = null, tint = Color(0xFF166534), modifier = Modifier.size(20.dp))
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "APK Release: v2.0.0 (Build 2)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = LunoraEmeraldLight
                                    ) {
                                        Text(
                                            text = "UPDATED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LunoraEmerald,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Ready to install over old APK files on customer & operator devices",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp,
                                    color = LunoraTextSecondary
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.forceCloudSync() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("owner_broadcast_updates_btn")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Push Updates", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "📦 All Updates Included in this Build (Over Old APK):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                            Text("• Customer Live Location: Real-time GPS stream seen by operator with Google Maps tracking", fontSize = 10.sp, color = LunoraTextSecondary)
                            Text("• Hindi Voice Greeting & Theme Song: Plays once with auto-stop and manual mute controls", fontSize = 10.sp, color = LunoraTextSecondary)
                            Text("• Fleet Glitch Fixed: Operator command to add, edit, and clean duplicate cars & drivers", fontSize = 10.sp, color = LunoraTextSecondary)
                            Text("• SQL Database + Firestore Cloud Sync: Seamless local Room SQLite & cloud persistence", fontSize = 10.sp, color = LunoraTextSecondary)
                            Text("• Zero GST: GST locked strictly at ₹0 with PhonePe UPI direct payments", fontSize = 10.sp, color = LunoraTextSecondary)
                        }
                    }
                }
            }
        }

        // Sub-Tab Switcher
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    OwnerSubTabChip(
                        title = "Real Analytics",
                        icon = Icons.Default.Analytics,
                        isSelected = selectedSubTab == "ANALYTICS",
                        onClick = { selectedSubTab = "ANALYTICS" },
                        tag = "owner_subtab_analytics"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Fleet, Seats & Drivers (${fleetCars.size})",
                        icon = Icons.Default.DirectionsCar,
                        isSelected = selectedSubTab == "FLEET_DRIVERS",
                        onClick = { selectedSubTab = "FLEET_DRIVERS" },
                        tag = "owner_subtab_fleet_drivers"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Live GPS Map (${fleetDrivers.count { it.dutyStatus.equals("ON_DUTY", ignoreCase = true) }})",
                        icon = Icons.Default.LocationOn,
                        isSelected = selectedSubTab == "LIVE_MAP",
                        onClick = { selectedSubTab = "LIVE_MAP" },
                        tag = "owner_subtab_live_map"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Pricing & KM Tariff",
                        icon = Icons.Default.CurrencyRupee,
                        isSelected = selectedSubTab == "TARIFF",
                        onClick = { selectedSubTab = "TARIFF" },
                        tag = "owner_subtab_tariff"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Discount Coupons (${discountCoupons.size})",
                        icon = Icons.Default.ConfirmationNumber,
                        isSelected = selectedSubTab == "COUPONS",
                        onClick = { selectedSubTab = "COUPONS" },
                        tag = "owner_subtab_coupons"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Auto Calendar & Clock",
                        icon = Icons.Default.CalendarMonth,
                        isSelected = selectedSubTab == "CALENDAR",
                        onClick = { selectedSubTab = "CALENDAR" },
                        tag = "owner_subtab_calendar"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Bookings (${allBookings.size})",
                        icon = Icons.Default.TableChart,
                        isSelected = selectedSubTab == "ROSTER",
                        onClick = { selectedSubTab = "ROSTER" },
                        tag = "owner_subtab_roster"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Customer IDs (${allProfiles.size})",
                        icon = Icons.Default.Badge,
                        isSelected = selectedSubTab == "CUSTOMERS",
                        onClick = { selectedSubTab = "CUSTOMERS" },
                        tag = "owner_subtab_customers"
                    )
                }
                item {
                    OwnerSubTabChip(
                        title = "Routes & Cities (${activeDestinations.size})",
                        icon = Icons.Default.AltRoute,
                        isSelected = selectedSubTab == "ROUTES",
                        onClick = { selectedSubTab = "ROUTES" },
                        tag = "owner_subtab_routes"
                    )
                }
            }
        }

        when (selectedSubTab) {
            "ANALYTICS" -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_real_analytics_breakdown_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Live Real-Database User & Membership Breakdown",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "Connected directly to Room & Firebase Firestore. Updates every 1 second with zero simulated records.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            OwnerMetricDetailRow(
                                question = "1. How many people keep their details in the app?",
                                answerValue = "$totalSavedPeopleCount People",
                                detailText = "Saved persistently in the customers database table"
                            )
                            OwnerMetricDetailRow(
                                question = "2. How many people log in with their Google accounts?",
                                answerValue = "$googleSignInPeopleCount Google Accounts",
                                detailText = "$phoneSignInPeopleCount people signed in via 10-digit Mobile ID"
                            )
                            OwnerMetricDetailRow(
                                question = "3. How many people have an active Yearly Plan?",
                                answerValue = "$activeYearlyVipCount Active Yearly VIP",
                                detailText = "₹1,000 Yearly VIP plan (10% discount + King's Crown)"
                            )
                            OwnerMetricDetailRow(
                                question = "4. Lifetime Royal vs Yearly VIP Memberships:",
                                answerValue = "$lifetimeRoyalCount Lifetime Royal • $activeYearlyVipCount Yearly VIP",
                                detailText = "₹5,000 Lifetime Royal (18% discount) vs ₹1,000 Yearly VIP (10% discount)"
                            )
                            OwnerMetricDetailRow(
                                question = "5. Total Verified Bookings & Revenue:",
                                answerValue = "${analyticsSummary?.totalBookings ?: allBookings.size.toLong()} Bookings • ₹${analyticsSummary?.totalRevenueInr?.toInt() ?: totalVerifiedRevenue}",
                                detailText = "Booking Fares: ₹$bookingRevenue • Memberships: ₹$membershipRevenue" +
                                    if (analyticsSummary != null) " • Cloud Aggregated" else ""
                            )
                            OwnerMetricDetailRow(
                                question = "6. Cloud Functions Automated Fleet & Parcel Rollup:",
                                answerValue = "${analyticsSummary?.totalParcels ?: parcels.size.toLong()} Parcels • ★${String.format(java.util.Locale.US, "%.1f", analyticsSummary?.averageDriverRating ?: 5.0)} Driver",
                                detailText = "Confirmed: ${analyticsSummary?.confirmedBookings ?: allBookings.count { it.bookingStatus == "CONFIRMED" }} • Completed: ${analyticsSummary?.completedBookings ?: allBookings.count { it.bookingStatus == "COMPLETED" }} • Cancelled: ${analyticsSummary?.cancelledBookings ?: allBookings.count { it.bookingStatus == "CANCELLED" }}"
                            )
                        }
                    }
                }

                // Quick Jump to Fleet & Drivers Management
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Quick Owner Operations",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraGold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        selectedSubTab = "FLEET_DRIVERS"
                                        showAddCarDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LunoraGold),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("quick_owner_add_car_btn")
                                ) {
                                    Icon(Icons.Default.AddCircle, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Fleet Car", color = LunoraNavyDark, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                }

                                Button(
                                    onClick = {
                                        selectedSubTab = "FLEET_DRIVERS"
                                        showAddDriverDialog = null
                                        isAddDriverDialogOpen = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("quick_owner_add_driver_btn")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Driver", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Daily Executive Business Conclusion Gmail Report Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier.fillMaxWidth().testTag("owner_executive_gmail_report_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFFEA4335).copy(alpha = 0.1f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Email, contentDescription = null, tint = Color(0xFFEA4335), modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Daily Business Conclusion Gmail",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LunoraNavyDark
                                        )
                                        Text(
                                            text = "Complete Executive Summary for Both Owners",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LunoraTextSecondary
                                        )
                                    }
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEA4335).copy(alpha = 0.1f)) {
                                    Text(
                                        text = "DAILY REPORT",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFEA4335),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Generates a single comprehensive email concluding the day's gross revenue, estimated P&L net profit, driver telemetry (active on-duty/off-duty with live highway locations), vehicle fleet status, and total application downloads, pre-addressed to both designated owner accounts:",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "📬 Dispatches to Owner Gmails:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "1. raigendhar@gmail.com\n2. rg6792490@gmail.com",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2563EB),
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    viewModel.sendDailyExecutiveGmailReport(context)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA4335)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("send_daily_conclusion_gmail_btn")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Dispatch Executive Conclusion via Gmail", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }

                // Customer Trip Ratings & Feedback Summary Card (Synced with Firestore 'feedback' collection)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_trip_feedback_summary_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                            .background(LunoraGoldLight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Customer Trip Feedback & Ratings (${tripFeedbacks.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LunoraNavyDark
                                        )
                                        Text(
                                            text = "Live Captain & Vehicle Reviews from Firestore 'feedback'",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LunoraTextSecondary
                                        )
                                    }
                                }
                            }

                            if (tripFeedbacks.isEmpty()) {
                                Text(
                                    text = "No customer trip ratings submitted yet. Customers can rate their driver and vehicle from their M-Ticket Dashboard.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextMuted
                                )
                            } else {
                                tripFeedbacks.take(5).forEach { fb ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = LunoraBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${fb.customerName} • PNR: ${fb.bookingPnr}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LunoraNavyDark
                                                )
                                                Text(
                                                    text = "Captain ★${fb.driverRating}/5 • Cab ★${fb.vehicleRating}/5",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = LunoraGoldDark
                                                )
                                            }
                                            Text(
                                                text = "${fb.carModel} • Captain: ${fb.driverName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LunoraTextSecondary
                                            )
                                            if (fb.comment.isNotBlank()) {
                                                Text(
                                                    text = "\"${fb.comment}\"",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = LunoraNavyDark
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-Role Live Notification Broadcast Composer (Owners, Customers, Drivers)
                item {
                    var targetRole by remember { mutableStateOf("ALL") }
                    var broadcastTitle by remember { mutableStateOf("") }
                    var broadcastBody by remember { mutableStateOf("") }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, LunoraGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_notification_broadcast_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                            .background(LunoraNavyDark),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Campaign, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Send Multi-Role Live Notifications",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LunoraNavyDark
                                        )
                                        Text(
                                            text = "Instant alerts synced to Owners, Customers & Drivers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LunoraTextSecondary
                                        )
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("ALL" to "All Roles", "USER" to "Customers", "DRIVER" to "Drivers", "OWNER" to "Owners")) { (roleKey, roleLabel) ->
                                    FilterChip(
                                        selected = targetRole == roleKey,
                                        onClick = { targetRole = roleKey },
                                        label = { Text(roleLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.testTag("owner_broadcast_role_$roleKey")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = broadcastTitle,
                                onValueChange = { broadcastTitle = it },
                                label = { Text("Notification Title") },
                                placeholder = { Text("e.g. Indore–Bhopal Morning Departure Update") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_broadcast_title_input")
                            )

                            OutlinedTextField(
                                value = broadcastBody,
                                onValueChange = { broadcastBody = it },
                                label = { Text("Alert Message") },
                                placeholder = { Text("Enter live alert message for selected audience...") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_broadcast_body_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.openNotificationInbox() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .heightIn(min = 48.dp)
                                        .testTag("owner_open_inbox_btn")
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Inbox ($unreadNotificationsCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                }

                                Button(
                                    enabled = broadcastTitle.isNotBlank() && broadcastBody.isNotBlank(),
                                    onClick = {
                                        viewModel.sendOwnerNotificationBroadcast(
                                            targetRole = targetRole,
                                            title = broadcastTitle,
                                            body = broadcastBody
                                        ) { ok ->
                                            if (ok) {
                                                broadcastTitle = ""
                                                broadcastBody = ""
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .heightIn(min = 48.dp)
                                        .testTag("owner_send_broadcast_btn")
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Broadcast Live", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = LunoraGold)
                                }
                            }
                        }
                    }
                }
            }

            "FLEET_DRIVERS" -> {
                // Header & Add Car / Add Driver Buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fleet Cars, Seat Locks & Driver Locations",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "Changes immediately update the main app for all general customers (${uiState.travelDate})",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAddCarDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("owner_add_car_button")
                            ) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Manage 3-Car Slot", color = LunoraGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }

                            Button(
                                onClick = {
                                    showAddDriverDialog = null
                                    isAddDriverDialogOpen = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("owner_add_driver_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Assign Driver Slot", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        Button(
                            onClick = { viewModel.operatorCleanDuplicateCarsAndDrivers() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("owner_clean_duplicates_button")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("🧹 Enforce Strict 3-Car & 3-Driver Roster", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { viewModel.ownerRestoreOfficialThreeCarRoster() },
                            enabled = !uiState.isRosterRestoring,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.2.dp, LunoraNavyDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("owner_restore_official_roster_button")
                        ) {
                            if (uiState.isRosterRestoring) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LunoraNavyDark)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Restoring Official 3-Vehicle Cloud Roster...", color = LunoraNavyDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.Restore, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore Official 3-Vehicle & 3-Driver Roster (Cloud & Local)", color = LunoraNavyDark, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }

                        if (fleetCars.isEmpty()) {
                            Surface(
                                color = Color(0xFFFFF7ED),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No vehicles in Cloud/Room yet. Startup auto-seeding is disabled to prevent duplicates — tap Restore above to initialize MG Windsor EV, Suzuki Ertiga, and Swift Dzire.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                // Fleet Cars List with Seat Blocking & Slot Availability Toggle
                items(fleetCars, key = { it.carId }) { car ->
                    OwnerFleetCarControlCard(
                        car = car,
                        selectedDateLabel = uiState.travelDate,
                        onToggleSeatBlock = { seatId ->
                            viewModel.ownerToggleSeatBlock(car.carId, seatId)
                        },
                        onToggleCarAvailability = { makeAvailable ->
                            viewModel.ownerToggleCarAvailability(car.carId, uiState.travelDate, makeAvailable)
                        },
                        onUpdateLocationAndTime = { depTime, arrTime, loc ->
                            viewModel.ownerUpdateCarScheduleAndLocation(car.carId, depTime, arrTime, loc)
                        },
                        onEditCar = {
                            editingCar = car
                        },
                        onDeleteCar = {
                            viewModel.ownerDeleteCarPermanently(car.carId)
                        }
                    )
                }

                // Drivers Roster Section
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Active Drivers, Phone Numbers & Live Car Locations (${fleetDrivers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                }

                items(fleetDrivers, key = { it.driverId }) { driver ->
                    OwnerDriverManagementCard(
                        driver = driver,
                        onEditDriver = {
                            showAddDriverDialog = driver
                            isAddDriverDialogOpen = true
                        },
                        onQuickUpdateLocation = { newLoc ->
                            viewModel.ownerSaveDriver(
                                driverId = driver.driverId,
                                driverName = driver.driverName,
                                driverPhone = driver.driverPhone,
                                assignedCarId = driver.assignedCarId,
                                currentLocation = newLoc,
                                dutyStatus = driver.dutyStatus
                            )
                        },
                        onDeleteDriver = {
                            viewModel.ownerDeleteDriver(driver.driverId)
                        }
                    )
                }
            }

            "LIVE_MAP" -> {
                val activeDrivers = fleetDrivers.filter { it.dutyStatus.equals("ON_DUTY", ignoreCase = true) }
                val displayDrivers = if (activeDrivers.isNotEmpty()) activeDrivers else fleetDrivers

                item {
                    OwnerLiveDriverMapInterface(
                        drivers = displayDrivers,
                        allDrivers = fleetDrivers,
                        customers = allProfiles,
                        onOpenGoogleMaps = { driver ->
                            viewModel.openGoogleMapsForDriver(context, driver)
                        },
                        onOpenGoogleMapsForCustomer = { customer ->
                            viewModel.openGoogleMapsForCustomer(context, customer)
                        },
                        onOpenMultiDriverFleet = {
                            viewModel.openMultiDriverGoogleMapsFleet(context, fleetDrivers)
                        }
                    )
                }
            }

            "TARIFF" -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier.fillMaxWidth().testTag("owner_tariff_manager_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF10B981).copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.CurrencyRupee, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Dynamic Pricing & Per-KM Tariff Engine",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LunoraNavyDark
                                        )
                                        Text(
                                            text = "Active Season: ${currentTariff.seasonName} (${currentTariff.seasonalSurgeMultiplier}x Surge)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LunoraEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Analyze price and kilometers of destination via Google Map data. Owners can update rates per KM, full car charter, or seasonal multiplier anytime, immediately recalculating all search results and bookings across the app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            // Active Baseline Table
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "📍 Official Highway Base Rates:",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                    Text("• MG Windsor EV: ₹${currentTariff.windsorPerKmRate.toInt()}/km (₹20/km Baseline)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF047857))
                                    Text("• Swift Dzire: ₹${currentTariff.dzirePerKmRate.toInt()}/km", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LunoraNavyDark)
                                    Text("• Altica / Ertiga (6-Seater): ₹${currentTariff.alticaPerKmRate.toInt()}/km", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LunoraNavyDark)
                                }
                            }

                            Divider(color = LunoraBorder)

                            Text(
                                text = "Edit Per-KM Rates & Seasonal Surge:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )

                            // Windsor & Dzire Inputs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = uiState.tariffWindsorRateInput,
                                    onValueChange = { viewModel.updateTariffInputs(it, uiState.tariffDzireRateInput, uiState.tariffAlticaRateInput, uiState.tariffSeasonalMultiplierInput, uiState.tariffSeasonNameInput) },
                                    label = { Text("Windsor EV (₹/km)") },
                                    placeholder = { Text("20.0") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("tariff_windsor_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = uiState.tariffDzireRateInput,
                                    onValueChange = { viewModel.updateTariffInputs(uiState.tariffWindsorRateInput, it, uiState.tariffAlticaRateInput, uiState.tariffSeasonalMultiplierInput, uiState.tariffSeasonNameInput) },
                                    label = { Text("Swift Dzire (₹/km)") },
                                    placeholder = { Text("15.0") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("tariff_dzire_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            // Altica Rate & Seasonal Multiplier
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = uiState.tariffAlticaRateInput,
                                    onValueChange = { viewModel.updateTariffInputs(uiState.tariffWindsorRateInput, uiState.tariffDzireRateInput, it, uiState.tariffSeasonalMultiplierInput, uiState.tariffSeasonNameInput) },
                                    label = { Text("Altica 6-Seat (₹/km)") },
                                    placeholder = { Text("18.0") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("tariff_altica_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = uiState.tariffSeasonalMultiplierInput,
                                    onValueChange = { viewModel.updateTariffInputs(uiState.tariffWindsorRateInput, uiState.tariffDzireRateInput, uiState.tariffAlticaRateInput, it, uiState.tariffSeasonNameInput) },
                                    label = { Text("Season Multiplier") },
                                    placeholder = { Text("1.0") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("tariff_multiplier_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            // Season Name
                            OutlinedTextField(
                                value = uiState.tariffSeasonNameInput,
                                onValueChange = { viewModel.updateTariffInputs(uiState.tariffWindsorRateInput, uiState.tariffDzireRateInput, uiState.tariffAlticaRateInput, uiState.tariffSeasonalMultiplierInput, it) },
                                label = { Text("Season / Occasion Name") },
                                placeholder = { Text("e.g. Regular Highway Tariff, Diwali Surge") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("tariff_season_name_input"),
                                shape = RoundedCornerShape(10.dp)
                            )

                            // Quick Presets
                            Text(
                                text = "Quick Season Presets:",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = uiState.tariffSeasonalMultiplierInput == "1.0",
                                    onClick = {
                                        viewModel.updateTariffInputs("20.0", "15.0", "18.0", "1.0", "Regular Highway Tariff")
                                    },
                                    label = { Text("Standard 1.0x", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = uiState.tariffSeasonalMultiplierInput == "1.1",
                                    onClick = {
                                        viewModel.updateTariffInputs("21.0", "16.5", "19.5", "1.1", "Monsoon 1.1x")
                                    },
                                    label = { Text("Monsoon 1.1x", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = uiState.tariffSeasonalMultiplierInput == "1.25",
                                    onClick = {
                                        viewModel.updateTariffInputs("24.0", "18.0", "22.0", "1.25", "Diwali Peak 1.25x")
                                    },
                                    label = { Text("Festive 1.25x", fontSize = 11.sp) }
                                )
                            }

                            // Route Distance Preview
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LunoraGoldLight,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val wRate = uiState.tariffWindsorRateInput.toDoubleOrNull() ?: 20.0
                                val dRate = uiState.tariffDzireRateInput.toDoubleOrNull() ?: 15.0
                                val aRate = uiState.tariffAlticaRateInput.toDoubleOrNull() ?: 18.0
                                val mult = uiState.tariffSeasonalMultiplierInput.toDoubleOrNull() ?: 1.0

                                val ibKm = 192
                                val ihKm = 160
                                val wIb = (ibKm * wRate * mult).toInt()
                                val dIb = (ibKm * dRate * mult).toInt()
                                val aIb = (ibKm * aRate * mult).toInt()

                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "⚡ Live Route Charter Calculation Preview:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "• Indore–Bhopal (192 km): Windsor EV ₹$wIb | Dzire ₹$dIb | Altica ₹$aIb\n• Indore–Harda (160 km): Windsor EV ₹${(ihKm * wRate * mult).toInt()} | Dzire ₹${(ihKm * dRate * mult).toInt()} | Altica ₹${(ihKm * aRate * mult).toInt()}",
                                        fontSize = 11.sp,
                                        color = LunoraNavyDark,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }

                            if (uiState.tariffSavedMessage != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFDCFCE7),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = uiState.tariffSavedMessage,
                                        color = Color(0xFF166534),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = { viewModel.saveTariffSettings() },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("save_tariff_settings_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save Tariff & Sync Live to Entire App", fontWeight = FontWeight.Bold, color = LunoraGold)
                            }
                        }
                    }
                }
            }

            "COUPONS" -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Owner Discount Coupon Generator",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "Exclusive owner section (hidden from general customers). Create discount promo codes and share them with riders to apply on the payment screen before PhonePe payment.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraTextSecondary
                                    )
                                }
                            }

                            Button(
                                onClick = { showAddCouponDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_create_coupon_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = LunoraGold)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Create New Discount Coupon Code", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (discountCoupons.isEmpty()) {
                    item {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No discount coupons created yet. Tap 'Create New Discount Coupon Code' above to generate codes for customers.",
                                modifier = Modifier.padding(20.dp),
                                color = LunoraTextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    items(discountCoupons, key = { it.code }) { coupon ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (coupon.isActive) 1.5.dp else 1.dp,
                                color = if (coupon.isActive) LunoraGold else LunoraBorder
                            )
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = LunoraNavyDark,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "🎟️ ${coupon.code}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = LunoraGold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            color = if (coupon.isActive) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (coupon.isActive) "ACTIVE" else "DISABLED",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (coupon.isActive) Color(0xFF166534) else Color(0xFF991B1B),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = "₹${coupon.discountAmount.toInt()} Flat Off",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraEmerald
                                    )
                                }

                                Text(
                                    text = coupon.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraNavyDark
                                )

                                Divider(color = LunoraBorder)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            val shareMsg = "Namaste! 👑 Here is your official Lunora Cab discount coupon code: *${coupon.code}* for ₹${coupon.discountAmount.toInt()} OFF on your cab booking. Enter this code on the booking payment screen before paying via PhonePe!"
                                            com.example.util.PaymentAndWhatsAppLauncher.openWhatsAppDirectChat(
                                                context = context,
                                                phone = "9926666309",
                                                message = shareMsg
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share via WhatsApp", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { viewModel.toggleOwnerCoupon(coupon.code, !coupon.isActive) },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (coupon.isActive) "Disable" else "Enable", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    IconButton(
                                        onClick = { viewModel.deleteOwnerCoupon(coupon.code) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Coupon", tint = Color.Red, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "CALENDAR" -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_automated_calendar_card")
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
                                Column {
                                    Text(
                                        text = "Automated Rolling 7-Day Calendar & Clock",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "System Clock: ${liveStats.currentSystemDateFormatted} • ${liveStats.currentSystemTimeFormatted}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LunoraEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(color = LunoraGoldLight, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "Next: ${liveStats.nextAutoDepartureSlot}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Select Active Date Across App (Owner Override):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(uiState.rolling7DayCalendar) { daySlot ->
                                    val isSelected = uiState.travelDate == daySlot.dateLabel
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.selectTravelDate(daySlot.dateLabel) },
                                        label = { Text(daySlot.dateLabel, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }

                            var customOwnerDate by remember { mutableStateOf("") }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customOwnerDate,
                                    onValueChange = { customOwnerDate = it },
                                    label = { Text("Custom Owner Date Override") },
                                    placeholder = { Text("e.g. Special Festival Slot, 15 Nov") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        if (customOwnerDate.isNotBlank()) {
                                            viewModel.selectTravelDate(customOwnerDate.trim())
                                            customOwnerDate = ""
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Apply Date", color = LunoraGold, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Per-Car Departure Time & Slot Availability Override
                items(fleetCars, key = { "cal_${it.carId}" }) { car ->
                    OwnerFleetCarControlCard(
                        car = car,
                        selectedDateLabel = uiState.travelDate,
                        onToggleSeatBlock = { seatId ->
                            viewModel.ownerToggleSeatBlock(car.carId, seatId)
                        },
                        onToggleCarAvailability = { makeAvailable ->
                            viewModel.ownerToggleCarAvailability(car.carId, uiState.travelDate, makeAvailable)
                        },
                        onUpdateLocationAndTime = { depTime, arrTime, loc ->
                            viewModel.ownerUpdateCarScheduleAndLocation(car.carId, depTime, arrTime, loc)
                        },
                        onEditCar = {
                            editingCar = car
                        },
                        onDeleteCar = {
                            viewModel.ownerDeleteCarPermanently(car.carId)
                        }
                    )
                }
            }

            "ROSTER" -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Master Booking Spreadsheet (${filteredBookings.size} Records)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = LunoraNavyDark
                        )

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_search_input"),
                            placeholder = { Text("Search PNR, Phone, Name, UTR...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LunoraNavyDark) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("ALL", "CONFIRMED", "IN_TRANSIT", "COMPLETED", "CANCELLED").forEach { st ->
                                FilterChip(
                                    selected = statusFilter == st,
                                    onClick = { statusFilter = st },
                                    label = { Text(st, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }
                }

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
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.SearchOff, contentDescription = null, tint = LunoraTextMuted, modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("No Bookings Match Criteria", fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                Text("Real customer bookings appear here immediately as they are placed.", style = MaterialTheme.typography.bodySmall, color = LunoraTextMuted)
                            }
                        }
                    }
                } else {
                    items(filteredBookings, key = { it.pnr }) { booking ->
                        OwnerBookingSpreadsheetCard(
                            booking = booking,
                            onVerifyUtr = { showUtrAuditDialogForBooking = booking },
                            onUpdateStatus = { newStatus ->
                                viewModel.updateOwnerBookingStatus(booking.pnr, newStatus)
                            }
                        )
                    }
                }
            }

            "CUSTOMERS" -> {
                item {
                    Text(
                        text = "Saved Customer Profiles, Google Accounts & Memberships (${allProfiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                }

                if (allProfiles.isEmpty()) {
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
                                Text("No Saved Customer Profiles Yet", fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            }
                        }
                    }
                } else {
                    items(allProfiles, key = { it.mobileNumber }) { profile ->
                        OwnerCustomerProfileCard(
                            profile = profile,
                            bookingsCount = allBookings.count { it.customerMobile == profile.mobileNumber },
                            onOpenGoogleMaps = { viewModel.openGoogleMapsForCustomer(context, profile) }
                        )
                    }
                }
            }

            "ROUTES" -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_routes_management_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(LunoraGoldLight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.AltRoute,
                                            contentDescription = null,
                                            tint = LunoraNavyDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Route Destinations Authority",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = LunoraNavyDark
                                        )
                                        Text(
                                            text = "Control visible cities on all user APK devices in real time",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LunoraTextSecondary
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Currently active routes operate bidirectional travel between these cities (default: Indore ↔ Harda). Removing a destination city instantly updates customer dropdowns on all connected devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            // Add Destination Input Form
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newCityNameInput,
                                    onValueChange = { newCityNameInput = it },
                                    label = { Text("New Destination City Name") },
                                    placeholder = { Text("e.g. Bhopal, Ujjain, Dewas") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("owner_new_destination_city_input")
                                )
                                Button(
                                    onClick = {
                                        if (newCityNameInput.isNotBlank()) {
                                            viewModel.ownerAddDestination(newCityNameInput)
                                            newCityNameInput = ""
                                        }
                                    },
                                    enabled = newCityNameInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("owner_add_destination_city_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add City", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }

                            // Quick Preset Chips for commonly requested MP Hubs
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Quick Add / Toggle MP City Presets:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraNavyDark
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val presets = listOf("Indore", "Harda", "Bhopal", "Ujjain", "Dewas", "Jabalpur", "Gwalior")
                                    items(presets) { preset ->
                                        val isAlreadyActive = activeDestinations.any { it.equals(preset, ignoreCase = true) }
                                        FilterChip(
                                            selected = isAlreadyActive,
                                            onClick = {
                                                if (isAlreadyActive) {
                                                    viewModel.ownerDeleteDestination(preset)
                                                } else {
                                                    viewModel.ownerAddDestination(preset)
                                                }
                                            },
                                            label = {
                                                Text(
                                                    if (isAlreadyActive) "✓ $preset (Active)" else "+ $preset",
                                                    fontSize = 11.sp,
                                                    fontWeight = if (preset == "Harda" || preset == "Indore") FontWeight.ExtraBold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier.testTag("owner_preset_city_chip_$preset")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Active Destination Cities (${activeDestinations.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                }

                items(activeDestinations) { city ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_destination_card_$city")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (city.equals("Harda", true) || city.equals("Indore", true)) LunoraGoldLight else Color(0xFFF3F4F6)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.LocationCity,
                                        contentDescription = null,
                                        tint = LunoraNavyDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = city,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LunoraNavyDark
                                        )
                                        if (city.equals("Harda", true) || city.equals("Indore", true)) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                color = LunoraGoldLight,
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    "PRIMARY ROUTE",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = LunoraNavyDark,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Active on customer devices • Bidirectional Route",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunoraEmerald,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.ownerDeleteDestination(city) },
                                    modifier = Modifier.testTag("owner_delete_destination_button_$city")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove $city destination",
                                        tint = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Official 3-Vehicle Slot Editor Dialog (Strictly restricts fleet to Windsor EV, Ertiga, Swift Dzire)
    if (showAddCarDialog) {
        var selectedType by remember { mutableStateOf(CarFleetType.MG_WINDSOR) }
        val matchingSlot = fleetCars.find { it.fleetTypeName == selectedType.name }
        var modelName by remember(selectedType) { mutableStateOf(matchingSlot?.modelName ?: selectedType.displayName) }
        var plateNumber by remember(selectedType) { mutableStateOf(matchingSlot?.plateNumber ?: "MP 09 ZC 4920") }
        var seat1PriceText by remember(selectedType) { mutableStateOf((matchingSlot?.seat1Price ?: selectedType.seat1Price).toString()) }
        var otherSeatsPriceText by remember(selectedType) { mutableStateOf((matchingSlot?.otherSeatsPrice ?: selectedType.otherSeatsPrice).toString()) }
        var driverName by remember(selectedType) { mutableStateOf(matchingSlot?.driverName ?: "Rajesh Sharma") }
        var driverPhone by remember(selectedType) { mutableStateOf(matchingSlot?.driverPhone ?: "9926666309") }
        var currentLocation by remember(selectedType) { mutableStateOf(matchingSlot?.currentLocation ?: "Indore Vijay Nagar Hub") }
        var departureTime by remember(selectedType) { mutableStateOf(matchingSlot?.departureTime ?: "07:30 AM") }
        var arrivalTime by remember(selectedType) { mutableStateOf(matchingSlot?.arrivalTime ?: "10:30 AM") }

        AlertDialog(
            onDismissRequest = { showAddCarDialog = false },
            title = { Text("Configure Official 3-Car Fleet Slot", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    Text(
                        text = "Fleet is strictly locked to 3 official vehicles (MG Windsor EV, Suzuki Ertiga, Suzuki Swift Dzire).",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraEmerald
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CarFleetType.entries.forEach { ft ->
                            FilterChip(
                                selected = selectedType == ft,
                                onClick = { selectedType = ft },
                                label = { Text("${ft.displayName.take(10)} (${ft.totalSeats}S)", fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Car Model Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_car_model_input")
                    )
                    OutlinedTextField(
                        value = plateNumber,
                        onValueChange = { plateNumber = it },
                        label = { Text("Vehicle Plate Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_car_plate_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = seat1PriceText,
                            onValueChange = { seat1PriceText = it },
                            label = { Text("Seat 1 ₹") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = otherSeatsPriceText,
                            onValueChange = { otherSeatsPriceText = it },
                            label = { Text("Other Seats ₹") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = driverName,
                        onValueChange = { driverName = it },
                        label = { Text("Driver Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_car_driver_input")
                    )
                    OutlinedTextField(
                        value = driverPhone,
                        onValueChange = { driverPhone = it },
                        label = { Text("Driver Phone Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_car_driver_phone_input")
                    )
                    OutlinedTextField(
                        value = currentLocation,
                        onValueChange = { currentLocation = it },
                        label = { Text("Current Car Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_car_location_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = departureTime,
                            onValueChange = { departureTime = it },
                            label = { Text("Departure") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arrivalTime,
                            onValueChange = { arrivalTime = it },
                            label = { Text("Arrival") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.ownerAddCar(
                            modelName = modelName,
                            plateNumber = plateNumber,
                            fleetType = selectedType,
                            seat1Price = seat1PriceText.toIntOrNull() ?: selectedType.seat1Price,
                            otherSeatsPrice = otherSeatsPriceText.toIntOrNull() ?: selectedType.otherSeatsPrice,
                            charterPrice = (otherSeatsPriceText.toIntOrNull() ?: 700) * selectedType.totalSeats,
                            driverName = driverName,
                            driverPhone = driverPhone,
                            currentLocation = currentLocation,
                            departureTime = departureTime,
                            arrivalTime = arrivalTime
                        )
                        showAddCarDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    modifier = Modifier.testTag("confirm_add_car_button")
                ) {
                    Text("Save & Publish Car", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCarDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Fleet Car Dialog (Operator Command)
    if (editingCar != null) {
        val carToEdit = editingCar!!
        var editModelName by remember(carToEdit) { mutableStateOf(carToEdit.modelName) }
        var editPlateNumber by remember(carToEdit) { mutableStateOf(carToEdit.plateNumber) }
        var editSeat1PriceText by remember(carToEdit) { mutableStateOf(carToEdit.seat1Price.toString()) }
        var editOtherSeatsPriceText by remember(carToEdit) { mutableStateOf(carToEdit.otherSeatsPrice.toString()) }
        var editCharterPriceText by remember(carToEdit) { mutableStateOf(carToEdit.charterPrice.toString()) }
        var editDriverName by remember(carToEdit) { mutableStateOf(carToEdit.driverName) }
        var editDriverPhone by remember(carToEdit) { mutableStateOf(carToEdit.driverPhone) }
        var editDepTime by remember(carToEdit) { mutableStateOf(carToEdit.departureTime) }
        var editArrTime by remember(carToEdit) { mutableStateOf(carToEdit.arrivalTime) }

        AlertDialog(
            onDismissRequest = { editingCar = null },
            title = {
                Text(
                    text = "Operator Command: Edit Car Details",
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraNavyDark
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editModelName,
                        onValueChange = { editModelName = it },
                        label = { Text("Car Model Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_car_model_input")
                    )
                    OutlinedTextField(
                        value = editPlateNumber,
                        onValueChange = { editPlateNumber = it },
                        label = { Text("Plate Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_car_plate_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editSeat1PriceText,
                            onValueChange = { editSeat1PriceText = it },
                            label = { Text("Seat 1 Fare (₹)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("edit_car_seat1_fare")
                        )
                        OutlinedTextField(
                            value = editOtherSeatsPriceText,
                            onValueChange = { editOtherSeatsPriceText = it },
                            label = { Text("Other Seats (₹)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("edit_car_other_fare")
                        )
                    }
                    OutlinedTextField(
                        value = editCharterPriceText,
                        onValueChange = { editCharterPriceText = it },
                        label = { Text("Full Charter Total (₹)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_car_charter_fare")
                    )
                    OutlinedTextField(
                        value = editDriverName,
                        onValueChange = { editDriverName = it },
                        label = { Text("Driver Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_car_driver_name")
                    )
                    OutlinedTextField(
                        value = editDriverPhone,
                        onValueChange = { editDriverPhone = it },
                        label = { Text("Driver Phone Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_car_driver_phone")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editDepTime,
                            onValueChange = { editDepTime = it },
                            label = { Text("Departure Time") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("edit_car_dep_time")
                        )
                        OutlinedTextField(
                            value = editArrTime,
                            onValueChange = { editArrTime = it },
                            label = { Text("Arrival Time") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("edit_car_arr_time")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.ownerUpdateCarDetails(
                            carId = carToEdit.carId,
                            modelName = editModelName,
                            plateNumber = editPlateNumber,
                            seat1Price = editSeat1PriceText.toIntOrNull() ?: carToEdit.seat1Price,
                            otherSeatsPrice = editOtherSeatsPriceText.toIntOrNull() ?: carToEdit.otherSeatsPrice,
                            charterPrice = editCharterPriceText.toIntOrNull() ?: carToEdit.charterPrice,
                            driverName = editDriverName,
                            driverPhone = editDriverPhone,
                            departureTime = editDepTime,
                            arrivalTime = editArrTime
                        )
                        editingCar = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    modifier = Modifier.testTag("confirm_update_car_button")
                ) {
                    Text("Update & Sync Car", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCar = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add / Edit Driver Dialog
    if (isAddDriverDialogOpen) {
        val editing = showAddDriverDialog
        var dName by remember(editing) { mutableStateOf(editing?.driverName ?: "") }
        var dPhone by remember(editing) { mutableStateOf(editing?.driverPhone ?: "9926666309") }
        var dLocation by remember(editing) { mutableStateOf(editing?.currentLocation ?: "Indore Vijay Nagar Hub") }
        var dCarId by remember(editing) { mutableStateOf(editing?.assignedCarId ?: (fleetCars.firstOrNull()?.carId ?: "CAR-WINDSOR-01")) }

        AlertDialog(
            onDismissRequest = { isAddDriverDialogOpen = false },
            title = {
                Text(
                    text = if (editing == null) "Add New Fleet Driver" else "Update Driver & Location",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dName,
                        onValueChange = { dName = it },
                        label = { Text("Driver Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("driver_dialog_name_input")
                    )
                    OutlinedTextField(
                        value = dPhone,
                        onValueChange = { dPhone = it },
                        label = { Text("Driver Mobile Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("driver_dialog_phone_input")
                    )
                    OutlinedTextField(
                        value = dLocation,
                        onValueChange = { dLocation = it },
                        label = { Text("Live Car / Driver Highway Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("driver_dialog_location_input")
                    )
                    Text("Quick Select Live Highway Location:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LunoraSampleData.highwayLiveLocations) { loc ->
                            FilterChip(
                                selected = dLocation == loc,
                                onClick = { dLocation = loc },
                                label = { Text(loc, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Assign to Fleet Car:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(fleetCars) { c ->
                            FilterChip(
                                selected = dCarId == c.carId,
                                onClick = { dCarId = c.carId },
                                label = { Text("${c.modelName.take(14)} (${c.plateNumber})", fontSize = 10.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.ownerSaveDriver(
                            driverId = editing?.driverId,
                            driverName = dName,
                            driverPhone = dPhone,
                            assignedCarId = dCarId,
                            currentLocation = dLocation
                        )
                        isAddDriverDialogOpen = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    modifier = Modifier.testTag("confirm_save_driver_button")
                ) {
                    Text("Save Driver & Location", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { isAddDriverDialogOpen = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // PhonePe UTR Audit Dialog
    if (showUtrAuditDialogForBooking != null) {
        val booking = showUtrAuditDialogForBooking!!
        AlertDialog(
            onDismissRequest = { showUtrAuditDialogForBooking = null },
            title = {
                Text(
                    text = "Verify PhonePe Payment",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraNavyDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = LunoraBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PNR: ${booking.pnr}", fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            Text("Customer: ${booking.customerName} (${booking.customerMobile})", style = MaterialTheme.typography.bodySmall)
                            Text("Total Payable: ₹${booking.totalFare.toInt()}", fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                            Text("Recipient UPI: ${LunoraSampleData.OFFICIAL_UPI_ID}", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                        }
                    }

                    Text("Submitted 12-Digit Transaction UTR:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        color = LunoraGoldLight,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = booking.phonePeUtr.ifBlank { "NO UTR ENTERED" },
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.verifyBookingPhonePeUtr(booking.pnr)
                        showUtrAuditDialogForBooking = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_verify_utr_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approve & Mark CONFIRMED", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUtrAuditDialogForBooking = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Owner Account Switch Dialog
    if (showOwnerSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerSwitchDialog = false },
            title = { Text("Switch Active Owner Account", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select which authorized owner number you want active:", style = MaterialTheme.typography.bodySmall)

                    OwnerAccountOptionRow(
                        mobile = "9926666309",
                        name = "Primary Owner (9926666309)",
                        isSelected = currentOwnerMobile == "9926666309",
                        onSelect = {
                            viewModel.switchOwnerAccount("9926666309")
                            showOwnerSwitchDialog = false
                        }
                    )

                    OwnerAccountOptionRow(
                        mobile = "9926731515",
                        name = "Fleet Operations (9926731515)",
                        isSelected = currentOwnerMobile == "9926731515",
                        onSelect = {
                            viewModel.switchOwnerAccount("9926731515")
                            showOwnerSwitchDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showOwnerSwitchDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Owner Create Coupon Dialog
    if (showAddCouponDialog) {
        AlertDialog(
            onDismissRequest = { showAddCouponDialog = false },
            title = {
                Text("Create Discount Coupon Code", fontWeight = FontWeight.Bold, color = LunoraNavyDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter a unique promo code that you can give to customers. They can enter this on the booking payment screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary
                    )
                    OutlinedTextField(
                        value = newCouponCodeInput,
                        onValueChange = { newCouponCodeInput = it.uppercase() },
                        label = { Text("Coupon Code (e.g. LUNORA100, HARDA50)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("owner_new_coupon_code_input")
                    )
                    OutlinedTextField(
                        value = newCouponAmountInput,
                        onValueChange = { newCouponAmountInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Discount Amount in ₹ (e.g. 100)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("owner_new_coupon_amount_input")
                    )
                    OutlinedTextField(
                        value = newCouponDescInput,
                        onValueChange = { newCouponDescInput = it },
                        label = { Text("Description (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("owner_new_coupon_desc_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = newCouponAmountInput.toDoubleOrNull() ?: 100.0
                        viewModel.createOwnerDiscountCoupon(
                            code = newCouponCodeInput,
                            discountAmount = amount,
                            description = newCouponDescInput
                        )
                        showAddCouponDialog = false
                        newCouponCodeInput = ""
                        newCouponAmountInput = "100"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    enabled = newCouponCodeInput.trim().length >= 3,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("owner_confirm_create_coupon_btn")
                ) {
                    Text("Create Coupon", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCouponDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun OwnerFleetCarControlCard(
    car: FleetCarEntity,
    selectedDateLabel: String,
    onToggleSeatBlock: (Int) -> Unit,
    onToggleCarAvailability: (Boolean) -> Unit,
    onUpdateLocationAndTime: (String, String, String) -> Unit,
    onEditCar: () -> Unit,
    onDeleteCar: () -> Unit
) {
    val fleet = runCatching { CarFleetType.valueOf(car.fleetTypeName) }.getOrDefault(CarFleetType.ERTIGA_6SEATER)
    val blockedSeats = remember(car.blockedSeatIdsCsv) {
        car.blockedSeatIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
    val unavailableDates = remember(car.unavailableDateSlotsCsv) {
        car.unavailableDateSlotsCsv.split(";").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val isAvailableForSelectedDate = car.isAvailable && !unavailableDates.any { it.equals(selectedDateLabel, ignoreCase = true) }

    var depTimeInput by remember(car.departureTime) { mutableStateOf(car.departureTime) }
    var arrTimeInput by remember(car.arrivalTime) { mutableStateOf(car.arrivalTime) }
    var locationInput by remember(car.currentLocation) { mutableStateOf(car.currentLocation) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isAvailableForSelectedDate) LunoraBorder else Color(0xFFEF4444)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_car_card_${car.carId}"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(fleet.imageRes),
                        contentDescription = car.modelName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column {
                        Text(car.modelName, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        Text(
                            text = "${car.plateNumber} • Driver: ${car.driverName} (${car.driverPhone})",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                        Text(
                            text = "📍 ${car.currentLocation}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEditCar,
                        modifier = Modifier.testTag("owner_edit_car_${car.carId}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Car", tint = LunoraNavyDark)
                    }
                    IconButton(
                        onClick = onDeleteCar,
                        modifier = Modifier.testTag("owner_delete_car_${car.carId}")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Car", tint = Color(0xFFDC2626))
                    }
                }
            }

            // Tap Seats to Block/Book or Release for General Customers
            Text(
                text = "Tap Any Seat to Lock/Book or Release on Customer App:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = LunoraNavyDark
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..car.totalSeats).forEach { seatNum ->
                    val isBlocked = blockedSeats.contains(seatNum)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleSeatBlock(seatNum) }
                            .testTag("owner_seat_toggle_${car.carId}_$seatNum"),
                        color = if (isBlocked) Color(0xFFFEE2E2) else LunoraEmeraldLight,
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isBlocked) Color(0xFFDC2626) else LunoraEmerald
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "S$seatNum",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isBlocked) Color(0xFFDC2626) else LunoraNavyDark
                            )
                            Text(
                                text = if (isBlocked) "Booked" else "Free",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = if (isBlocked) Color(0xFFDC2626) else LunoraEmerald
                            )
                        }
                    }
                }
            }

            // Live Location & Departure Time Override Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = depTimeInput,
                    onValueChange = { depTimeInput = it },
                    label = { Text("Departure") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = locationInput,
                    onValueChange = { locationInput = it },
                    label = { Text("Live Car Location") },
                    singleLine = true,
                    modifier = Modifier.weight(1.6f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onToggleCarAvailability(!isAvailableForSelectedDate) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("owner_toggle_car_avail_${car.carId}")
                ) {
                    Icon(
                        imageVector = if (isAvailableForSelectedDate) Icons.Default.Block else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isAvailableForSelectedDate) Color(0xFFDC2626) else LunoraEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAvailableForSelectedDate) "Block for $selectedDateLabel" else "Restore Available",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAvailableForSelectedDate) Color(0xFFDC2626) else LunoraEmerald
                    )
                }

                Button(
                    onClick = { onUpdateLocationAndTime(depTimeInput, arrTimeInput, locationInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("owner_save_car_schedule_${car.carId}")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Update Time & GPS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LunoraGold)
                }
            }
        }
    }
}

@Composable
private fun OwnerDriverManagementCard(
    driver: DriverEntity,
    onEditDriver: () -> Unit,
    onQuickUpdateLocation: (String) -> Unit,
    onDeleteDriver: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_driver_card_${driver.driverId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(LunoraNavyDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = LunoraGold)
                    }
                    Column {
                        Text(driver.driverName, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        Text("Phone: ${driver.driverPhone} • ${driver.assignedPlateNumber}", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                        Text("📍 Live Location: ${driver.currentLocation}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LunoraEmerald)
                    }
                }

                Row {
                    IconButton(onClick = onEditDriver, modifier = Modifier.testTag("owner_edit_driver_${driver.driverId}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Driver", tint = LunoraNavyDark)
                    }
                    IconButton(onClick = onDeleteDriver, modifier = Modifier.testTag("owner_delete_driver_${driver.driverId}")) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove Driver", tint = Color(0xFFDC2626))
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LunoraSampleData.highwayLiveLocations.take(5)) { loc ->
                    FilterChip(
                        selected = driver.currentLocation == loc,
                        onClick = { onQuickUpdateLocation(loc) },
                        label = { Text(loc, fontSize = 10.sp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerMetricDetailRow(
    question: String,
    answerValue: String,
    detailText: String
) {
    Surface(
        color = LunoraBg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(question, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                Text(detailText, style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(color = LunoraNavyDark, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = answerValue,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun OwnerKpiCard(
    label: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = LunoraNavyCard,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = color)
        }
    }
}

@Composable
private fun OwnerSubTabChip(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag(tag),
        color = if (isSelected) LunoraNavyDark else Color.White,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) LunoraGold else LunoraBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) LunoraGold else LunoraTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                color = if (isSelected) Color.White else LunoraNavyDark
            )
        }
    }
}

@Composable
private fun OwnerBookingSpreadsheetCard(
    booking: BookingEntity,
    onVerifyUtr: () -> Unit,
    onUpdateStatus: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_booking_row_${booking.pnr}"),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = LunoraNavyDark, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "PNR: ${booking.pnr}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = LunoraGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    color = when (booking.bookingStatus) {
                        "CONFIRMED" -> LunoraEmeraldLight
                        "IN_TRANSIT" -> Color(0xFFDBEAFE)
                        "COMPLETED" -> Color(0xFFF1F5F9)
                        else -> Color(0xFFFEE2E2)
                    },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = booking.bookingStatus,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (booking.bookingStatus) {
                            "CONFIRMED" -> LunoraEmerald
                            "IN_TRANSIT" -> Color(0xFF1D4ED8)
                            "COMPLETED" -> LunoraTextSecondary
                            else -> Color(0xFFDC2626)
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = booking.customerName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "Mobile: ${booking.customerMobile}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextMuted
                    )
                    Text(
                        text = "${booking.routeFrom} → ${booking.routeTo} (${booking.travelDate} • ${booking.departureTime})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LunoraNavyDark
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${booking.totalFare.toInt()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "${booking.seatCount} Seat${if (booking.seatCount > 1) "s" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraGoldDark
                    )
                    Text(
                        text = booking.carModel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = LunoraTextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = LunoraBg,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Seats: ${booking.seatNumbers}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraNavyDark,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "UTR: ${booking.phonePeUtr.ifBlank { "PENDING" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (booking.phonePeUtr.isNotBlank()) LunoraNavyDark else Color(0xFFDC2626)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onVerifyUtr,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Verify UTR", fontSize = 11.sp)
                }

                if (booking.bookingStatus == "CONFIRMED") {
                    Button(
                        onClick = { onUpdateStatus("IN_TRANSIT") },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Text("Dispatch", fontSize = 11.sp, color = LunoraGold)
                    }
                } else if (booking.bookingStatus == "IN_TRANSIT") {
                    Button(
                        onClick = { onUpdateStatus("COMPLETED") },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Text("Complete", fontSize = 11.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerCustomerProfileCard(
    profile: CustomerProfileEntity,
    bookingsCount: Int,
    onOpenGoogleMaps: () -> Unit
) {
    val hasGps = profile.latitude != 0.0 && profile.longitude != 0.0

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (profile.hasCrown) LunoraGoldLight else Color(0xFFF1F5F9))
                            .border(1.5.dp, if (profile.hasCrown) LunoraGold else LunoraBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profile.hasCrown) {
                            Text("👑", fontSize = 18.sp)
                        } else {
                            Icon(Icons.Default.Person, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(20.dp))
                        }
                    }

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(profile.fullName, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            Surface(
                                color = if (profile.authMethod == "GOOGLE") Color(0xFFDBEAFE) else LunoraEmeraldLight,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = profile.authMethod,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (profile.authMethod == "GOOGLE") Color(0xFF1D4ED8) else LunoraEmerald,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(profile.mobileNumber, style = MaterialTheme.typography.labelSmall, color = LunoraTextMuted)
                        Text(
                            text = "Membership: ${profile.membershipType} • $bookingsCount Bookings",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = LunoraTextSecondary
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${profile.walletBalance.toInt()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                    Text("Wallet Balance", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                }
            }

            // Customer Live GPS Location Row for Operator
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasGps) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (hasGps) Color(0xFFBBF7D0) else Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (hasGps) Icons.Default.MyLocation else Icons.Default.LocationOff,
                            contentDescription = null,
                            tint = if (hasGps) Color(0xFF16A34A) else LunoraTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = if (hasGps) {
                                    val locStr = profile.liveAddress.ifBlank { "${profile.latitude}, ${profile.longitude}" }
                                    "Live GPS: $locStr"
                                } else {
                                    "Live GPS: Not shared yet"
                                },
                                fontSize = 11.sp,
                                fontWeight = if (hasGps) FontWeight.Bold else FontWeight.Normal,
                                color = if (hasGps) LunoraNavyDark else LunoraTextMuted
                            )
                            if (hasGps) {
                                Text(
                                    text = "Lat: ${"%.4f".format(profile.latitude)}, Lng: ${"%.4f".format(profile.longitude)}",
                                    fontSize = 10.sp,
                                    color = LunoraTextSecondary
                                )
                            }
                        }
                    }

                    if (hasGps || profile.liveAddress.isNotBlank()) {
                        OutlinedButton(
                            onClick = onOpenGoogleMaps,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("open_customer_map_btn_${profile.mobileNumber}")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Map", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerPinVerificationGate(
    currentMobile: String,
    isIdentityMatched: Boolean,
    pinInput: String,
    onPinChange: (String) -> Unit,
    onVerifyPin: () -> Unit,
    onAuthenticateOwner: (String, String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LunoraBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(LunoraNavyDark, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(36.dp))
                }

                Text(
                    text = "Owner Security PIN Verification",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraNavyDark
                )

                Text(
                    text = "Enter your 4-digit Owner Security PIN to unlock real-time fleet, driver, calendar & customer analytics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunoraTextSecondary
                )

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = onPinChange,
                    label = { Text("4-Digit Owner Security PIN") },
                    placeholder = { Text("Default Owner PIN: 9926") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = LunoraNavyDark) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_gate_pin_input")
                )

                if (isIdentityMatched) {
                    Button(
                        onClick = onVerifyPin,
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_verify_pin_button")
                    ) {
                        Text("Verify PIN & Open Owner Terminal", color = LunoraGold, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = { onAuthenticateOwner("9926666309", pinInput.ifBlank { "9926" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_login_9926666309_button")
                    ) {
                        Text("👑 Verify Owner (9926666309)", color = LunoraGold, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { onAuthenticateOwner("9926731515", pinInput.ifBlank { "9926" }) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_login_9926731515_button")
                    ) {
                        Text("Verify Co-Owner (9926731515)", color = LunoraNavyDark, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerAccountOptionRow(
    mobile: String,
    name: String,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect() }
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) LunoraGold else LunoraBorder,
                shape = RoundedCornerShape(12.dp)
            ),
        color = if (isSelected) LunoraGoldLight else Color.White
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(name, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                Text(mobile, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
                Surface(
                    color = LunoraGold,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = "👑 Lifetime Royal Member (18% Permanent Discount)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LunoraNavyDark)
            }
        }
    }
}

@Composable
fun OwnerLiveDriverMapInterface(
    drivers: List<DriverEntity>,
    allDrivers: List<DriverEntity>,
    customers: List<CustomerProfileEntity> = emptyList(),
    onOpenGoogleMaps: (DriverEntity) -> Unit,
    onOpenGoogleMapsForCustomer: (CustomerProfileEntity) -> Unit = {},
    onOpenMultiDriverFleet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var telemetryFilter by remember { mutableStateOf("ALL") } // "ALL", "DRIVERS", "CUSTOMERS"
    var selectedDriverId by remember { mutableStateOf(drivers.firstOrNull()?.driverId ?: "") }
    val selectedDriver = drivers.firstOrNull { it.driverId == selectedDriverId } ?: drivers.firstOrNull()

    val customersWithGps = customers.filter { (it.latitude != 0.0 && it.longitude != 0.0) || it.liveAddress.isNotBlank() }
    var selectedCustomerMobile by remember { mutableStateOf(customersWithGps.firstOrNull()?.mobileNumber ?: "") }
    val selectedCustomer = customersWithGps.firstOrNull { it.mobileNumber == selectedCustomerMobile } ?: customersWithGps.firstOrNull()

    // Pulse animation for real-time radar
    val infiniteTransition = rememberInfiniteTransition(label = "owner_radar_pulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 14f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_radius"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_alpha"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live Radar HUD Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier.fillMaxWidth().testTag("owner_live_map_hud_card")
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "LIVE GPS RADAR TELEMETRY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF10B981),
                            letterSpacing = 1.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0284C7).copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "📍 ${customersWithGps.size} CUSTOMERS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LunoraGoldLight
                        ) {
                            Text(
                                text = "🚗 ${drivers.size} DRIVERS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Live Satellite Highway Telemetry (Google Maps API)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Text(
                    text = "Tracking real-time GPS coordinates of active MG Windsor EV, Altica, Dzire fleet drivers AND live customer locations across MP corridors. Seen directly by operator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )

                // Filter Tabs: [All Live Telemetry | Drivers GPS | Customers Live GPS]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E293B))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { telemetryFilter = "ALL" },
                        color = if (telemetryFilter == "ALL") LunoraGold else Color.Transparent
                    ) {
                        Text(
                            text = "🌐 All (${drivers.size + customersWithGps.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (telemetryFilter == "ALL") LunoraNavyDark else Color.White,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { telemetryFilter = "DRIVERS" },
                        color = if (telemetryFilter == "DRIVERS") Color(0xFF10B981) else Color.Transparent
                    ) {
                        Text(
                            text = "🚗 Drivers (${drivers.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (telemetryFilter == "DRIVERS") Color.White else Color.White.copy(alpha = 0.75f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { telemetryFilter = "CUSTOMERS" },
                        color = if (telemetryFilter == "CUSTOMERS") Color(0xFF0284C7) else Color.Transparent
                    ) {
                        Text(
                            text = "📍 Customers (${customersWithGps.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (telemetryFilter == "CUSTOMERS") Color.White else Color.White.copy(alpha = 0.75f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenMultiDriverFleet,
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("open_all_google_maps_btn")
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Map in Google Maps", color = LunoraNavyDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    if (telemetryFilter == "CUSTOMERS" && selectedCustomer != null) {
                        Button(
                            onClick = { onOpenGoogleMapsForCustomer(selectedCustomer) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.testTag("track_selected_customer_maps_btn")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Track Customer", color = Color.White, fontSize = 12.sp)
                        }
                    } else if (selectedDriver != null) {
                        OutlinedButton(
                            onClick = { onOpenGoogleMaps(selectedDriver) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.testTag("track_selected_driver_maps_btn")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Track Driver", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Interactive Live Map Canvas with Highway Corridor & Driver Markers
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Real-Time Highway GPS Map",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Tap on driver to view coordinates",
                            fontSize = 10.sp,
                            color = LunoraTextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Canvas Map Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        // Draw Grid Lines (Map Grid)
                        val step = 45f
                        var x = 0f
                        while (x < w) {
                            drawLine(Color(0xFF1E293B), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            x += step
                        }
                        var y = 0f
                        while (y < h) {
                            drawLine(Color(0xFF1E293B), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            y += step
                        }

                        // Main Highway Path (Indore -> Dewas -> Ashta -> Sehore -> Bhopal)
                        val mainHighwayPath = Path().apply {
                            moveTo(w * 0.16f, h * 0.76f) // Indore Hub
                            cubicTo(
                                w * 0.32f, h * 0.62f, // Dewas Bypass
                                w * 0.50f, h * 0.44f, // Ashta Midway
                                w * 0.86f, h * 0.18f  // Bhopal Lalghati
                            )
                        }

                        // Harda Highway Branch (from Ashta towards South-East)
                        val hardaBranch = Path().apply {
                            moveTo(w * 0.45f, h * 0.52f)
                            lineTo(w * 0.48f, h * 0.90f) // Harda Hub
                        }

                        // Ujjain Highway Branch (from Dewas/Indore towards North-West)
                        val ujjainBranch = Path().apply {
                            moveTo(w * 0.22f, h * 0.70f)
                            lineTo(w * 0.24f, h * 0.36f) // Ujjain Hub
                        }

                        // Draw Highway casings
                        drawPath(mainHighwayPath, color = Color(0xFF334155), style = Stroke(width = 16f))
                        drawPath(mainHighwayPath, color = Color(0xFF64748B), style = Stroke(width = 10f))
                        drawPath(mainHighwayPath, color = Color(0xFFF1F5F9), style = Stroke(width = 2f))

                        drawPath(hardaBranch, color = Color(0xFF334155), style = Stroke(width = 10f))
                        drawPath(hardaBranch, color = Color(0xFF64748B), style = Stroke(width = 6f))

                        drawPath(ujjainBranch, color = Color(0xFF334155), style = Stroke(width = 10f))
                        drawPath(ujjainBranch, color = Color(0xFF64748B), style = Stroke(width = 6f))

                        // Landmark Hub Dots
                        val landmarks = listOf(
                            Triple(w * 0.16f, h * 0.76f, "Indore"),
                            Triple(w * 0.34f, h * 0.60f, "Dewas Bypass"),
                            Triple(w * 0.50f, h * 0.44f, "Ashta Midway"),
                            Triple(w * 0.68f, h * 0.32f, "Sehore"),
                            Triple(w * 0.86f, h * 0.18f, "Bhopal"),
                            Triple(w * 0.48f, h * 0.90f, "Harda Hub"),
                            Triple(w * 0.24f, h * 0.36f, "Ujjain")
                        )

                        landmarks.forEach { (lx, ly, _) ->
                            drawCircle(color = Color(0xFF94A3B8), radius = 5f, center = Offset(lx, ly))
                        }

                        // Draw Active Driver Pins on Canvas Map
                        if (telemetryFilter in listOf("ALL", "DRIVERS")) {
                            drivers.forEachIndexed { index, driver ->
                                val (cx, cy) = when {
                                    driver.currentLocation.contains("Dewas", ignoreCase = true) -> Pair(w * 0.34f, h * 0.60f)
                                    driver.currentLocation.contains("Ashta", ignoreCase = true) -> Pair(w * 0.50f, h * 0.44f)
                                    driver.currentLocation.contains("Sehore", ignoreCase = true) -> Pair(w * 0.68f, h * 0.32f)
                                    driver.currentLocation.contains("Bhopal", ignoreCase = true) -> Pair(w * 0.86f, h * 0.18f)
                                    driver.currentLocation.contains("Harda", ignoreCase = true) -> Pair(w * 0.48f, h * 0.90f)
                                    driver.currentLocation.contains("Ujjain", ignoreCase = true) -> Pair(w * 0.24f, h * 0.36f)
                                    else -> {
                                        val offsetMultiplier = (index % 3) * 0.08f
                                        Pair(w * (0.16f + offsetMultiplier), h * (0.76f - offsetMultiplier))
                                    }
                                }

                                val isSelected = driver.driverId == selectedDriver?.driverId

                                // Pulsing Radar Ring
                                drawCircle(
                                    color = if (isSelected) Color(0xFFF59E0B).copy(alpha = pulseAlpha) else Color(0xFF10B981).copy(alpha = pulseAlpha),
                                    radius = pulseRadius + (if (isSelected) 8f else 0f),
                                    center = Offset(cx, cy)
                                )

                                // Driver Location Outer Marker
                                drawCircle(
                                    color = if (isSelected) Color(0xFFF59E0B) else Color(0xFF10B981),
                                    radius = if (isSelected) 12f else 9f,
                                    center = Offset(cx, cy)
                                )
                                // Driver Location Center Core
                                drawCircle(
                                    color = Color.White,
                                    radius = 4f,
                                    center = Offset(cx, cy)
                                )
                            }
                        }

                        // Draw Active Customer Pins on Canvas Map (Seen by Operator)
                        if (telemetryFilter in listOf("ALL", "CUSTOMERS")) {
                            customersWithGps.forEachIndexed { index, cust ->
                                val (cx, cy) = when {
                                    cust.liveAddress.contains("Indore", ignoreCase = true) || cust.currentCity.contains("Indore", ignoreCase = true) ->
                                        Pair(w * 0.18f + (index * 16f), h * 0.74f - (index * 14f))
                                    cust.liveAddress.contains("Dewas", ignoreCase = true) || cust.currentCity.contains("Dewas", ignoreCase = true) ->
                                        Pair(w * 0.36f + (index * 14f), h * 0.58f - (index * 10f))
                                    cust.liveAddress.contains("Ashta", ignoreCase = true) || cust.currentCity.contains("Ashta", ignoreCase = true) ->
                                        Pair(w * 0.52f + (index * 14f), h * 0.42f - (index * 10f))
                                    cust.liveAddress.contains("Bhopal", ignoreCase = true) || cust.currentCity.contains("Bhopal", ignoreCase = true) ->
                                        Pair(w * 0.84f - (index * 14f), h * 0.20f + (index * 12f))
                                    cust.liveAddress.contains("Harda", ignoreCase = true) || cust.currentCity.contains("Harda", ignoreCase = true) ->
                                        Pair(w * 0.46f + (index * 14f), h * 0.88f - (index * 12f))
                                    cust.liveAddress.contains("Ujjain", ignoreCase = true) || cust.currentCity.contains("Ujjain", ignoreCase = true) ->
                                        Pair(w * 0.26f + (index * 12f), h * 0.38f + (index * 10f))
                                    else -> {
                                        val offset = ((index + 1) % 4) * 0.07f
                                        Pair(w * (0.20f + offset), h * (0.70f - offset))
                                    }
                                }

                                val isCustSelected = cust.mobileNumber == selectedCustomer?.mobileNumber

                                // Pulsing Radar Ring for Customer (Cyan)
                                drawCircle(
                                    color = Color(0xFF0284C7).copy(alpha = pulseAlpha),
                                    radius = pulseRadius + 6f,
                                    center = Offset(cx, cy)
                                )

                                // Customer Marker Outer Circle
                                drawCircle(
                                    color = if (isCustSelected) Color(0xFF0284C7) else Color(0xFF38BDF8),
                                    radius = if (isCustSelected) 11f else 8f,
                                    center = Offset(cx, cy)
                                )

                                // Customer Marker Inner Core
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.5f,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }

                    // Interactive overlay for selecting drivers and customers
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0F172A).copy(alpha = 0.85f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Live Highway MP Corridor • NH-47 / NH-46", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Telemetry quick-select pills at bottom of canvas
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (telemetryFilter in listOf("ALL", "DRIVERS")) {
                                items(drivers) { d ->
                                    val isSelected = d.driverId == selectedDriver?.driverId
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) LunoraGold else Color(0xFF1E293B).copy(alpha = 0.9f),
                                        modifier = Modifier.clickable {
                                            selectedDriverId = d.driverId
                                            telemetryFilter = "DRIVERS"
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) LunoraNavyDark else Color(0xFF10B981))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "🚗 ${d.driverName} (${d.speedKmH} km/h)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) LunoraNavyDark else Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            if (telemetryFilter in listOf("ALL", "CUSTOMERS")) {
                                items(customersWithGps) { c ->
                                    val isSelected = c.mobileNumber == selectedCustomer?.mobileNumber
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Color(0xFF0284C7) else Color(0xFF1E293B).copy(alpha = 0.9f),
                                        modifier = Modifier.clickable {
                                            selectedCustomerMobile = c.mobileNumber
                                            telemetryFilter = "CUSTOMERS"
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color.White else Color(0xFF38BDF8))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "📍 ${c.fullName} (${c.currentCity.ifBlank { "GPS" }})",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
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

        // Selected Customer Live Coordinates & Telemetry Box (Operator View)
        if (telemetryFilter in listOf("ALL", "CUSTOMERS") && selectedCustomer != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth().testTag("selected_customer_telemetry_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = selectedCustomer.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE0F2FE)
                                ) {
                                    Text(
                                        text = "CUSTOMER LIVE GPS",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Phone: ${selectedCustomer.mobileNumber} • Membership: ${selectedCustomer.membershipType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )
                        }

                        Button(
                            onClick = { onOpenGoogleMapsForCustomer(selectedCustomer) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("customer_open_maps_btn_${selectedCustomer.mobileNumber}")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Google Maps", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    // Coordinates & Address Grid
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("LIVE LATITUDE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                    Text(
                                        text = "${selectedCustomer.latitude}° N",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = LunoraNavyDark
                                    )
                                }
                                Column {
                                    Text("LIVE LONGITUDE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                    Text(
                                        text = "${selectedCustomer.longitude}° E",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = LunoraNavyDark
                                    )
                                }
                                Column {
                                    Text("CITY / AREA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                    Text(
                                        text = selectedCustomer.currentCity.ifBlank { "Indore Hub" },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF0284C7)
                                    )
                                }
                            }

                            Divider(color = LunoraBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = selectedCustomer.liveAddress.ifBlank { "${selectedCustomer.currentCity}, Madhya Pradesh" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                }
                                Text("Customer Device GPS", fontSize = 10.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Direct Contact actions for customer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${selectedCustomer.mobileNumber}")).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(callIntent)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call Customer", fontSize = 11.sp)
                        }

                        Button(
                            onClick = {
                                val message = "Namaste ${selectedCustomer.fullName}! This is Lunora Cab Operator Dispatch. We can see your live location on Google Maps (${selectedCustomer.liveAddress}). Your cab driver is being navigated to you."
                                PaymentAndWhatsAppLauncher.openWhatsAppDirectChat(
                                    context = context,
                                    phone = selectedCustomer.mobileNumber,
                                    message = message
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp Customer", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Selected Driver Live Coordinates & Telemetry Box
        if (telemetryFilter in listOf("ALL", "DRIVERS")) {
            selectedDriver?.let { driver ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth().testTag("selected_driver_telemetry_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = driver.driverName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LunoraNavyDark
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFDCFCE7)
                                    ) {
                                        Text(
                                            text = "LIVE ACTIVE",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF166534),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${driver.assignedCarModel} • ${driver.assignedPlateNumber}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextSecondary
                                )
                            }

                            Button(
                                onClick = { onOpenGoogleMaps(driver) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("driver_open_maps_btn_${driver.driverId}")
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Google Maps", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        // High-Precision Coordinates Grid
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("LIVE LATITUDE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                        Text(
                                            text = "${driver.latitude}° N",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = LunoraNavyDark
                                        )
                                    }
                                    Column {
                                        Text("LIVE LONGITUDE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                        Text(
                                            text = "${driver.longitude}° E",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = LunoraNavyDark
                                        )
                                    }
                                    Column {
                                        Text("CURRENT SPEED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = LunoraTextSecondary)
                                        Text(
                                            text = "${driver.speedKmH} km/h",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = Color(0xFF047857)
                                        )
                                    }
                                }

                                Divider(color = LunoraBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = driver.currentLocation,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LunoraNavyDark
                                        )
                                    }
                                    Text("GPS Accuracy: ±3m (Active)", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Direct Contact actions for driver
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${driver.driverPhone}")).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(callIntent)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Call Driver", fontSize = 11.sp)
                            }

                            Button(
                                onClick = {
                                    val message = "Namaste ${driver.driverName}! This is Owner Dispatch. We are tracking your live coordinates on Google Maps at ${driver.currentLocation} (${driver.latitude}, ${driver.longitude}). Please report status."
                                    PaymentAndWhatsAppLauncher.openWhatsAppDirectChat(
                                        context = context,
                                        phone = driver.driverPhone,
                                        message = message
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp Driver", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Live Customers Telemetry Roster Table (Seen by Operator)
        if (telemetryFilter in listOf("ALL", "CUSTOMERS")) {
            Text(
                text = "Live Customers Telemetry Roster (${customersWithGps.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = LunoraNavyDark,
                modifier = Modifier.padding(top = 8.dp)
            )

            if (customersWithGps.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No customers have shared live GPS yet. Once customers tap 'Share GPS' on the home screen, their live coordinates and Google Maps pin will stream here in real time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                customersWithGps.forEach { cust ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBAE6FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(cust.fullName, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                    Text("Phone: ${cust.mobileNumber} • ${cust.membershipType}", fontSize = 11.sp, color = LunoraTextSecondary)
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE0F2FE)
                                ) {
                                    Text(
                                        text = "LIVE CUSTOMER",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📍 ${cust.liveAddress.ifBlank { "${cust.currentCity}, MP" }}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LunoraNavyDark,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${"%.4f".format(cust.latitude)}° N, ${"%.4f".format(cust.longitude)}° E",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0284C7)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onOpenGoogleMapsForCustomer(cust) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Track Customer in Google Maps", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Fleet Drivers Live Coordinates Roster Table
        if (telemetryFilter in listOf("ALL", "DRIVERS")) {
            Text(
                text = "Active Drivers Telemetry Roster (${drivers.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = LunoraNavyDark,
                modifier = Modifier.padding(top = 8.dp)
            )

            drivers.forEach { driver ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(driver.driverName, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                Text("${driver.assignedCarModel} • ${driver.assignedPlateNumber}", fontSize = 11.sp, color = LunoraTextSecondary)
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (driver.dutyStatus.equals("ON_DUTY", ignoreCase = true)) Color(0xFFDCFCE7) else Color(0xFFF3F4F6)
                            ) {
                                Text(
                                    text = if (driver.dutyStatus.equals("ON_DUTY", ignoreCase = true)) "ON DUTY" else "OFF DUTY",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (driver.dutyStatus.equals("ON_DUTY", ignoreCase = true)) Color(0xFF166534) else Color(0xFF4B5563),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📍 ${driver.currentLocation}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "${driver.latitude}° N, ${driver.longitude}° E",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onOpenGoogleMaps(driver) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Track in Google Maps", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

