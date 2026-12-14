package com.example.base

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
abstract class FirestoreEmulatorTestBase {

    protected lateinit var firestore: FirebaseFirestore
    protected lateinit var auth: FirebaseAuth
    protected lateinit var databaseId: String

    @Before
    open fun setUpFirebase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resId = context.resources.getIdentifier("firestore_database_id", "string", context.packageName)
        databaseId = if (resId != 0) context.getString(resId) else "demo-database"

        val existingApp = FirebaseApp.getApps(context).firstOrNull { it.name == EMULATOR_APP_NAME }
        val app = existingApp ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApplicationId("1:999999999999:android:emulator00000000")
                .setProjectId(PROJECT_ID)
                .setApiKey("fake-api-key-for-emulator")
                .build(),
            EMULATOR_APP_NAME
        ).also { newApp ->
            val newFirestore = FirebaseFirestore.getInstance(newApp, databaseId)
            newFirestore.useEmulator(EMULATOR_HOST, FIRESTORE_PORT)
            newFirestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()

            val newAuth = FirebaseAuth.getInstance(newApp)
            newAuth.useEmulator(EMULATOR_HOST, AUTH_PORT)
        }

        firestore = FirebaseFirestore.getInstance(app, databaseId)
        auth = FirebaseAuth.getInstance(app)
    }

    @After
    open fun tearDownFirebase() {
        auth.signOut()
    }

    protected suspend fun signInTestUser(
        email: String,
        markEmailVerified: Boolean = email.lowercase() in OWNER_EMAILS
    ): String = withContext(Dispatchers.IO) {
        withTimeout(AUTH_TIMEOUT_MS) {
            val result = try {
                auth.signInWithEmailAndPassword(email, DEFAULT_PASSWORD).await()
            } catch (signInErr: Exception) {
                try {
                    auth.createUserWithEmailAndPassword(email, DEFAULT_PASSWORD).await()
                } catch (collision: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                    resetEmulatorAccountPassword(email, DEFAULT_PASSWORD)
                    auth.signInWithEmailAndPassword(email, DEFAULT_PASSWORD).await()
                }
            }
            val user = checkNotNull(result.user) { "User auth failed" }
            if (markEmailVerified && !user.isEmailVerified) {
                verifyEmailInAuthEmulator(user.uid)
                user.reload().await()
                user.getIdToken(true).await()
            }
            user.uid
        }
    }

    private fun resetEmulatorAccountPassword(email: String, password: String) {
        val lookupUrl = java.net.URL("http://$EMULATOR_HOST:$AUTH_PORT/identitytoolkit.googleapis.com/v1/projects/$PROJECT_ID/accounts:lookup")
        val lookupConn = (lookupUrl.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 2500
            readTimeout = 2500
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer owner")
        }
        val uid = try {
            lookupConn.outputStream.use { it.write("""{"email":["$email"]}""".toByteArray(Charsets.UTF_8)) }
            val resp = lookupConn.inputStream.bufferedReader().readText()
            Regex(""""localId"\s*:\s*"([^"]+)"""").find(resp)?.groupValues?.getOrNull(1)
        } finally {
            lookupConn.disconnect()
        } ?: return

        val updateUrl = java.net.URL("http://$EMULATOR_HOST:$AUTH_PORT/identitytoolkit.googleapis.com/v1/projects/$PROJECT_ID/accounts:update")
        val updateConn = (updateUrl.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 2500
            readTimeout = 2500
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer owner")
        }
        try {
            updateConn.outputStream.use {
                it.write("""{"localId":"$uid","password":"$password"}""".toByteArray(Charsets.UTF_8))
            }
            updateConn.responseCode
        } finally {
            updateConn.disconnect()
        }
    }

    private fun verifyEmailInAuthEmulator(uid: String) {
        val url = java.net.URL("http://$EMULATOR_HOST:$AUTH_PORT/identitytoolkit.googleapis.com/v1/projects/$PROJECT_ID/accounts:update")
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 2500
            readTimeout = 2500
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer owner")
        }
        try {
            val body = """{"localId":"$uid","emailVerified":true}"""
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    protected fun Throwable.unwrapFirestoreException(): FirebaseFirestoreException? {
        var current: Throwable? = this
        while (current != null) {
            if (current is FirebaseFirestoreException) return current
            current = current.cause
        }
        return null
    }

    private companion object {
        const val EMULATOR_APP_NAME = "lunora-emulator"
        const val EMULATOR_HOST = "127.0.0.1"
        const val FIRESTORE_PORT = 8085
        const val AUTH_PORT = 9099
        const val PROJECT_ID = "demo-no-project"
        const val DEFAULT_PASSWORD = "password123"
        const val AUTH_TIMEOUT_MS = 5000L
        val OWNER_EMAILS = setOf(
            "rajgendhar@gmail.com",
            "raigendhar@gmail.com",
            "rg6792490@gmail.com",
            "admin@lunoracab.com"
        )
    }
}
