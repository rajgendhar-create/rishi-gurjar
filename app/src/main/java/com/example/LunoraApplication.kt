package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.util.LunoraNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

data class FirebaseSdkConfigStatus(
    val isInitialized: Boolean,
    val projectId: String,
    val applicationId: String,
    val apiKeyMapped: Boolean,
    val maskedApiKey: String,
    val firestoreDatabaseId: String,
    val recaptchaSiteKeyMapped: Boolean
)

/**
 * Application class that initializes core Firebase dependencies (FirebaseApp with verified
 * google-services.json API key mapping, named Cloud Firestore offline persistence, Auth, and
 * notification channels) and prepares lazy Vertex AI & Google AI service instances ready for
 * injection into ViewModels.
 *
 * NOTE: Per Firebase AI Logic App Check contract, FirebaseAppCheck is configured in
 * MainActivity.onCreate(savedInstanceState) via configureAppCheck(this, intent) so launch
 * intent debug tokens (FIREBASE_APPCHECK_DEBUG_TOKEN) are persisted synchronously before
 * DebugAppCheckProviderFactory / PlayIntegrityAppCheckProviderFactory / RecaptchaAppCheckProviderFactory runs.
 */
class LunoraApplication : Application() {

    /**
     * Lazy Vertex AI service instance (`GenerativeBackend.agentPlatform()`) prepared for ViewModel injection.
     */
    val vertexAiService: FirebaseAI by lazy {
        Firebase.ai(backend = GenerativeBackend.agentPlatform())
    }

    /**
     * Lazy Google AI Developer service instance (`GenerativeBackend.googleAI()`) prepared for ViewModel injection.
     */
    val googleAiService: FirebaseAI by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        val status = verifyAndReinitializeFirebaseConfig(this)
        Log.d(
            TAG,
            "LunoraApplication initialized: project=${status.projectId}, " +
                "apiKeyMapped=${status.apiKeyMapped} (${status.maskedApiKey}), " +
                "db=${status.firestoreDatabaseId}"
        )
        runCatching {
            LunoraNotificationHelper.ensureChannels(this)
        }.onFailure { e ->
            Log.w(TAG, "Notification channel setup skipped in current environment: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "LunoraApplication"
        private const val OFFLINE_CACHE_SIZE_BYTES = 100L * 1024L * 1024L

        @Volatile
        var instance: LunoraApplication? = null
            private set

        fun provideVertexAiService(context: Context? = null): FirebaseAI {
            val app = (context?.applicationContext as? LunoraApplication) ?: instance
            return app?.vertexAiService ?: Firebase.ai(backend = GenerativeBackend.agentPlatform())
        }

        fun provideGoogleAiService(context: Context? = null): FirebaseAI {
            val app = (context?.applicationContext as? LunoraApplication) ?: instance
            return app?.googleAiService ?: Firebase.ai(backend = GenerativeBackend.googleAI())
        }

        fun readGoogleServicesResource(context: Context, resName: String, fallback: String = ""): String {
            return try {
                val resId = context.resources.getIdentifier(resName, "string", context.packageName)
                if (resId != 0) context.getString(resId).trim() else fallback
            } catch (_: Exception) {
                fallback
            }
        }

        fun maskApiKey(apiKey: String): String {
            val clean = apiKey.trim()
            if (clean.length < 10) return if (clean.isEmpty()) "UNMAPPED" else "MAPPED"
            return "${clean.take(6)}...${clean.takeLast(4)}"
        }

        /**
         * Verifies that [FirebaseApp] is initialized with the API key, application ID, and project ID
         * generated from `app/google-services.json`, and pre-warms Firestore & Auth dependencies.
         */
        @Synchronized
        fun verifyAndReinitializeFirebaseConfig(context: Context): FirebaseSdkConfigStatus {
            val appContext = context.applicationContext ?: context
            val mappedApiKey = readGoogleServicesResource(appContext, "google_api_key")
            val mappedAppId = readGoogleServicesResource(appContext, "google_app_id")
            val mappedProjectId = readGoogleServicesResource(
                appContext,
                "project_id",
                "gen-lang-client-0988071451"
            )
            val mappedStorageBucket = readGoogleServicesResource(appContext, "google_storage_bucket")
            val mappedSenderId = readGoogleServicesResource(appContext, "gcm_defaultSenderId")
            val firestoreDbId = readGoogleServicesResource(
                appContext,
                "firestore_database_id",
                "ai-studio-android-lunoraca-e2d9acb6-d8c9-4bec-aaea-649eaebb64bc"
            )
            val recaptchaKey = readGoogleServicesResource(appContext, "recaptcha_site_key")

            var activeApp: FirebaseApp? = null
            try {
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    activeApp = FirebaseApp.initializeApp(appContext)
                    if (activeApp == null && mappedApiKey.isNotBlank() && mappedAppId.isNotBlank()) {
                        val options = FirebaseOptions.Builder()
                            .setApiKey(mappedApiKey)
                            .setApplicationId(mappedAppId)
                            .setProjectId(mappedProjectId)
                            .apply {
                                if (mappedStorageBucket.isNotBlank()) setStorageBucket(mappedStorageBucket)
                                if (mappedSenderId.isNotBlank()) setGcmSenderId(mappedSenderId)
                            }
                            .build()
                        activeApp = FirebaseApp.initializeApp(appContext, options)
                    }
                } else {
                    activeApp = FirebaseApp.getInstance()
                }

                // Warm named Firestore instance & Auth singleton safely when not using emulator in unit tests
                if (activeApp != null && activeApp.options.apiKey != "fake-api-key-for-emulator") {
                    runCatching {
                        val firestore = FirebaseFirestore.getInstance(activeApp, firestoreDbId)
                        firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(OFFLINE_CACHE_SIZE_BYTES)
                                    .build()
                            )
                            .build()
                    }
                    runCatching {
                        FirebaseAuth.getInstance(activeApp)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error verifying FirebaseApp initialization", e)
            }

            val resolvedApiKey = activeApp?.options?.apiKey?.takeIf { it.isNotBlank() } ?: mappedApiKey
            val resolvedProjectId = activeApp?.options?.projectId?.takeIf { it.isNotBlank() } ?: mappedProjectId
            val resolvedAppId = activeApp?.options?.applicationId?.takeIf { it.isNotBlank() } ?: mappedAppId

            return FirebaseSdkConfigStatus(
                isInitialized = activeApp != null,
                projectId = resolvedProjectId,
                applicationId = resolvedAppId,
                apiKeyMapped = resolvedApiKey.isNotBlank(),
                maskedApiKey = maskApiKey(resolvedApiKey),
                firestoreDatabaseId = firestoreDbId,
                recaptchaSiteKeyMapped = recaptchaKey.isNotBlank()
            )
        }
    }
}
