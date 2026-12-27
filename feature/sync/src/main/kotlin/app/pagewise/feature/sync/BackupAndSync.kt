package app.pagewise.feature.sync

import android.content.Context
import android.net.Uri
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.BackupPayload
import app.pagewise.core.model.SyncProviderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.OutputStreamWriter
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pluggable sync provider contract so WebDAV, Google Drive appData, KOSync,
 * and future providers share one deterministic merge path.
 */
interface SyncProvider {
    val type: SyncProviderType
    suspend fun pushBackup(payload: BackupPayload): Result<Unit>
    suspend fun pullBackup(): Result<BackupPayload?>
}

/**
 * Single-file manual backup/restore manager for SAF URIs and scheduled local backups.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PagewiseDataRepository,
    private val settingsRepository: SettingsRepository,
) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    suspend fun exportToJson(): String {
        val settings = settingsRepository.getSettings()
        val payload = repository.buildBackupPayload(settings)
        return json.encodeToString(payload)
    }

    suspend fun exportToUri(destinationUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val content = exportToJson()
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: error("Unable to open backup destination")
            out.use { stream ->
                OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                    writer.write(content)
                }
            }
        }
    }

    suspend fun restoreFromJson(rawJson: String): Result<BackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.decodeFromString<BackupPayload>(rawJson)
            repository.restoreFromBackup(payload)
            payload.settings?.let { settingsRepository.replaceSettings(it) }
            payload
        }
    }

    suspend fun restoreFromUri(sourceUri: Uri): Result<BackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: error("Unable to open backup file")
            val raw = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            restoreFromJson(raw).getOrThrow()
        }
    }
}

/**
 * Opt-in WebDAV sync provider storing `pagewise-backup.json` on a user-supplied WebDAV server.
 */
class WebDavSyncProvider(
    private val endpointUrl: String,
    private val username: String,
    private val password: String,
    private val client: OkHttpClient = OkHttpClient(),
) : SyncProvider {
    override val type: SyncProviderType = SyncProviderType.WEBDAV
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val fileUrl: String
        get() = endpointUrl.trimEnd('/') + "/pagewise-backup.json"

    override suspend fun pushBackup(payload: BackupPayload): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = json.encodeToString(payload).toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url(fileUrl)
                .header("Authorization", Credentials.basic(username, password))
                .put(body)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("WebDAV upload failed with HTTP ${resp.code}")
            }
        }
    }

    override suspend fun pullBackup(): Result<BackupPayload?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(fileUrl)
                .header("Authorization", Credentials.basic(username, password))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@use null
                if (!resp.isSuccessful) error("WebDAV download failed with HTTP ${resp.code}")
                val raw = resp.body?.string() ?: return@use null
                json.decodeFromString<BackupPayload>(raw)
            }
        }
    }
}

/**
 * Minimal KOReader / KOSync-compatible progress document helper.
 */
object KoSyncHelper {
    fun documentDigest(contentHashHex: String): String {
        val md = MessageDigest.getInstance("MD5")
        return md.digest(contentHashHex.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun buildProgressPayload(documentDigest: String, percentage: Double, progress: String, device: String): String {
        val safePercent = percentage.coerceIn(0.0, 1.0)
        return """{"document":"$documentDigest","progress":"$progress","percentage":$safePercent,"device":"$device"}"""
    }
}
