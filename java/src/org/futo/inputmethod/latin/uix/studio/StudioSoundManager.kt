package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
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
        StudioSoundPackInfo("system", "System Default", "Standard Android keyboard click"),
        StudioSoundPackInfo("off", "Silent", "No tap sound")
    )

    private val random = Random()
    private var soundPool: SoundPool? = null
    private var loadedPackId: String? = null
    private val soundIds = IntArray(4) // 0=letter, 1=space, 2=enter, 3=delete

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

        val names = arrayOf("letter.wav", "space.wav", "enter.wav", "delete.wav")
        val am = context.applicationContext.assets
        var loadedAny = false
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
        loadedPackId = if (loadedAny) packId else null
        return loadedAny
    }

    private fun slotForCode(code: Int): Int = when (code) {
        Constants.CODE_SPACE -> 1
        Constants.CODE_ENTER, Constants.CODE_SHIFT_ENTER -> 2
        Constants.CODE_DELETE -> 3
        else -> 0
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
        val id = soundIds[slot].takeIf { it != 0 } ?: soundIds[0]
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
        val id = soundIds[slot].takeIf { it != 0 } ?: soundIds[0]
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
}
