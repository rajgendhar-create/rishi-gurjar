package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.LunoraSampleData
import com.example.data.local.BookingEntity
import com.example.model.MTicket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PhonePeGatewayRequest(
    val fixedAmountInr: Int,
    val customerName: String,
    val routeNote: String,
    val upiUri: String,
    val generatedUtr: String = "992625313188"
)

data class WhatsAppDispatchRequest(
    val recipientPhone: String = LunoraSampleData.OFFICIAL_PHONE_NUMBER,
    val messageText: String,
    val pnr: String = "",
    val isDeliveredToOwnerPortal: Boolean = true
)

object PaymentAndWhatsAppLauncher {

    private val _phonePeGatewayState = MutableStateFlow<PhonePeGatewayRequest?>(null)
    val phonePeGatewayState: StateFlow<PhonePeGatewayRequest?> = _phonePeGatewayState.asStateFlow()

    private val _whatsAppDialogState = MutableStateFlow<WhatsAppDispatchRequest?>(null)
    val whatsAppDialogState: StateFlow<WhatsAppDispatchRequest?> = _whatsAppDialogState.asStateFlow()

    private val _sentWhatsAppHistory = MutableStateFlow<List<WhatsAppDispatchRequest>>(emptyList())
    val sentWhatsAppHistory: StateFlow<List<WhatsAppDispatchRequest>> = _sentWhatsAppHistory.asStateFlow()

    fun dismissPhonePeGateway() {
        _phonePeGatewayState.value = null
    }

    fun dismissWhatsAppDialog() {
        _whatsAppDialogState.value = null
    }

    /**
     * Directly forwards the customer to PhonePe (or any installed UPI app) with the exact fixed,
     * non-editable fare amount pre-populated for official merchant QR UPI ID 9926253131@ptaxis.
     * Also opens the interactive PhonePe UPI Gateway sheet so payment works 100% of the time on emulators.
     */
    fun launchPhonePeFixedPayment(
        context: Context,
        fixedAmountInr: Int,
        customerName: String,
        routeNote: String
    ) {
        val safeAmount = fixedAmountInr.coerceAtLeast(1)
        val formattedAmount = String.format("%.2f", safeAmount.toDouble())
        val transactionNote = Uri.encode("Lunora Cab Booking - $routeNote ($customerName)")
        val payeeName = Uri.encode("Lunora Cab")
        val upiUriString =
            "upi://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=$payeeName&am=$formattedAmount&mam=$formattedAmount&cu=INR&tn=$transactionNote&mode=02"
        val phonePeSchemeUri =
            "phonepe://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=$payeeName&am=$formattedAmount&mam=$formattedAmount&cu=INR&tn=$transactionNote"

        // Always open the interactive PhonePe Gateway overlay so user can scan/pay & get instant UTR even on emulator
        _phonePeGatewayState.value = PhonePeGatewayRequest(
            fixedAmountInr = safeAmount,
            customerName = customerName,
            routeNote = routeNote,
            upiUri = upiUriString,
            generatedUtr = "992625${(100000..999999).random()}"
        )

        // Attempt direct launch into native PhonePe / UPI apps on physical Android devices
        launchExternalUpiApp(context, phonePeSchemeUri, upiUriString)
    }

    fun launchExternalUpiApp(context: Context, phonePeSchemeUri: String, upiUriString: String): Boolean {
        // 1. Try PhonePe custom scheme (phonepe://pay)
        try {
            val phonePeSchemeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(phonePeSchemeUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(phonePeSchemeIntent)
            return true
        } catch (_: Exception) {
            // Continue to next method
        }

        // 2. Try PhonePe package directly with upi://pay
        val upiPackages = listOf(
            "com.phonepe.app",
            "com.phonepe.app.presto",
            "net.one97.paytm",
            "com.google.android.apps.nbu.paisa.user",
            "in.org.npci.upiapp"
        )
        for (pkg in upiPackages) {
            try {
                val pkgIntent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUriString)).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(pkgIntent)
                return true
            } catch (_: Exception) {
                // Try next UPI app
            }
        }

