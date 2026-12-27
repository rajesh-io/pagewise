package app.pagewise.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pagewise.core.model.ReaderSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.pagewiseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pagewise_settings",
)

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val settingsFlow: Flow<ReaderSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            val raw = prefs[KEY_READER_SETTINGS] ?: return@map ReaderSettings()
            runCatching { json.decodeFromString<ReaderSettings>(raw) }.getOrDefault(ReaderSettings())
        }

    val deviceIdFlow: Flow<String> = dataStore.data
        .map { prefs -> prefs[KEY_DEVICE_ID] ?: "" }

    val watchedFolderUrisFlow: Flow<Set<String>> = dataStore.data
        .map { prefs ->
            prefs[KEY_WATCHED_FOLDERS]
                ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }
                ?: emptySet()
        }

    val backupFolderUriFlow: Flow<String?> = dataStore.data
        .map { prefs -> prefs[KEY_BACKUP_FOLDER_URI] }

    suspend fun getSettings(): ReaderSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_READER_SETTINGS]
                ?.let { runCatching { json.decodeFromString<ReaderSettings>(it) }.getOrNull() }
                ?: ReaderSettings()
            prefs[KEY_READER_SETTINGS] = json.encodeToString(transform(current))
        }
    }

    suspend fun replaceSettings(settings: ReaderSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_READER_SETTINGS] = json.encodeToString(settings)
        }
    }

    suspend fun resetSettings() {
        dataStore.edit { prefs ->
            prefs[KEY_READER_SETTINGS] = json.encodeToString(ReaderSettings(onboardingCompleted = true))
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = deviceIdFlow.first()
        if (current.isNotBlank()) return current
        val generated = UUID.randomUUID().toString()
        dataStore.edit { prefs ->
            if (prefs[KEY_DEVICE_ID].isNullOrBlank()) {
                prefs[KEY_DEVICE_ID] = generated
            }
        }
        return deviceIdFlow.first().ifBlank { generated }
    }

    suspend fun addWatchedFolder(uri: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_WATCHED_FOLDERS]
                ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }
                ?: emptySet()
            prefs[KEY_WATCHED_FOLDERS] = json.encodeToString(current + uri)
        }
    }

    suspend fun removeWatchedFolder(uri: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_WATCHED_FOLDERS]
                ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }
                ?: emptySet()
            prefs[KEY_WATCHED_FOLDERS] = json.encodeToString(current - uri)
        }
    }

    suspend fun setBackupFolderUri(uri: String?) {
        dataStore.edit { prefs ->
            if (uri == null) prefs.remove(KEY_BACKUP_FOLDER_URI)
            else prefs[KEY_BACKUP_FOLDER_URI] = uri
        }
    }

    companion object {
        private val KEY_READER_SETTINGS = stringPreferencesKey("reader_settings_json")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_WATCHED_FOLDERS = stringPreferencesKey("watched_folders_json")
        private val KEY_BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.pagewiseDataStore
}
