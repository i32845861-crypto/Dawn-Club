package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

private val Context.soundLibraryDataStore by preferencesDataStore(name = "dawnclub_sound_library")

enum class SoundType(val wireValue: String) {
    BUILTIN("BUILTIN"),
    SYSTEM("SYSTEM"),
    CUSTOM_MP3("CUSTOM_MP3");

    companion object {
        fun fromWire(raw: String): SoundType =
            entries.firstOrNull { it.wireValue == raw } ?: BUILTIN
    }
}

data class AlarmToneOption(
    val id: String,
    val name: String,
    val soundType: SoundType,
    val uriOrPath: String,
    val subtitle: String = "",
    val sizeBytes: Long = 0L
)

class SoundLibraryManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val tonesDir = File(appContext.filesDir, "alarm_tones").apply { mkdirs() }
    private val customTonesKey = stringPreferencesKey("custom_mp3_tones_json")
    private val defaultToneIdKey = stringPreferencesKey("default_tone_id")

    val customTonesFlow: Flow<List<AlarmToneOption>> =
        appContext.soundLibraryDataStore.data.map { prefs ->
            val raw = prefs[customTonesKey].orEmpty()
            parseCustomTones(raw).filter { File(it.uriOrPath).exists() }
        }

    val defaultToneIdFlow: Flow<String> =
        appContext.soundLibraryDataStore.data.map { prefs ->
            prefs[defaultToneIdKey] ?: BUILTIN_SOLAR_RISE_ID
        }

    suspend fun setDefaultToneId(toneId: String) {
        appContext.soundLibraryDataStore.edit { prefs ->
            prefs[defaultToneIdKey] = toneId
        }
    }

    /**
     * Imports a user-selected MP3 or audio file via zero-permission Storage Access Framework URI
     * and copies it into app-internal filesDir/alarm_tones/ for reliable alarm playback.
     */
    suspend fun importCustomMp3(sourceUri: Uri): Result<AlarmToneOption> = withContext(Dispatchers.IO) {
        try {
            val rawName = resolveDisplayName(sourceUri) ?: "custom_alarm_${System.currentTimeMillis()}.mp3"
            val cleanName = rawName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "").trim()
                .ifBlank { "custom_tone.mp3" }
                .take(80)
            val fileId = "mp3_${System.currentTimeMillis()}"
            val extension = cleanName.substringAfterLast('.', "mp3").lowercase().take(6)
            val targetFile = File(tonesDir, "$fileId.$extension")

            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected audio file"))

            if (targetFile.length() <= 0L) {
                targetFile.delete()
                return@withContext Result.failure(IllegalStateException("Selected audio file is empty"))
            }

            val sizeKb = (targetFile.length() / 1024L).coerceAtLeast(1L)
            val option = AlarmToneOption(
                id = fileId,
                name = cleanName,
                soundType = SoundType.CUSTOM_MP3,
                uriOrPath = targetFile.absolutePath,
                subtitle = "Uploaded MP3 • ${sizeKb} KB",
                sizeBytes = targetFile.length()
            )

            appContext.soundLibraryDataStore.edit { prefs ->
                val existing = parseCustomTones(prefs[customTonesKey].orEmpty()).toMutableList()
                existing.add(0, option)
                prefs[customTonesKey] = encodeCustomTones(existing)
                prefs[defaultToneIdKey] = option.id
            }

            Result.success(option)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import custom MP3", e)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomTone(toneId: String) = withContext(Dispatchers.IO) {
        appContext.soundLibraryDataStore.edit { prefs ->
            val existing = parseCustomTones(prefs[customTonesKey].orEmpty())
            val toDelete = existing.firstOrNull { it.id == toneId }
            toDelete?.let { File(it.uriOrPath).delete() }
            val remaining = existing.filterNot { it.id == toneId }
            prefs[customTonesKey] = encodeCustomTones(remaining)
            if (prefs[defaultToneIdKey] == toneId) {
                prefs[defaultToneIdKey] = BUILTIN_SOLAR_RISE_ID
            }
        }
    }

    /**
     * Lazily synthesizes crisp built-in WAV chimes into internal storage so every built-in tone
     * plays real rich audio via MediaPlayer even on emulators with minimal system ringtones.
     */
    suspend fun getBuiltInTones(): List<AlarmToneOption> = withContext(Dispatchers.IO) {
        val specs = listOf(
            BuiltInSpec(
                id = BUILTIN_SOLAR_RISE_ID,
                name = "Solar Rise",
                subtitle = "Warm ascending sunrise triad",
                freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
            ),
            BuiltInSpec(
                id = "builtin_horizon_bells",
                name = "Horizon Bells",
                subtitle = "Crisp golden morning chimes",
                freqs = doubleArrayOf(587.33, 739.99, 880.00, 1174.66)
            ),
            BuiltInSpec(
                id = "builtin_morning_spark",
                name = "Morning Spark",
                subtitle = "Upbeat duel wake-up pulse",
                freqs = doubleArrayOf(659.25, 783.99, 987.77, 1318.51)
            ),
            BuiltInSpec(
                id = "builtin_zen_dawn",
                name = "Zen Dawn",
                subtitle = "Gentle harmonic resonance",
                freqs = doubleArrayOf(440.00, 554.37, 659.25, 880.00)
            )
        )
        specs.map { spec ->
            val file = File(tonesDir, "${spec.id}.wav")
            if (!file.exists() || file.length() < 100L) {
                writeSynthesizedChimeWav(file, spec.freqs)
            }
            AlarmToneOption(
                id = spec.id,
                name = spec.name,
                soundType = SoundType.BUILTIN,
                uriOrPath = file.absolutePath,
                subtitle = spec.subtitle,
                sizeBytes = file.length()
            )
        }
    }

    suspend fun getSystemAlarmTones(): List<AlarmToneOption> = withContext(Dispatchers.IO) {
        val list = mutableListOf<AlarmToneOption>()
        try {
            val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (defaultUri != null) {
                val ringtone = RingtoneManager.getRingtone(appContext, defaultUri)
                val title = ringtone?.getTitle(appContext).orEmpty().ifBlank { "Device Default Alarm" }
                list.add(
                    AlarmToneOption(
                        id = "sys_default",
                        name = title,
                        soundType = SoundType.SYSTEM,
                        uriOrPath = defaultUri.toString(),
                        subtitle = "System default alarm tone"
                    )
                )
            }

            val manager = RingtoneManager(appContext)
            manager.setType(RingtoneManager.TYPE_ALARM)
            val cursor = manager.cursor
            var count = 0
            while (cursor != null && cursor.moveToNext() && count < 8) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
                if (list.none { it.uriOrPath == uri }) {
                    list.add(
                        AlarmToneOption(
                            id = "sys_${cursor.position}",
                            name = title.take(80),
                            soundType = SoundType.SYSTEM,
                            uriOrPath = uri,
                            subtitle = "System alarm sound"
                        )
                    )
                    count++
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query device system alarm ringtones: ${e.message}")
        }
        list
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun parseCustomTones(raw: String): List<AlarmToneOption> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        AlarmToneOption(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            soundType = SoundType.CUSTOM_MP3,
                            uriOrPath = obj.optString("path"),
                            subtitle = obj.optString("subtitle"),
                            sizeBytes = obj.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeCustomTones(list: List<AlarmToneOption>): String {
        val arr = JSONArray()
        list.forEach { tone ->
            arr.put(
                JSONObject().apply {
                    put("id", tone.id)
                    put("name", tone.name)
                    put("path", tone.uriOrPath)
                    put("subtitle", tone.subtitle)
                    put("sizeBytes", tone.sizeBytes)
                }
            )
        }
        return arr.toString()
    }

    private fun writeSynthesizedChimeWav(file: File, noteFreqs: DoubleArray) {
        val sampleRate = 22050
        val noteDurationSec = 0.42
        val totalSamples = (sampleRate * noteDurationSec * noteFreqs.size).toInt()
        val pcmBytes = ByteArray(totalSamples * 2)

        var sampleIndex = 0
        for (freq in noteFreqs) {
            val noteSamples = (sampleRate * noteDurationSec).toInt()
            for (i in 0 until noteSamples) {
                if (sampleIndex >= totalSamples) break
                val t = i.toDouble() / sampleRate
                val progress = i.toDouble() / noteSamples
                val attack = (progress / 0.06).coerceAtMost(1.0)
                val decay = (1.0 - progress).coerceAtLeast(0.0)
                val env = attack * decay * decay
                val wave = 0.65 * sin(2.0 * PI * freq * t) +
                    0.25 * sin(2.0 * PI * freq * 2.0 * t) +
                    0.10 * sin(2.0 * PI * freq * 3.0 * t)
                val value = (wave * env * 24000.0).toInt().coerceIn(-32767, 32767)
                pcmBytes[sampleIndex * 2] = (value and 0xFF).toByte()
                pcmBytes[sampleIndex * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                sampleIndex++
            }
        }

        val dataSize = pcmBytes.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBytes)
        }
    }

    private data class BuiltInSpec(
        val id: String,
        val name: String,
        val subtitle: String,
        val freqs: DoubleArray
    )

    companion object {
        private const val TAG = "SoundLibraryManager"
        const val BUILTIN_SOLAR_RISE_ID = "builtin_solar_rise"
    }
}

class TonePreviewPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private val _playingToneId = MutableStateFlow<String?>(null)
    val playingToneId: StateFlow<String?> = _playingToneId.asStateFlow()

    fun togglePreview(tone: AlarmToneOption) {
        if (_playingToneId.value == tone.id) {
            stop()
            return
        }
        stop()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                if (tone.soundType == SoundType.SYSTEM) {
                    setDataSource(context.applicationContext, Uri.parse(tone.uriOrPath))
                } else {
                    setDataSource(tone.uriOrPath)
                }
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingToneId.value = tone.id
        } catch (e: Exception) {
            Log.e("TonePreviewPlayer", "Failed to preview tone ${tone.name}", e)
            stop()
        }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _playingToneId.value = null
    }
}
