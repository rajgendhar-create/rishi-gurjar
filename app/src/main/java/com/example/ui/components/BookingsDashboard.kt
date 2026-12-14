package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudBookingDoc
import com.example.data.cloud.LunoraCloudRepository
import com.example.data.local.BookingEntity
import com.example.ui.theme.LunoraBorder
import com.example.ui.theme.LunoraEmerald
import com.example.ui.theme.LunoraEmeraldLight
import com.example.ui.theme.LunoraGold
import com.example.ui.theme.LunoraNavyDark
import com.example.ui.theme.LunoraTextSecondary
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Locale

sealed interface BookingsDashboardUiState {
    data object Loading : BookingsDashboardUiState
    data class Success(val rides: List<UpcomingRideItem>) : BookingsDashboardUiState
    data class Error(val message: String) : BookingsDashboardUiState
}

data class UpcomingRideItem(
    val id: String,
    val pnr: String,
    val routeFrom: String,
    val routeTo: String,
    val pickupPoint: String,
    val travelDate: String,
    val departureTime: String,
    val carModel: String,
    val seatCount: Int,
    val seatNumbers: String,
    val totalFare: Double,
    val bookingStatus: String,
    val timestampLabel: String
)

/**
 * Real-time upcoming rides dashboard backed by [LunoraCloudRepository.observeUpcomingUserBookings]
 * with automatic offline/Room fallback merging deduplicated by PNR.
 */
@Composable
fun BookingsDashboard(
    bookingsRepository: LunoraCloudRepository,
    localFallbackBookings: List<BookingEntity> = emptyList(),
    onTrackRide: (String) -> Unit = {},
    onCancelRide: (String) -> Unit = {},
    onBookNewRide: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val cloudStateFlow = remember(bookingsRepository) {
        bookingsRepository.observeUpcomingUserBookings()
            .map<List<CloudBookingDoc>, BookingsDashboardUiState> { cloudList ->
                val items = cloudList.map { doc ->
                    val tsLabel = doc.createdAt?.toDate()?.let { dateFormatter.format(it) }.orEmpty()
                    UpcomingRideItem(
                        id = doc.id.ifBlank { doc.pnr },
                        pnr = doc.pnr,
                        routeFrom = doc.routeFrom.ifBlank { "Indore" },
                        routeTo = doc.routeTo.ifBlank { "Bhopal" },
                        pickupPoint = doc.pickupPoint,
                        travelDate = doc.travelDate.ifBlank { "Scheduled" },
                        departureTime = doc.departureTime.ifBlank { "Upcoming" },
                        carModel = doc.carModel.ifBlank { "Lunora Official Cab" },
                        seatCount = doc.seatCount.coerceAtLeast(1),
                        seatNumbers = doc.seatNumbers.ifBlank { "${doc.seatCount} Seat(s)" },
                        totalFare = doc.totalFare,
                        bookingStatus = doc.bookingStatus,
                        timestampLabel = tsLabel
                    )
                }
                BookingsDashboardUiState.Success(items)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(BookingsDashboardUiState.Error(rootError.localizedMessage ?: "Failed to load upcoming rides"))
            }
    }

    val cloudState by cloudStateFlow.collectAsStateWithLifecycle(initialValue = BookingsDashboardUiState.Loading)

    val mergedRides = remember(cloudState, localFallbackBookings) {
        val cloudRides = (cloudState as? BookingsDashboardUiState.Success)?.rides.orEmpty()
        val seenPnrs = cloudRides.map { it.pnr }.filter { it.isNotBlank() }.toSet()
        val localUpcoming = localFallbackBookings
            .filter { it.bookingStatus == "CONFIRMED" || it.bookingStatus == "IN_TRANSIT" }
            .filter { it.pnr !in seenPnrs }
            .map { local ->
                UpcomingRideItem(
                    id = local.pnr,
                    pnr = local.pnr,
                    routeFrom = local.routeFrom,
                    routeTo = local.routeTo,
                    pickupPoint = "",
                    travelDate = local.travelDate.ifBlank { "Scheduled" },
                    departureTime = local.departureTime.ifBlank { "Upcoming" },
                    carModel = local.carModel,
                    seatCount = local.seatCount.coerceAtLeast(1),
                    seatNumbers = local.seatNumbers,
                    totalFare = local.totalFare,
                    bookingStatus = local.bookingStatus,
                    timestampLabel = ""
                )
            }
        cloudRides + localUpcoming
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LunoraBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("bookings_dashboard")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = LunoraNavyDark,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Upcoming Rides Dashboard",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Real-time Firestore bookings & seat locks",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Surface(
                    color = LunoraNavyDark,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${mergedRides.size} Active",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            when {
                cloudState is BookingsDashboardUiState.Loading && mergedRides.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = LunoraNavyDark
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Loading your upcoming rides...",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraTextSecondary
                        )
                    }
                }

                cloudState is BookingsDashboardUiState.Error && mergedRides.isEmpty() -> {
                    Surface(
                        color = Color(0xFFFEE2E2),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = (cloudState as BookingsDashboardUiState.Error).message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF991B1B),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                mergedRides.isEmpty() -> {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No upcoming rides booked yet.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                            Button(
                                onClick = onBookNewRide,
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("bookings_dashboard_book_cta")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventSeat,
                                    contentDescription = null,
                                    tint = LunoraGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Book an Official Cab", color = LunoraGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                else -> {
                    mergedRides.forEach { ride ->
                        UpcomingRideCard(
                            ride = ride,
                            onTrackRide = { onTrackRide(ride.pnr) },
                            onCancelRide = { onCancelRide(ride.pnr) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingRideCard(
    ride: UpcomingRideItem,
    onTrackRide: () -> Unit,
    onCancelRide: () -> Unit
) {
    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LunoraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("upcoming_ride_card_${ride.pnr}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Route,
                        contentDescription = null,
                        tint = LunoraNavyDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${ride.routeFrom} → ${ride.routeTo}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = LunoraEmeraldLight,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = ride.bookingStatus,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraEmerald,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = LunoraTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${ride.travelDate} • ${ride.departureTime}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LunoraNavyDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventSeat,
                        contentDescription = null,
                        tint = LunoraEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${ride.seatCount} Seat(s) (${ride.seatNumbers})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraEmerald
                    )
                }
            }

            if (ride.pickupPoint.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = LunoraTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Pickup: ${ride.pickupPoint}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = LunoraBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${ride.carModel} • PNR ${ride.pnr}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                    Text(
                        text = buildString {
                            append("Fare: ₹${ride.totalFare.toInt()}")
                            if (ride.timestampLabel.isNotBlank()) {
                                append(" • Booked ${ride.timestampLabel}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTrackRide,
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("upcoming_ride_track_btn_${ride.pnr}")
                ) {
                    Text("Track Live", fontSize = 12.sp, color = LunoraGold, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onCancelRide,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("upcoming_ride_cancel_btn_${ride.pnr}")
                ) {
                    Text("Cancel", fontSize = 12.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
