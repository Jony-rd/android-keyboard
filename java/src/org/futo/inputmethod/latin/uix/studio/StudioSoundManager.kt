package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import java.io.File
import org.futo.inputmethod.latin.common.Constants
import java.util.Random

data class StudioSoundPackInfo(
    val id: String,
    val name: String,
    val description: String
)

/**
 * Low-latency SoundPool engine for satisfying key tap sound packs.
 * Only loads the currently active pack into memory and adds subtle natural pitch jitter so
 * fast typing feels warm and organic instead of robotic.
 */
object StudioSoundManager {
    val packs: List<StudioSoundPackInfo> = listOf(
        StudioSoundPackInfo("rainy75_marble", "Rainy75 Marble", "Inspired by the viral aluminum 75% board — deep creamy-marbly pop"),
        StudioSoundPackInfo("hhkb_topre", "HHKB Topre", "Inspired by the iconic Japanese rubber-dome — warm hollow thup-thock"),
        StudioSoundPackInfo("holy_panda", "Holy Panda", "Inspired by the legendary tactile switch — bold woody rounded pop"),
        StudioSoundPackInfo("cherry_blue", "Cherry MX Blue", "Inspired by the classic click-jacket switch — crisp double-click"),
        StudioSoundPackInfo("model_m_spring", "IBM Model M", "Inspired by vintage buckling springs — bold clack + faint spring ping"),
        StudioSoundPackInfo("apple_magic", "MacBook Scissor", "Inspired by sleek aluminum laptop keys — tight, clean short tap"),
        StudioSoundPackInfo("creamy_thock", "Creamy Thock", "Deep, warm, punchy mechanical tap — rich and bold"),
        StudioSoundPackInfo("water_drop", "Water Drop", "Clear glassy droplet pop matching crystal keys"),
        StudioSoundPackInfo("soft_marble", "Soft Marble", "Full, crisp ceramic pebble tap"),
        StudioSoundPackInfo("felt_whisper", "Felt Whisper", "Gentle cushioned tap for quiet rooms"),
        StudioSoundPackInfo("crisp_tactile", "Crisp Tactile", "Bold snappy modern switch click"),
        StudioSoundPackInfo("imported_zip", "Imported Mechvibes Pack", "Your imported Mechvibes .zip sound pack with per-key clicks"),
        StudioSoundPackInfo("user_custom", "My Custom Sound", "Your own imported .wav / .mp3 / .ogg key tap clip"),
        StudioSoundPackInfo("system", "System Default", "Standard Android keyboard click"),
        StudioSoundPackInfo("off", "Silent", "No tap sound")
    )

    private val random = Random()
    private var soundPool: SoundPool? = null
    private var loadedPackId: String? = null
    private val soundIds = IntArray(5) // 0=letter, 1=space, 2=enter, 3=delete, 4=mod
    private var importedLetterIds: List<Int> = emptyList()
    private var lastLetterIdx: Int = -1

    fun clearLoadedCache() {
        loadedPackId = null
        lastLetterIdx = -1
    }

    private fun ensurePool(): SoundPool {
        soundPool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(10)
            .setAudioAttributes(attrs)
            .build()
        soundPool = pool
        return pool
    }

    private fun isCustomPack(packId: String): Boolean {
        return packId != "system" && packId != "off" && packs.any { it.id == packId }
    }

    @Synchronized
    private fun ensurePackLoaded(context: Context, packId: String): Boolean {
        if (!isCustomPack(packId)) return false
        if (loadedPackId == packId && soundIds[0] != 0) return true

        val pool = ensurePool()
        for (i in soundIds.indices) {
            if (soundIds[i] != 0) {
                pool.unload(soundIds[i])
                soundIds[i] = 0
            }
        }
        importedLetterIds.forEach { id -> if (id != 0) pool.unload(id) }
        importedLetterIds = emptyList()

        var loadedAny = false
        if (packId == "imported_zip") {
            val dir = StudioSoundPackImporter.packDir(context)
            val letters = ArrayList<Int>()
            for (i in 0 until 8) {
                val f = File(dir, "letter_${i}.wav")
                if (f.exists() && f.length() > 0L) {
                    val id = try { pool.load(f.absolutePath, 1) } catch (_: Exception) { 0 }
                    if (id != 0) {
                        letters.add(id)
                        loadedAny = true
                    }
                }
            }
            importedLetterIds = letters
            if (letters.isNotEmpty()) soundIds[0] = letters[0]
            listOf("space.wav" to 1, "enter.wav" to 2, "delete.wav" to 3, "mod.wav" to 4).forEach { (fn, slot) ->
                val f = File(dir, fn)
                if (f.exists() && f.length() > 0L) {
                    val id = try { pool.load(f.absolutePath, 1) } catch (_: Exception) { 0 }
                    soundIds[slot] = id
                    if (id != 0) loadedAny = true
                }
            }
        } else if (packId == "user_custom") {
            val baseFile = customSoundFile(context, "letter")
            if (baseFile.exists() && baseFile.length() > 0L) {
                val id = try { pool.load(baseFile.absolutePath, 1) } catch (_: Exception) { 0 }
                if (id != 0) {
                    soundIds[0] = id
                    loadedAny = true
                }
            }
            val names = arrayOf("space", "enter", "delete")
            for (idx in names.indices) {
                val f = customSoundFile(context, names[idx])
                soundIds[idx + 1] = if (f.exists() && f.length() > 0L) {
                    try { pool.load(f.absolutePath, 1) } catch (_: Exception) { 0 }
                } else 0
            }
        } else {
            val names = arrayOf("letter.wav", "space.wav", "enter.wav", "delete.wav")
            val am = context.applicationContext.assets
            for (i in names.indices) {
                try {
                    am.openFd("studio_sounds/$packId/${names[i]}").use { fd ->
                        soundIds[i] = pool.load(fd, 1)
                        loadedAny = true
                    }
                } catch (_: Exception) {
                    soundIds[i] = 0
                }
            }
        }
        loadedPackId = if (loadedAny) packId else null
        return loadedAny
    }

