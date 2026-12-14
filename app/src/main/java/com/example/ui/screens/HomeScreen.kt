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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.model.BookingType
import com.example.model.CabTrip
import com.example.ui.components.BookingRoster
import com.example.ui.components.LunoraQrCodeView
import com.example.ui.theme.*
import com.example.util.LunoraThemeSongPlayer
import com.example.util.LunoraWelcomeVoicePlayer
import com.example.util.PaymentAndWhatsAppLauncher
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import com.example.viewmodel.LunoraTab
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun HomeScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCityPickerFor: String? by remember { mutableStateOf(null) }
    val profile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val myPersonalBookings by viewModel.myPersonalBookings.collectAsStateWithLifecycle()
    val parcels by viewModel.parcels.collectAsStateWithLifecycle()
    val liveStats by viewModel.liveNetworkStats.collectAsStateWithLifecycle()
    val activeDestinations by viewModel.activeDestinations.collectAsStateWithLifecycle()

    val signedInName = uiState.loginNameInput.ifBlank { profile?.fullName ?: "Traveler" }
    val signedInMobile = uiState.loginMobileInput.ifBlank { profile?.mobileNumber ?: "" }
    val authMethod = profile?.authMethod ?: uiState.loginAuthMethod

    val hasFineLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarseLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    var locationPermissionGranted by remember { mutableStateOf(hasFineLocation || hasCoarseLocation) }

    fun syncLiveLocation() {
        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val location = try {
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            } catch (_: SecurityException) {
                null
            }

            if (location != null) {
                var addressStr = "${location.latitude}, ${location.longitude}"
                try {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    val list = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    if (!list.isNullOrEmpty()) {
                        val addr = list[0]
                        val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea ?: "Indore"
                        addressStr = "$city, ${addr.thoroughfare ?: addr.featureName ?: "Madhya Pradesh"}"
                    }
                } catch (_: Exception) {}
                viewModel.updateCustomerLiveLocation(location.latitude, location.longitude, addressStr)
            } else {
                viewModel.updateCustomerLiveLocation(22.7196, 75.8577, "Indore, Madhya Pradesh")
            }
        } catch (_: Exception) {}
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                      perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        locationPermissionGranted = granted
        if (granted) {
            syncLiveLocation()
        }
    }

    LaunchedEffect(Unit) {
        if (hasFineLocation || hasCoarseLocation) {
            syncLiveLocation()
        }
    }

    val cityPickups = LunoraSampleData.cityPickupPoints[uiState.fromCity.trim()] ?: listOf(
        "${uiState.fromCity.ifBlank { "City" }} Main Bus Stand",
        "${uiState.fromCity.ifBlank { "City" }} Railway Station",
        "${uiState.fromCity.ifBlank { "City" }} Central Square"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Hero Header with Official Logo & Contact
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.lunora_hero_banner_1793874000544),
                    contentDescription = "Lunora MP Highway",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    LunoraNavyDark.copy(alpha = 0.88f),
                                    LunoraNavyDark
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.lunora_official_logo),
                        contentDescription = "Lunora Official Logo",
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(2.dp, LunoraGold, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "LUNORA CAB",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            if (profile?.hasCrown == true) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("👑", fontSize = 20.sp)
                            }
                        }
                        Text(
                            text = "Official Booking & PhonePe Line: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MG Windsor (4 Seats) • Alturas/Altica (6 Seats) • Swift Dzire (4 Seats)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }

        // Welcome Voice Greeting & Theme Song Control Bar
        item {
            val isSongPlaying by LunoraThemeSongPlayer.isPlaying.collectAsStateWithLifecycle()
            val isVoiceSpeaking by LunoraWelcomeVoicePlayer.isSpeaking.collectAsStateWithLifecycle()

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("audio_voice_greeting_bar"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                border = androidx.compose.foundation.BorderStroke(1.dp, LunoraGold.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LunoraGoldLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSongPlaying || isVoiceSpeaking) Icons.Default.VolumeUp else Icons.Default.VolumeMute,
                                contentDescription = null,
                                tint = LunoraNavyDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "नमस्कार! लुनेरो में आपका स्वागत है",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = if (isVoiceSpeaking) "बोल रहा है: आपकी सेवा में हर पल तत्पर..." else if (isSongPlaying) "थीम संगीत चालू (1 बार बज कर स्वतः बंद होगा)" else "गाना समाप्त होने पर स्वतः बंद (दोबारा नहीं बजेगा)",
                                fontSize = 10.sp,
                                color = LunoraGoldLight
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { LunoraWelcomeVoicePlayer.speakWelcome(context, force = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("speak_welcome_button")
                        ) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("सुनिए", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        if (isSongPlaying) {
                            Button(
                                onClick = { LunoraThemeSongPlayer.stop() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("stop_song_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("गाना बंद", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Active Device Account Bar (No duplicate Sign-In form — device remembers signed-in user automatically)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("step1_identity_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(LunoraNavyDark),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = LunoraGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = signedInName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Surface(
                                    color = if (authMethod == "GOOGLE") Color(0xFFDBEAFE) else LunoraEmeraldLight,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (authMethod == "GOOGLE") "Google ID" else "Device Saved",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (authMethod == "GOOGLE") Color(0xFF1D4ED8) else LunoraEmerald,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "ID: $signedInMobile • Auto-Signed In on This Phone",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.signOutCustomer() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("home_sign_out_customer_button")
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Switch ID", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Live Customer Location Status (Seen by Lunora Operator)
        item {
            val hasLocationShared = (profile?.latitude ?: 0.0) != 0.0 && (profile?.longitude ?: 0.0) != 0.0
            val locationText = if (hasLocationShared) {
                profile?.liveAddress?.ifBlank { "${profile?.latitude}, ${profile?.longitude}" } ?: "Shared with Operator"
            } else {
                "Share live location so the operator can see your pickup spot"
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("customer_live_gps_status_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (hasLocationShared) Color(0xFFE0F2FE) else Color(0xFFFEF3C7)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasLocationShared) Icons.Default.MyLocation else Icons.Default.LocationOff,
                                contentDescription = null,
                                tint = if (hasLocationShared) Color(0xFF0284C7) else Color(0xFFD97706),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Customer Live Location",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraNavyDark
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (hasLocationShared) LunoraEmeraldLight else Color(0xFFFEF3C7)
                                ) {
                                    Text(
                                        text = if (hasLocationShared) "Seen by Operator" else "Location Off",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasLocationShared) LunoraEmerald else Color(0xFFB45309),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (hasLocationShared) "📍 $locationText" else locationText,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = if (hasLocationShared) LunoraNavyDark else LunoraTextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = {
                            if (locationPermissionGranted) {
                                syncLiveLocation()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasLocationShared) LunoraNavyDark else LunoraEmerald
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("sync_customer_gps_btn")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasLocationShared) "Refresh" else "Share GPS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Centralized Traveler Dashboard Summary (Upcoming Bookings, PNR Status & Parcel Tracking)
        item {
            val activeBookings = myPersonalBookings.filter {
                it.bookingStatus == "CONFIRMED" || it.bookingStatus == "IN_TRANSIT"
            }
            val latestBooking = activeBookings.firstOrNull() ?: myPersonalBookings.firstOrNull()
            val latestParcel = parcels.firstOrNull()

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable { viewModel.selectTab(LunoraTab.TICKETS) }
                    .testTag("home_centralized_dashboard_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, LunoraGold)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(LunoraNavyDark),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Dashboard, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = "My Live Travel & Parcel Dashboard",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Upcoming Cabs • PNR Status • Parcel Tracking",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraTextSecondary
                                )
                            }
                        }

                        TextButton(
                            onClick = { viewModel.selectTab(LunoraTab.TICKETS) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("open_centralized_dashboard_btn")
                        ) {
                            Text("Open Hub →", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = LunoraNavyDark)
                        }
                    }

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
                                Text("UPCOMING CABS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = LunoraTextMuted)
                                Text(
                                    text = "${activeBookings.size} Active",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = latestBooking?.let { "${it.routeFrom}→${it.routeTo}" } ?: "3 Official Cabs",
                                    fontSize = 9.sp,
                                    color = LunoraEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = LunoraBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("PNR STATUS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = LunoraTextMuted)
                                Text(
                                    text = latestBooking?.bookingStatus ?: "READY",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraEmerald
                                )
                                Text(
                                    text = latestBooking?.pnr ?: "Instant Check",
                                    fontSize = 9.sp,
                                    color = LunoraNavyDark,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = LunoraBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("PARCEL TRACK", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = LunoraTextMuted)
                                Text(
                                    text = "${parcels.size} Active",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = latestParcel?.waybillNumber ?: "Cab Courier",
                                    fontSize = 9.sp,
                                    color = Color(0xFF0284C7),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Gemini AI Speak-to-Book & Live Clock Banner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("home_gemini_ai_live_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, LunoraGold)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(LunoraEmerald))
                            Text(
                                text = "AUTO CALENDAR CLOCK • ${liveStats.currentSystemTimeFormatted}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraEmerald
                            )
                        }
                        Surface(color = LunoraNavyCard, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "Next Slot: ${liveStats.nextAutoDepartureSlot} • #${liveStats.tickCounter}s",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraGoldLight,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_lunora_ai_command_banner_1793956405519),
                            contentDescription = "Lunora Gemini AI Command Banner",
                            modifier = Modifier
                                .size(width = 96.dp, height = 64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, LunoraGold, RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini AI Voice Booking & Maps",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Speak in Hindi or English to book any cab & directly pay on PhonePe (${LunoraSampleData.OFFICIAL_UPI_ID}).",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.selectTab(LunoraTab.GEMINI_AI) },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_open_gemini_ai_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Speak to Book & Directly Pay (Gemini AI)",
                            color = LunoraNavyDark,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Route, Rolling 7-Day Automated Calendar & Pickup Point Selection Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("booking_search_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = LunoraNavyDark,
                            shape = CircleShape,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("1", color = LunoraGold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Route, Rolling 7-Day Calendar & Pickup Point",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "Write or pick any MP city (Harda, Indore, Bhopal) & automated date/time slot",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Rolling 7-Day Automated Calendar Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Rolling 7-Day Automated Calendar:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark
                            )
                        }
                        Text(
                            text = uiState.travelDate,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rolling_7day_calendar_row")
                    ) {
                        items(uiState.rolling7DayCalendar) { daySlot ->
                            val isSelected = uiState.travelDate == daySlot.dateLabel
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.selectTravelDate(daySlot.dateLabel) }
                                    .testTag("calendar_day_chip_${daySlot.dayIndex}"),
                                color = if (isSelected) LunoraNavyDark else LunoraBg,
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) LunoraGold else LunoraBorder
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = daySlot.shortDayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) LunoraGold else LunoraTextSecondary
                                    )
                                    Text(
                                        text = daySlot.dayNumberAndMonth,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color.White else LunoraNavyDark
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Auto-Advancing Departure Time Slots
                    Text(
                        text = "Departure Time Slot (Auto-Advancing):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(LunoraSampleData.defaultDepartureTimeSlots) { slot ->
                            FilterChip(
                                selected = uiState.selectedDepartureSlot == slot,
                                onClick = { viewModel.selectDepartureTimeSlot(slot) },
                                label = {
                                    Text(
                                        text = if (slot == liveStats.nextAutoDepartureSlot) "$slot • Next" else slot,
                                        fontSize = 11.sp,
                                        fontWeight = if (uiState.selectedDepartureSlot == slot) FontWeight.ExtraBold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode Toggle (Seat Share vs Full Charter)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LunoraBg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.setBookingType(BookingType.SEAT_SHARE) }
                                .testTag("tab_seat_share"),
                            color = if (uiState.bookingType == BookingType.SEAT_SHARE) LunoraNavyDark else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AirlineSeatReclineExtra,
                                    contentDescription = null,
                                    tint = if (uiState.bookingType == BookingType.SEAT_SHARE) LunoraGold else LunoraTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Book Sitting Seats",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.bookingType == BookingType.SEAT_SHARE) Color.White else LunoraTextSecondary
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.setBookingType(BookingType.FULL_CHARTER) }
                                .testTag("tab_full_charter"),
                            color = if (uiState.bookingType == BookingType.FULL_CHARTER) LunoraNavyDark else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = if (uiState.bookingType == BookingType.FULL_CHARTER) LunoraGold else LunoraTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Full Charter",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.bookingType == BookingType.FULL_CHARTER) Color.White else LunoraTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Editable Origin & Destination City TextFields + City List Picker + Swap Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = uiState.fromCity,
                                onValueChange = { viewModel.setFromCity(it) },
                                label = { Text("FROM CITY (Write or Pick from List)") },
                                placeholder = { Text("e.g. Indore, Harda, Bhopal...") },
                                leadingIcon = {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = LunoraEmerald, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showCityPickerFor = "FROM" },
                                        modifier = Modifier.testTag("open_from_city_list_btn")
                                    ) {
                                        Icon(Icons.Default.ArrowDropDownCircle, contentDescription = "Pick Origin City from List", tint = LunoraNavyDark)
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("origin_city_selector")
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = uiState.toCity,
                                onValueChange = { viewModel.setToCity(it) },
                                label = { Text("WHERE YOU WANT TO GO (Write or Pick)") },
                                placeholder = { Text("e.g. Harda, Bhopal, Ujjain...") },
                                leadingIcon = {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = LunoraGoldDark, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showCityPickerFor = "TO" },
                                        modifier = Modifier.testTag("open_to_city_list_btn")
                                    ) {
                                        Icon(Icons.Default.ArrowDropDownCircle, contentDescription = "Pick Destination City from List", tint = LunoraNavyDark)
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("destination_city_selector")
                            )
                        }

                        IconButton(
                            onClick = { viewModel.swapCities() },
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LunoraNavyDark)
                                .testTag("swap_cities_button")
                        ) {
                            Icon(Icons.Default.SwapVert, contentDescription = "Swap Cities", tint = LunoraGold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Quick Select Active Route Destination:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(activeDestinations) { city ->
                            FilterChip(
                                selected = uiState.toCity.equals(city, ignoreCase = true),
                                onClick = { viewModel.setToCity(city) },
                                label = { Text(city, fontSize = 11.sp, fontWeight = if (city == "Harda" || city == "Indore") FontWeight.ExtraBold else FontWeight.Medium) },
                                modifier = Modifier.testTag("quick_to_city_chip_$city")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = uiState.customPickupPoint,
                        onValueChange = { viewModel.setCustomPickupPoint(it) },
                        label = { Text("Exact Pickup Point / Landmark in ${uiState.fromCity.ifBlank { "Origin" }}") },
                        leadingIcon = { Icon(Icons.Default.PinDrop, contentDescription = null, tint = LunoraEmerald) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_pickup_point_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(cityPickups) { landmark ->
                            FilterChip(
                                selected = uiState.customPickupPoint == landmark,
                                onClick = { viewModel.setCustomPickupPoint(landmark) },
                                label = { Text(landmark, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }

        // Section Title: Live Fleet Cars
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = LunoraNavyDark,
                        shape = CircleShape,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("2", color = LunoraGold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Choose Car & Book Free Seats (${uiState.travelDate})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${uiState.fromCity} → ${uiState.toCity} • Pickup: ${uiState.customPickupPoint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LunoraTextSecondary
                )
            }
        }

        // Fleet Trip Cards (Dynamically synced with Owner Fleet & Seat Management)
        if (uiState.searchResults.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("home_empty_fleet_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LunoraBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "No active fleet synced",
                            tint = LunoraGoldDark,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No Active Cabs Synced Yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Tap Sync Live Cloud Fleet to fetch MG Windsor EV, Suzuki Ertiga, and Swift Dzire availability. Owners can also restore the 3-vehicle roster from the Owner tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraTextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Button(
                            onClick = { viewModel.forceCloudSync() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_empty_sync_cloud_btn")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Live Cloud Fleet", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(uiState.searchResults, key = { it.id }) { trip ->
                FleetTripCard(
                    trip = trip,
                    bookingType = uiState.bookingType,
                    hasCrown = profile?.hasCrown == true,
                    onSelectTrip = { viewModel.openTripForBooking(trip) }
                )
            }
        }

        // Payment-First Gate -> Then WhatsApp Confirmation Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("home_qr_and_whatsapp_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF6B21A8)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xFF5F259F),
                            shape = CircleShape,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("3", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Step 3: Pay First on PhonePe → Unlock WhatsApp Message",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF581C87)
                            )
                            Text(
                                text = "WhatsApp confirmation unlocks only after PhonePe payment (${LunoraSampleData.OFFICIAL_UPI_ID})",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val quickPayAmount = uiState.searchResults.firstOrNull()?.vehicle?.fleetType?.otherSeatsPrice ?: 700
                    LunoraQrCodeView(
                        data = "upi://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=LunoraCab&am=$quickPayAmount&cu=INR",
                        sizeDp = 180,
                        modifier = Modifier.testTag("home_official_upi_qr")
                    )

                    // Direct PhonePe Pay Button (Step 3A)
                    Button(
                        onClick = {
                            PaymentAndWhatsAppLauncher.launchPhonePeFixedPayment(
                                context = context,
                                fixedAmountInr = quickPayAmount,
                                customerName = signedInName,
                                routeNote = "${uiState.fromCity} to ${uiState.toCity} (${uiState.travelDate})"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5F259F)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("home_direct_phonepe_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "1. Pay ₹$quickPayAmount on PhonePe (${LunoraSampleData.OFFICIAL_UPI_ID})",
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }

                    // PhonePe 12-Digit UTR Verification Row to Unlock WhatsApp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.phonePeUtrInput,
                            onValueChange = { viewModel.setPhonePeUtr(it) },
                            label = { Text("PhonePe 12-Digit UTR") },
                            placeholder = { Text("Pay above or enter UTR") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_phonepe_utr_input")
                        )

                        Button(
                            onClick = { viewModel.verifyHomeQuickPaymentUtr(uiState.phonePeUtrInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("home_verify_utr_button")
                        ) {
                            Text("Verify Pay", color = LunoraGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    // Payment Status Banner
                    Surface(
                        color = if (uiState.hasCompletedHomePhonePePayment) LunoraEmeraldLight else Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.hasCompletedHomePhonePePayment) Icons.Default.CheckCircle else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (uiState.hasCompletedHomePhonePePayment) LunoraEmerald else LunoraGoldDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (uiState.hasCompletedHomePhonePePayment) {
                                    "Payment Completed (UTR: ${uiState.homeVerifiedPaymentUtr.ifBlank { uiState.phonePeUtrInput }}) • WhatsApp Unlocked!"
                                } else {
                                    "Pay first on PhonePe above to unlock the WhatsApp confirmation button below."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.hasCompletedHomePhonePePayment) LunoraEmerald else LunoraNavyDark
                            )
                        }
                    }

                    // Gated WhatsApp Message Button to 9926666309 (Strictly enabled ONLY after payment)
                    Button(
                        onClick = {
                            val selectedFleetName = uiState.searchResults.firstOrNull()?.vehicle?.modelName
                                ?: "Maruti Suzuki Ertiga (Altica 6-Seater)"
                            PaymentAndWhatsAppLauncher.launchCustomWhatsAppToOwner(
                                context = context,
                                customerName = signedInName,
                                customerMobile = signedInMobile.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
                                fromCity = uiState.fromCity,
                                toCity = uiState.toCity,
                                pickupPoint = "${uiState.customPickupPoint} (${uiState.travelDate} • ${uiState.selectedDepartureSlot} • UTR: ${uiState.homeVerifiedPaymentUtr.ifBlank { uiState.phonePeUtrInput }})",
                                carModel = selectedFleetName,
                                amountInr = quickPayAmount
                            )
                        },
                        enabled = uiState.hasCompletedHomePhonePePayment,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16A34A),
                            disabledContainerColor = Color(0xFFE2E8F0)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("home_direct_whatsapp_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.hasCompletedHomePhonePePayment) Icons.Default.Send else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (uiState.hasCompletedHomePhonePePayment) Color.White else LunoraTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.hasCompletedHomePhonePePayment) {
                                "2. Send Booking Message on WhatsApp (${LunoraSampleData.OFFICIAL_PHONE_NUMBER})"
                            } else {
                                "2. Pay First on PhonePe to Unlock WhatsApp Message"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = if (uiState.hasCompletedHomePhonePePayment) Color.White else LunoraTextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Room SQLite 'Booking Roster' UI Component (Strictly Filtered to Current Signed-In Customer's Own Tickets)
        item {
            BookingRoster(
                bookings = myPersonalBookings,
                title = "My Personal Booking Roster (Private to Your ID)",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }

    // City Picker Dialog
    if (showCityPickerFor != null) {
        val pickerType = showCityPickerFor
        AlertDialog(
            onDismissRequest = { showCityPickerFor = null },
            title = {
                Text(
                    text = if (pickerType == "FROM") "Select Origin City" else "Select Destination City",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp)) {
                    items(activeDestinations) { city ->
                        val isSelected = if (pickerType == "FROM") uiState.fromCity == city else uiState.toCity == city
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (pickerType == "FROM") {
                                        viewModel.setFromCity(city)
                                    } else {
                                        viewModel.setToCity(city)
                                    }
                                    showCityPickerFor = null
                                }
                                .padding(vertical = 4.dp),
                            color = if (isSelected) LunoraGoldLight else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = city,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = LunoraNavyDark
                                )
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = LunoraGoldDark, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPickerFor = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun FleetTripCard(
    trip: CabTrip,
    bookingType: BookingType,
    hasCrown: Boolean,
    onSelectTrip: () -> Unit
) {
    val fleet = trip.vehicle.fleetType
    val bookedCount = trip.seats.count { it.status != com.example.model.SeatStatus.AVAILABLE }
    val seat1Rate = trip.seats.find { it.id == 1 }?.basePrice ?: fleet.seat1Price
    val otherSeatsRate = trip.seats.find { it.id == 2 }?.basePrice ?: fleet.otherSeatsPrice
    val isAvailable = trip.isAvailableForSlot

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("trip_card_${trip.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAvailable) Color.White else Color(0xFFF8FAFC)
        ),
        border = if (!isAvailable) androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFEF4444)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (!isAvailable) {
                Surface(
                    color = Color(0xFFFEE2E2),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("trip_unavailable_banner_${trip.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                        Text(
                            text = trip.unavailableReason.ifBlank { "Unavailable for This Slot" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = fleet.imageRes),
                    contentDescription = trip.vehicle.modelName,
                    modifier = Modifier
                        .size(width = 110.dp, height = 70.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9)),
                    contentScale = ContentScale.Crop
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trip.vehicle.modelName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "${trip.seats.size} Total Seats • ${trip.vehicle.plateNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                    Text(
                        text = "Driver: ${trip.vehicle.driverName} (${trip.vehicle.driverPhone})",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraNavyLight,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "📍 Live: ${trip.vehicle.currentLocation}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                color = LunoraBg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "FIXED SEAT RATES (LOCKED ON PHONEPE)",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraTextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Seat 1 (Front): ",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "₹$seat1Rate",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraGoldDark
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (trip.seats.size == 6) "Seats 2-6: " else "Seats 2-4: ",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "₹$otherSeatsRate",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraEmerald
                            )
                        }
                    }

                    if (hasCrown) {
                        Text(
                            text = "👑 King's Crown Discount applied at checkout!",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B21A8)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(trip.departureTime, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Text(trip.fromCity, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
                }

                Text("→ ${trip.duration} (${trip.distanceKm} km) →", style = MaterialTheme.typography.labelSmall, color = LunoraBlue, fontWeight = FontWeight.SemiBold)

                Column(horizontalAlignment = Alignment.End) {
                    Text(trip.arrivalTime, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Text(trip.toCity, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
                }
            }

            Divider(modifier = Modifier.padding(vertical = 10.dp), color = LunoraBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isAvailable) "${trip.availableSeatsCount} of ${trip.seats.size} seats free" else "Unavailable for this date/time",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isAvailable && trip.availableSeatsCount > 0) LunoraEmerald else Color(0xFFEF4444)
                    )
                    if (bookedCount > 0) {
                        Text(
                            text = "🔒 $bookedCount seat(s) booked",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }

                Button(
                    onClick = onSelectTrip,
                    enabled = isAvailable && trip.availableSeatsCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LunoraNavyDark,
                        disabledContainerColor = Color(0xFFCBD5E1)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("select_trip_button_${trip.id}")
                ) {
                    Text(
                        text = when {
                            !isAvailable -> "Unavailable"
                            trip.availableSeatsCount == 0 -> "Sold Out"
                            bookingType == BookingType.FULL_CHARTER -> "Charter Cab"
                            else -> "Select Seats"
                        },
                        fontWeight = FontWeight.Bold,
                        color = if (isAvailable && trip.availableSeatsCount > 0) LunoraGold else Color(0xFF64748B)
                    )
                    if (isAvailable && trip.availableSeatsCount > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
