package app.mnemo.platform

import android.app.Activity
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The visible activity, needed to show the Google account picker. Set by MainActivity. */
var currentActivity: WeakReference<Activity>? = null

actual object Cloud {
    /** Firestore documents max out at 1 MiB; the gzipped snapshot is split into pieces below that. */
    private const val CHUNK = 700_000

    /**
     * Pieces written per batch. Firestore refuses a request over 10 MiB, so one batch holding the
     * whole snapshot failed every upload once a collection grew past that (audit N5). Eight
     * pieces stay near 5.6 MB.
     */
    private const val CHUNKS_PER_BATCH = 8

    /** Writes [parts] as `chunk_<i>` documents under [collection], [CHUNKS_PER_BATCH] per batch. */
    private suspend fun writeParts(
        collection: com.google.firebase.firestore.CollectionReference,
        parts: List<String>,
        extra: Map<String, Any> = emptyMap(),
    ) {
        parts.withIndex().chunked(CHUNKS_PER_BATCH).forEach { group ->
            val batch = db().batch()
            group.forEach { (i, p) -> batch.set(collection.document("chunk_$i"), mapOf("data" to p) + extra) }
            batch.commit().await()
        }
    }

    private fun res(name: String): String? {
        val ctx = appContext
        val id = ctx.resources.getIdentifier(name, "string", ctx.packageName)
        return if (id == 0) null else ctx.getString(id)
    }

    private val app: FirebaseApp? by lazy {
        if (res("google_app_id") == null) null else FirebaseApp.getApps(appContext).firstOrNull() ?: FirebaseApp.initializeApp(appContext)
    }

    actual val supported: Boolean get() = app != null && res("default_web_client_id") != null

    private fun auth(): FirebaseAuth? = app?.let { FirebaseAuth.getInstance(it) }

    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance(app!!)

    private fun userRef(): DocumentReference {
        val uid = auth()?.currentUser?.uid ?: error("Not signed in")
        return db().collection("users").document(uid)
    }

    actual fun userEmail(): String? = auth()?.currentUser?.email

    actual suspend fun signIn(): Result<String> =
        runCatching {
            val activity = currentActivity?.get() ?: error("App is not open")
            val webClientId = res("default_web_client_id") ?: error("Sync is not set up in this build")
            val request =
                GetCredentialRequest
                    .Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                    .build()
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            check(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                "Unexpected sign-in result"
            }
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val result = auth()!!.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            result.user?.email ?: "signed in"
        }

    actual suspend fun signOut() {
        auth()?.signOut()
        runCatching {
            currentActivity?.get()?.let {
                CredentialManager
                    .create(
                        it,
                    ).clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
            }
        }
    }

    private fun meta() = userRef().collection("sync").document("meta")

    actual fun isOffline(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.take(8).any {
            (it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.UNAVAILABLE) ||
                it is java.net.UnknownHostException
        }

    actual suspend fun remoteHash(): String? = meta().get(Source.SERVER).await().getString("hash")

    /** Gzipped, base64 and cut into pieces that fit a Firestore document. */
    private fun pack(json: String): List<String> {
        val gz = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(json.encodeToByteArray()) } }.toByteArray()
        return Base64.encodeToString(gz, Base64.NO_WRAP).chunked(CHUNK)
    }

    private fun unpack(parts: List<String>): String {
        val bytes = Base64.decode(parts.joinToString(""), Base64.NO_WRAP)
        return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().decodeToString() }
    }

    /** Thrown when the pieces read belong to two different uploads (one landed while reading). */
    private class MixedSnapshot : Exception("The cloud copy changed while it was being read")

    /**
     * The [chunks] pieces of a snapshot. Each piece carries the hash of the upload it belongs to
     * (pieces from before that have none and are taken as they are); a piece from another upload
     * means one landed between reading the meta and the pieces, and gluing them gave a corrupt
     * gzip that failed the whole sync.
     */
    private suspend fun readParts(
        collection: com.google.firebase.firestore.CollectionReference,
        chunks: Int,
        hash: String?,
    ): List<String>? =
        (0 until chunks).map { i ->
            val doc =
                collection
                    .document("chunk_$i")
                    .get(Source.SERVER)
                    .await()
            val of = doc.getString("hash")
            if (hash != null && of != null && of != hash) throw MixedSnapshot()
            doc.getString("data") ?: return null
        }

    actual suspend fun downloadSnapshot(): Pair<String, String>? {
        repeat(3) {
            val m = meta().get(Source.SERVER).await()
            val hash = m.getString("hash") ?: return null
            val chunks = (m.getLong("chunks") ?: return null).toInt()
            try {
                val parts = readParts(userRef().collection("sync"), chunks, hash) ?: return null
                return unpack(parts) to hash
            } catch (_: MixedSnapshot) {
                // The other phone just uploaded: read the new one.
            }
        }
        throw MixedSnapshot()
    }

    private fun history() = userRef().collection("history")

    actual suspend fun listHistory(): List<String> =
        history()
            .get(Source.SERVER)
            .await()
            .documents
            .map { it.id }
            .sortedDescending()

    actual suspend fun saveHistory(
        day: String,
        json: String,
    ) {
        val parts = pack(json)
        val doc = history().document(day)
        // The pieces first, then the document that says how many to read.
        writeParts(doc.collection("parts"), parts)
        doc.set(mapOf("chunks" to parts.size, "updatedAt" to System.currentTimeMillis())).await()
    }

    actual suspend fun loadHistory(day: String): String? {
        val doc = history().document(day)
        val chunks = (doc.get(Source.SERVER).await().getLong("chunks") ?: return null).toInt()
        return readParts(doc.collection("parts"), chunks, hash = null)?.let(::unpack)
    }

    actual suspend fun deleteHistory(day: String) {
        val doc = history().document(day)
        val batch = db().batch()
        doc
            .collection("parts")
            .get(Source.SERVER)
            .await()
            .documents
            .forEach { batch.delete(it.reference) }
        batch.delete(doc)
        batch.commit().await()
    }

    actual suspend fun uploadSnapshot(
        json: String,
        hash: String,
    ) {
        val parts = pack(json)
        // The pieces first, in batches small enough for Firestore, then the meta that points readers
        // at them. A reader meanwhile sees pieces of another upload by their hash and reads again
        // (readParts). An upload that stops half way leaves mixed pieces that readers refuse the
        // same way, until the next upload completes; nothing wrong is ever merged.
        writeParts(userRef().collection("sync"), parts, mapOf("hash" to hash))
        val batch = db().batch()
        batch.set(meta(), mapOf("hash" to hash, "chunks" to parts.size, "updatedAt" to System.currentTimeMillis()))
        // A top-level user document, so tools (the daily quiz task) can find the account.
        batch.set(userRef(), mapOf("email" to userEmail(), "updatedAt" to System.currentTimeMillis()))
        batch.commit().await()
    }

    actual suspend fun readDoc(
        collection: String,
        id: String,
    ): String? =
        userRef()
            .collection(collection)
            .document(id)
            .get(Source.SERVER)
            .await()
            .getString("json")

    actual suspend fun writeDoc(
        collection: String,
        id: String,
        json: String,
    ) {
        userRef()
            .collection(collection)
            .document(id)
            .set(mapOf("json" to json, "updatedAt" to System.currentTimeMillis()))
            .await()
    }

    actual fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