    private fun slotForCode(code: Int): Int = when (code) {
        Constants.CODE_SPACE -> 1
        Constants.CODE_ENTER, Constants.CODE_SHIFT_ENTER -> 2
        Constants.CODE_DELETE -> 3
        Constants.CODE_SHIFT, Constants.CODE_TAB, Constants.CODE_CAPSLOCK -> 4
        else -> 0
    }

    private fun pickSoundId(slot: Int): Int {
        if (loadedPackId == "imported_zip" && slot == 0 && importedLetterIds.isNotEmpty()) {
            if (importedLetterIds.size == 1) return importedLetterIds[0]
            var idx = random.nextInt(importedLetterIds.size)
            if (idx == lastLetterIdx) idx = (idx + 1) % importedLetterIds.size
            lastLetterIdx = idx
            return importedLetterIds[idx]
        }
        return soundIds[slot].takeIf { it != 0 } ?: soundIds[0]
    }

    /**
     * Maps the Studio volume slider (0..1) directly to SoundPool gain (0..1) without multiplying
     * by Android's often-tiny keypress sound volume setting, so 100% is genuinely loud and clear.
     * Note: AudioAndHapticFeedbackManager still checks mSoundOn before calling us, so Android's
     * silent/vibrate mode and sound-on-keypress toggle are still respected.
     */
    private fun effectiveVolume(rawVolume: Float): Float {
        val v = rawVolume.coerceIn(0.0f, 1.0f)
        if (v <= 0.005f) return 0f
        // Gentle perceptual curve: even 50% feels present, 85-100% hits full clarity
        return Math.pow(v.toDouble(), 0.72).toFloat().coerceIn(0.0f, 1.0f)
    }

    /**
     * Plays a custom sound for the given key code.
     * Returns:
     *  - true if handled (custom sound played, OR user chose "off")
     *  - false if caller should fall back to Android's system sound effect
     */
    @JvmStatic
    fun tryPlayKeySound(context: Context, code: Int, systemVolume: Float): Boolean {
        val cfg = StudioConfigStore.get(context)
        val pack = cfg.soundPack
        if (pack == "off") return true
        if (pack == "system") return false
        if (!ensurePackLoaded(context, pack)) return false

        val slot = slotForCode(code)
        val id = pickSoundId(slot)
        if (id == 0) return false

        val vol = effectiveVolume(cfg.soundVolume)
        if (vol <= 0.005f) return true

        val jitter = if (cfg.soundPitchJitter) {
            val spread = if (slot == 0) 0.032f else 0.015f
            1.0f + (random.nextFloat() * 2f - 1f) * spread
        } else {
            1.0f
        }
        soundPool?.play(id, vol, vol, 1, 0, jitter)
        return true
    }

    /**
     * Previews a specific sound pack inside Studio Designer.
     */
    fun preview(context: Context, packId: String, code: Int = 'a'.code) {
        if (packId == "off" || packId == "system") return
        val cfg = StudioConfigStore.get(context)
        val pool = ensurePool()
        val prevPack = loadedPackId
        if (!ensurePackLoaded(context, packId)) return

        val slot = slotForCode(code)
        val id = pickSoundId(slot)
        val vol = effectiveVolume(cfg.soundVolume).coerceAtLeast(0.45f)

        if (prevPack != packId) {
            pool.setOnLoadCompleteListener { p, sampleId, status ->
                if (status == 0 && sampleId == id) {
                    p.play(sampleId, vol, vol, 1, 0, 1.0f)
                    p.setOnLoadCompleteListener(null)
                }
            }
        } else if (id != 0) {
            val jitter = if (cfg.soundPitchJitter) 1.0f + (random.nextFloat() * 2f - 1f) * 0.028f else 1.0f
            pool.play(id, vol, vol, 1, 0, jitter)
        }
    }

    // --- User custom .wav / .mp3 / .ogg sound clip importer ---

    private fun soundsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "studio_sounds")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun customSoundFile(context: Context, slotName: String): File =
        File(soundsDir(context), "custom_${slotName}.audio")

    fun hasCustomSound(context: Context, slotName: String = "letter"): Boolean {
        val f = customSoundFile(context, slotName)
        return f.exists() && f.length() > 0L
    }

    fun saveCustomSound(context: Context, uri: Uri, slotName: String = "letter"): Pair<Boolean, String> {
        return try {
            val bytes = context.applicationContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return false to "Could not read that audio file."
            if (bytes.isEmpty()) return false to "That audio file looks empty."
            if (bytes.size > 4 * 1024 * 1024) return false to "Please pick a short clip under 4 MB."
            customSoundFile(context, slotName).writeBytes(bytes)
            // Force SoundPool reload on next tap
            loadedPackId = null
            true to "Custom sound saved! Tap Preview to hear it."
        } catch (e: Exception) {
            false to "Could not import sound file: ${e.message ?: "unknown error"}"
        }
    }

    fun removeCustomSound(context: Context, slotName: String = "letter") {
        val f = customSoundFile(context, slotName)
        if (f.exists()) f.delete()
        if (loadedPackId == "user_custom") loadedPackId = null
    }
}