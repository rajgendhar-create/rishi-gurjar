package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.TrackingMilestone
import com.example.ui.theme.*
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel

@Composable
fun TrackingScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCallDriverDialog by remember { mutableStateOf(false) }

    // Pulse animation for vehicle marker
    val infiniteTransition = rememberInfiniteTransition(label = "tracking_pulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 18f,
        targetValue = 38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Telemetry HUD Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = LunoraNavyDark),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth().testTag("tracking_hud_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(LunoraEmerald)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("LIVE GPS TELEMETRY", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = LunoraEmerald)
                        }

                        Surface(
                            color = LunoraNavyCard,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "PNR: ${trackingState.pnr}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Highway & Destination
                    Text(
                        text = "${trackingState.origin} → ${trackingState.destination}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = trackingState.highway,
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraGoldLight
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Telemetry Stats Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelemetryStat(
                            title = "CURRENT SPEED",
                            value = "${trackingState.currentSpeedKmH} km/h",
                            subtitle = "Speed Limit: 80 km/h",
                            valueColor = LunoraGold
                        )
                        TelemetryStat(
                            title = "REMAINING",
                            value = "${trackingState.distanceRemainingKm} km",
                            subtitle = "Tolls Cleared",
                            valueColor = Color.White
                        )
                        TelemetryStat(
                            title = "LIVE ETA",
                            value = "${trackingState.etaMinutes} mins",
                            subtitle = "On Schedule",
                            valueColor = LunoraEmerald
                        )
                    }
                }
            }
        }

        // Interactive Live Map Canvas
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Interactive Route Map", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.toggleTrackingSimulation() },
                                modifier = Modifier.size(32.dp).testTag("toggle_tracking_sim")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isTrackingSimulationRunning) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                    contentDescription = "Toggle Simulation",
                                    tint = LunoraNavyDark
                                )
                            }
                            IconButton(
                                onClick = { viewModel.advanceCabPosition() },
                                modifier = Modifier.size(32.dp).testTag("advance_cab_position")
                            ) {
                                Icon(Icons.Default.FastForward, contentDescription = "Advance Position", tint = LunoraGoldDark)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Canvas Map
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0F172A))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            // Draw subtle grid map pattern
                            val step = 40f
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

                            // Highway Path with realistic S-curve from bottom-left to top-right
                            val path = Path().apply {
                                moveTo(w * 0.12f, h * 0.85f) // Origin (Indore)
                                cubicTo(
                                    w * 0.35f, h * 0.75f, // Curve past Dewas
                                    w * 0.45f, h * 0.35f, // Curve past Ashta
                                    w * 0.88f, h * 0.15f  // Destination (Bhopal)
                                )
                            }

                            // Highway Border casing
                            drawPath(
                                path = path,
                                color = Color(0xFF334155),
                                style = Stroke(width = 16f)
                            )
                            // Highway Road Surface
                            drawPath(
                                path = path,
                                color = Color(0xFF1E293B),
                                style = Stroke(width = 10f)
                            )
                            // Highway Center Dash Line
                            drawPath(
                                path = path,
                                color = Color(0xFF64748B),
                                style = Stroke(
                                    width = 2f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                )
                            )

                            // Milestone Coordinates along the highway
                            val milestoneCoords = listOf(
                                Offset(w * 0.12f, h * 0.85f), // Origin
                                Offset(w * 0.28f, h * 0.76f), // Dewas Bypass
                                Offset(w * 0.42f, h * 0.60f), // Sonkatch
                                Offset(w * 0.54f, h * 0.42f), // Ashta
                                Offset(w * 0.70f, h * 0.27f), // Sehore Toll
                                Offset(w * 0.88f, h * 0.15f)  // Destination
                            )

                            // Draw Milestones
                            milestoneCoords.forEachIndexed { idx, coord ->
                                val isPassed = (trackingState.milestones.getOrNull(idx)?.passed) == true
                                val circleColor = if (isPassed) LunoraEmerald else LunoraGold
                                drawCircle(
                                    color = circleColor,
                                    radius = 7.dp.toPx(),
                                    center = coord
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.dp.toPx(),
                                    center = coord
                                )
                            }

                            // Calculate Cab Position based on tracking progress fraction
                            val fraction = trackingState.progressFraction.coerceIn(0.05f, 0.95f)
                            val t = fraction
                            // Cubic Bezier interpolation: B(t) = (1-t)^3 P0 + 3(1-t)^2 t P1 + 3(1-t) t^2 P2 + t^3 P3
                            val p0 = Offset(w * 0.12f, h * 0.85f)
                            val p1 = Offset(w * 0.35f, h * 0.75f)
                            val p2 = Offset(w * 0.45f, h * 0.35f)
                            val p3 = Offset(w * 0.88f, h * 0.15f)

                            val u = 1f - t
                            val cabX = u * u * u * p0.x + 3 * u * u * t * p1.x + 3 * u * t * t * p2.x + t * t * t * p3.x
                            val cabY = u * u * u * p0.y + 3 * u * u * t * p1.y + 3 * u * t * t * p2.y + t * t * t * p3.y
                            val cabOffset = Offset(cabX, cabY)

                            // Draw pulse radar ring
                            drawCircle(
                                color = LunoraGold.copy(alpha = pulseAlpha),
                                radius = pulseRadius.dp.toPx(),
                                center = cabOffset
                            )

                            // Draw Cab Beacon Outer
                            drawCircle(
                                color = LunoraNavyDark,
                                radius = 14.dp.toPx(),
                                center = cabOffset
                            )
                            // Draw Cab Beacon Inner Gold
                            drawCircle(
                                color = LunoraGold,
                                radius = 10.dp.toPx(),
                                center = cabOffset
                            )
                            // Cab Center Core
                            drawCircle(
                                color = Color.White,
                                radius = 4.dp.toPx(),
                                center = cabOffset
                            )
                        }

                        // Labels for Start and End City on Canvas Map
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        ) {
                            Surface(color = LunoraNavyDark.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "🟢 ${trackingState.origin}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Surface(color = LunoraNavyDark.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "🏁 ${trackingState.destination}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraGold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "GPS coordinates refreshing in real-time. Speed monitored via electronic highway speed cameras.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextMuted
                    )
                }
            }
        }

        // Driver & Vehicle Card with Direct Contact Triggers
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(LunoraNavyDark),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(trackingState.driverName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                                Text("${trackingState.vehiclePlate} • ${trackingState.vehicleModel}", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LunoraGoldLight
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = LunoraGoldDark, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("4.9★", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCallDriverDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("call_driver_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call Driver", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val shareIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "Track my Lunora Cab ride (${trackingState.origin} to ${trackingState.destination}) on NH 47: Vehicle ${trackingState.vehiclePlate}, Driver ${trackingState.driverName} (${trackingState.driverPhone}).")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Live Ride"))
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ShareLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Ride", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Highway Waypoints & Milestones List
        item {
            Text("Route Waypoints & Toll Milestones", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
        }

        items(trackingState.milestones) { milestone ->
            MilestoneItemRow(milestone = milestone)
        }
    }

    // Call Driver Dialog
    if (showCallDriverDialog) {
        AlertDialog(
            onDismissRequest = { showCallDriverDialog = false },
            icon = { Icon(Icons.Default.PhoneInTalk, contentDescription = null, tint = LunoraEmerald, modifier = Modifier.size(32.dp)) },
            title = { Text("Call Driver ${trackingState.driverName}?") },
            text = {
                Text("Direct Contact Number: ${trackingState.driverPhone}\nVehicle: ${trackingState.vehicleModel} (${trackingState.vehiclePlate})")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCallDriverDialog = false
                        try {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${trackingState.driverPhone.replace(" ", "")}"))
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald)
                ) {
                    Text("Dial Number", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallDriverDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TelemetryStat(
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color
) {
    Column {
        Text(title, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = valueColor)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
    }
}

@Composable
fun MilestoneItemRow(milestone: TrackingMilestone) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (milestone.passed) LunoraEmeraldLight else LunoraGoldLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (milestone.passed) Icons.Default.Check else Icons.Default.Timelapse,
                        contentDescription = null,
                        tint = if (milestone.passed) LunoraEmerald else LunoraGoldDark,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(milestone.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                    Text(milestone.description, style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                }
            }

            Surface(
                color = LunoraBg,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = milestone.time,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LunoraNavyDark,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
