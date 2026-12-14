package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Multi-role Android OS Notification Channel & Delivery Helper for Lunora Cab 2.0.
 * Supports Customers (USER), Drivers (DRV-101/102/103), Owners (OWNER), and Broadcast ALL.
 */
object LunoraNotificationHelper {
    private const val TAG = "LunoraNotifications"

    const val CHANNEL_USER_TRIPS = "lunora_user_trips"
    const val CHANNEL_DRIVER_DISPATCH = "lunora_driver_dispatch"
    const val CHANNEL_OWNER_ALERTS = "lunora_owner_alerts"

    private const val PREFS_NAME = "lunora_notification_prefs"
    private const val KEY_DELIVERED_IDS = "delivered_os_notification_ids"
    private const val MAX_TRACKED_IDS = 120

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_USER_TRIPS,
                "Customer Ride & Parcel Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Booking confirmations, driver arrival updates, parcel tracking, and owner announcements."
            },
            NotificationChannel(
                CHANNEL_DRIVER_DISPATCH,
                "Driver Dispatch & Duty Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Assigned seat/charter trips, passenger ratings, and fleet dispatch alerts."
            },
            NotificationChannel(
                CHANNEL_OWNER_ALERTS,
                "Owner Fleet & Revenue Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Live bookings, cancellations, parcel waybills, feedback ratings, and driver telemetry alerts."
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun channelForRole(recipientRole: String): String {
        return when (recipientRole.uppercase()) {
            "OWNER" -> CHANNEL_OWNER_ALERTS
            "DRIVER" -> CHANNEL_DRIVER_DISPATCH
            else -> CHANNEL_USER_TRIPS
        }
    }

    /**
     * Filters out previously seen/delivered IDs and marks new IDs as seen so historical
     * Firestore notifications populate the in-app inbox without re-buzzing the OS tray.
     */
    fun <T> filterUnseenNewNotifications(
        context: Context,
        items: List<T>,
        seedOnly: Boolean,
        idSelector: (T) -> String
    ): List<T> {
        if (items.isEmpty()) return emptyList()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getStringSet(KEY_DELIVERED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val unseen = items.filter { id ->
            val key = idSelector(id)
            key.isNotBlank() && key !in stored
        }
        val nextSet = (stored + items.mapNotNull { item ->
            idSelector(item).takeIf { it.isNotBlank() }
        }).toList().takeLast(MAX_TRACKED_IDS).toSet()
        prefs.edit().putStringSet(KEY_DELIVERED_IDS, nextSet).apply()
        return if (seedOnly) emptyList() else unseen
    }

    fun showLocalNotification(
        context: Context,
        notificationId: String,
        recipientRole: String,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            Log.d(TAG, "POST_NOTIFICATIONS permission not granted; showing in-app inbox only.")
            return
        }
        try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_notification_inbox", true)
            }
            val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId.hashCode(),
                launchIntent,
                pendingIntentFlags
            )

            val builder = NotificationCompat.Builder(context, channelForRole(recipientRole))
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title.ifBlank { "Lunora Cab 2.0" })
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            NotificationManagerCompat.from(context).notify(notificationId.hashCode(), builder.build())
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification blocked by OS permission check", se)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post local notification", e)
        }
    }
}