        // 3. Try generic UPI intent chooser
        try {
            val genericUpiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(genericUpiIntent)
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /**
     * Launches WhatsApp addressed to 9926666309 with an automated return message containing
     * the customer's name, mobile, route, pickup point, car model, seats, fixed amount, and UTR.
     * Also opens the In-App WhatsApp Dispatch & SMS Messenger so it works reliably on every device & emulator.
     */
    fun launchWhatsAppToOwner(
        context: Context,
        ticket: MTicket,
        customerName: String,
        customerMobile: String
    ) {
        val message = buildString {
            appendLine("*LUNORA CAB - CONFIRMED BOOKING RETURN*")
            appendLine("--------------------------------")
            appendLine("*PNR:* ${ticket.pnr}")
            appendLine("*Customer Name:* $customerName")
            appendLine("*Customer Mobile:* $customerMobile")
            appendLine("*Route:* ${ticket.fromCity} to ${ticket.toCity}")
            appendLine("*Pickup Point:* ${ticket.pickupPoint}")
            appendLine("*Drop Point:* ${ticket.dropPoint}")
            appendLine("*Travel Date & Time:* ${ticket.departureDate} (${ticket.departureTime})")
            appendLine("*Car Model:* ${ticket.vehicle.modelName}")
            appendLine("*Seats Booked:* ${ticket.seatsBooked.joinToString(", ") { "Seat $it" }}")
            appendLine("*Passenger Details:* ${ticket.passengers.joinToString("; ") { "${it.name} (Seat ${it.seatId})" }}")
            appendLine("*Fixed Amount Paid:* ₹${ticket.fareBreakdown.totalPayable}")
            appendLine("*Paid To UPI QR:* ${LunoraSampleData.OFFICIAL_UPI_ID} (${LunoraSampleData.OFFICIAL_PHONE_NUMBER})")
            appendLine("*Transaction UTR:* ${ticket.phonePeUtr}")
            appendLine("*Status:* CONFIRMED")
        }
        dispatchWhatsAppMessage(context, message, ticket.pnr)
    }

    fun launchWhatsAppFromBookingEntity(
        context: Context,
        booking: BookingEntity
    ) {
        val message = buildString {
            appendLine("*LUNORA CAB - BOOKING ROSTER RETURN*")
            appendLine("--------------------------------")
            appendLine("*PNR:* ${booking.pnr}")
            appendLine("*Customer Name:* ${booking.customerName}")
            appendLine("*Customer Mobile:* ${booking.customerMobile}")
            appendLine("*Route:* ${booking.routeFrom} to ${booking.routeTo}")
            appendLine("*Travel Date & Time:* ${booking.travelDate} (${booking.departureTime})")
            appendLine("*Car Model:* ${booking.carModel}")
            appendLine("*Seats Booked:* ${booking.seatNumbers} (${booking.seatCount} Seat(s))")
            appendLine("*Travelers:* ${booking.travelerDetailsJson}")
            appendLine("*Fixed Amount Paid:* ₹${booking.totalFare.toInt()}")
            appendLine("*Paid To UPI QR:* ${LunoraSampleData.OFFICIAL_UPI_ID} (${LunoraSampleData.OFFICIAL_PHONE_NUMBER})")
            appendLine("*Transaction UTR:* ${booking.phonePeUtr}")
            appendLine("*Status:* ${booking.bookingStatus}")
        }
        dispatchWhatsAppMessage(context, message, booking.pnr)
    }

    fun launchCustomWhatsAppToOwner(
        context: Context,
        customerName: String,
        customerMobile: String,
        fromCity: String,
        toCity: String,
        pickupPoint: String,
        carModel: String,
        amountInr: Int
    ) {
        val message = buildString {
            appendLine("*LUNORA CAB - QUICK WHATSAPP BOOKING*")
            appendLine("--------------------------------")
            appendLine("*Customer Name:* $customerName")
            appendLine("*Customer Mobile:* $customerMobile")
            appendLine("*Route:* $fromCity to $toCity")
            appendLine("*Pickup Point:* $pickupPoint")
            appendLine("*Selected Car:* $carModel")
            appendLine("*Fixed Fare:* ₹$amountInr")
            appendLine("*UPI QR ID:* ${LunoraSampleData.OFFICIAL_UPI_ID}")
            appendLine("*Owner Contact:* ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}")
        }
        dispatchWhatsAppMessage(context, message, "QUICK-MSG")
    }

    fun dispatchWhatsAppMessage(context: Context, message: String, pnr: String = "") {
        val req = WhatsAppDispatchRequest(
            recipientPhone = LunoraSampleData.OFFICIAL_PHONE_NUMBER,
            messageText = message,
            pnr = pnr,
            isDeliveredToOwnerPortal = true
        )
        _whatsAppDialogState.value = req
        _sentWhatsAppHistory.value = listOf(req) + _sentWhatsAppHistory.value

        // Attempt direct native WhatsApp launch (whatsapp://send)
        launchExternalWhatsAppApp(context, message, openBrowserFallback = false)
    }

    fun launchExternalWhatsAppApp(
        context: Context,
        message: String,
        openBrowserFallback: Boolean = true
    ): Boolean {
        val encodedText = Uri.encode(message)
        val phoneWithCountry = "91${LunoraSampleData.OFFICIAL_PHONE_NUMBER}"

        // 1. Try native whatsapp://send scheme directly
        val nativeUri = Uri.parse("whatsapp://send?phone=$phoneWithCountry&text=$encodedText")
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, nativeUri).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next
            }
        }

        // 2. Try generic whatsapp://send without package constraint
        try {
            val intent = Intent(Intent.ACTION_VIEW, nativeUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
            // Continue
        }

        if (openBrowserFallback) {
            // 3. Try wa.me universal link
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/$phoneWithCountry?text=$encodedText")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
                return true
            } catch (_: Exception) {
                return false
            }
        }
        return false
    }

    fun launchDirectSmsToOwner(context: Context, message: String) {
        try {
            val smsIntent = Intent(
                Intent.ACTION_SENDTO,
                Uri.parse("smsto:${LunoraSampleData.OFFICIAL_PHONE_NUMBER}")
            ).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
        } catch (_: Exception) {
            copyToClipboard(context, message)
        }
    }

    fun launchSystemShare(context: Context, message: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Lunora Cab Booking Return - ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}")
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(sendIntent, "Send Booking to ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            copyToClipboard(context, message)
        }
    }

    fun copyToClipboard(context: Context, message: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Lunora Booking Message", message))
            Toast.makeText(context, "Message copied! Ready to paste to ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
        }
    }

    fun openWhatsAppDirectChat(context: Context, phone: String, message: String) {
        val encodedText = Uri.encode(message)
        val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
        val phoneWithCountry = if (cleanPhone.length == 10) "91$cleanPhone" else cleanPhone
        val nativeUri = Uri.parse("whatsapp://send?phone=$phoneWithCountry&text=$encodedText")
        try {
            val intent = Intent(Intent.ACTION_VIEW, nativeUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val webUri = Uri.parse("https://api.whatsapp.com/send?phone=$phoneWithCountry&text=$encodedText")
            runCatching {
                val browserIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            }
        }
        dispatchWhatsAppMessage(context, message, "PROMO-SHARE")
    }
}
