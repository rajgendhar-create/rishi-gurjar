package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.example.data.LunoraSampleData
import com.example.data.local.BookingEntity
import com.example.ui.theme.*
import com.example.util.PaymentAndWhatsAppLauncher

/**
 * Room-backed 'Booking Roster' UI Component that displays stored cab bookings
 * including passenger details, route, vehicle (Altica 6-Seater, MG Windsor EV, Swift Dzire),
 * seat numbers, PhonePe UTR, status, and instant WhatsApp return to 9926666309.
 */
@Composable
fun BookingRoster(
    bookings: List<BookingEntity>,
    modifier: Modifier = Modifier,
    title: String = "Live Room SQLite Booking Roster",
    onSendWhatsApp: ((BookingEntity) -> Unit)? = null
) {
    val context = LocalContext.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("booking_roster_component"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                            .background(LunoraNavyDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = LunoraGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Persisted in Room Database • Official Line: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                    }
                }

                Surface(
                    color = LunoraEmeraldLight,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${bookings.size} Booked",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Divider(color = LunoraBorder)

            if (bookings.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.EventSeat,
                        contentDescription = null,
                        tint = LunoraTextMuted,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "No Active Bookings in Roster Yet",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = "Complete your guided seat booking above to record your trip in the Room Roster.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                }
            } else {
                bookings.forEach { booking ->
                    BookingRosterItemCard(
                        booking = booking,
                        onWhatsAppClick = {
                            if (onSendWhatsApp != null) {
                                onSendWhatsApp(booking)
                            } else {
                                PaymentAndWhatsAppLauncher.launchWhatsAppFromBookingEntity(context, booking)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun BookingRosterItemCard(
    booking: BookingEntity,
    onWhatsAppClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, LunoraBorder, RoundedCornerShape(14.dp))
            .testTag("roster_item_${booking.pnr}"),
        color = LunoraBg,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: PNR & Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = LunoraNavyDark,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "PNR: ${booking.pnr}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = LunoraGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                val statusBg = when (booking.bookingStatus.uppercase()) {
                    "CONFIRMED" -> LunoraEmeraldLight
                    "IN_TRANSIT" -> Color(0xFFDBEAFE)
                    "CANCELLED" -> Color(0xFFFEE2E2)
                    else -> LunoraGoldLight
                }
                val statusColor = when (booking.bookingStatus.uppercase()) {
                    "CONFIRMED" -> LunoraEmerald
                    "IN_TRANSIT" -> Color(0xFF1D4ED8)
                    "CANCELLED" -> Color(0xFFDC2626)
                    else -> LunoraNavyDark
                }

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = booking.bookingStatus,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Middle Row: Passenger Name, Mobile & Route
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = LunoraNavyDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${booking.customerName} (${booking.customerMobile})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            tint = LunoraGoldDark,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${booking.routeFrom} → ${booking.routeTo} • ${booking.departureTime}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = LunoraNavyDark
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Car: ${booking.carModel} • ${booking.seatNumbers}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                    Text(
                        text = "Travelers: ${booking.travelerDetailsJson}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextMuted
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
                        text = "UTR: ${booking.phonePeUtr}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF6B21A8),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // WhatsApp Final Touch Return Action Button
            Button(
                onClick = onWhatsAppClick,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("roster_whatsapp_button_${booking.pnr}")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send WhatsApp Return",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Send Automated WhatsApp Return to ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }
    }
}
