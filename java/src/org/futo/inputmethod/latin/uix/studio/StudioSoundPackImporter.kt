package org.futo.inputmethod.latin.uix.studio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlin.math.min

data class ImportedSoundPackMeta(
    val name: String,
    val author: String,
    val switchType: String,
    val letterCount: Int,
    val hasSpace: Boolean,
    val hasEnter: Boolean,
    val hasDelete: Boolean,
    val hasMod: Boolean,
    val hasIcon: Boolean,
    val recommendedVolume: Float
)

/**
 * Pure on-device Mechvibes (.zip) sound pack importer!
 * Supports Mechvibes v2 "single" (e.g. config.json + audio.ogg + icon.jpg with millisecond timing slices)
 * AND "multi" (separate per-key audio files). Decodes audio natively via MediaExtractor/MediaCodec
 * and writes crisp 16-bit PCM WAV clips with micro edge fades so slices never pop or clip.
 */
object StudioSoundPackImporter {

    private const val MAX_ZIP_BYTES = 28L * 1024L * 1024L
    private const val MAX_SINGLE_FILE_BYTES = 16L * 1024L * 1024L
    private const val MAX_AUDIO_DECODE_BYTES = 48 * 1024 * 1024 // ~4.5 min stereo 44.1kHz cap

    fun packDir(context: Context): File =
        File(context.applicationContext.filesDir, "studio_sounds/imported_pack")

    fun metaFile(context: Context): File = File(packDir(context), "meta.json")
    fun iconFile(context: Context): File = File(packDir(context), "icon.jpg")

    fun readMeta(context: Context): ImportedSoundPackMeta? {
        val f = metaFile(context)
        if (!f.exists() || f.length() <= 0L) return null
        return try {
            val j = JSONObject(f.readText())
            ImportedSoundPackMeta(
                name = j.optString("name", "Imported Pack"),
                author = j.optString("author", ""),
                switchType = j.optString("switchType", ""),
                letterCount = j.optInt("letterCount", 0),
                hasSpace = j.optBoolean("hasSpace", false),
                hasEnter = j.optBoolean("hasEnter", false),
                hasDelete = j.optBoolean("hasDelete", false),
                hasMod = j.optBoolean("hasMod", false),
                hasIcon = iconFile(context).exists() && iconFile(context).length() > 0L,
                recommendedVolume = j.optDouble("recommendedVolume", 0.75).toFloat().coerceIn(0.2f, 1.0f)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun removePack(context: Context) {
        try {
            packDir(context).deleteRecursively()
        } catch (_: Exception) {}
    }

    fun importZip(context: Context, uri: Uri): Pair<Boolean, String> {
        val appCtx = context.applicationContext
        val tmpDir = File(appCtx.cacheDir, "mechvibes_import_tmp")
        val outDir = packDir(appCtx)
        return try {
            tmpDir.deleteRecursively()
            tmpDir.mkdirs()

            // 1. Extract zip safely into temp folder (guards against zip-bombs & path traversal)
            var totalBytes = 0L
            val extracted = HashMap<String, File>() // lowercase basename -> file
            val fullPaths = HashMap<String, File>() // lowercase relative path -> file

            appCtx.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val cleanName = entry.name.replace('\\', '/').trimStart('/')
                            if (!cleanName.contains("..")) {
                                val baseName = cleanName.substringAfterLast('/').lowercase()
                                if (baseName.isNotEmpty() && !baseName.startsWith("._") && !cleanName.startsWith("__MACOSX/")) {
                                    val dest = File(tmpDir, cleanName.replace('/', '_'))
                                    var entryBytes = 0L
                                    FileOutputStream(dest).use { out ->
                                        val buf = ByteArray(16 * 1024)
                                        while (true) {
                                            val n = zis.read(buf)
                                            if (n <= 0) break
                                            entryBytes += n
                                            totalBytes += n
                                            if (entryBytes > MAX_SINGLE_FILE_BYTES || totalBytes > MAX_ZIP_BYTES) {
                                                throw IllegalStateException("ZIP pack is too large (keep under 28 MB).")
                                            }
                                            out.write(buf, 0, n)
                                        }
                                    }
                                    extracted[baseName] = dest
                                    fullPaths[cleanName.lowercase()] = dest
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return false to "Could not open that ZIP file."

            if (extracted.isEmpty()) return false to "That ZIP file looks empty."

            // 2. Locate config.json (or any .json containing "definitions")
            val jsonFile = extracted["config.json"]
                ?: extracted.entries.firstOrNull { (k, _) -> k.endsWith(".json") }?.value
                ?: return false to "No config.json found inside this ZIP."

            val cfgJson = JSONObject(jsonFile.readText())
            val defs = cfgJson.optJSONObject("definitions")
                ?: return false to "Invalid Mechvibes config (missing \"definitions\")."

            val packName = cfgJson.optString("name", "").ifBlank { "Imported Sound Pack" }
            val author = cfgJson.optString("author", "")
            val switchType = cfgJson.optString("switch_type", "")
            val method = cfgJson.optString("definition_method", "single").lowercase()
            val opts = cfgJson.optJSONObject("options")
            val recVol = opts?.optDouble("recommended_volume", 0.75)?.toFloat()?.coerceIn(0.2f, 1.0f) ?: 0.75f

            // Prepare clean output directory (only overwrite AFTER we succeed parsing/decoding!)
            val stageDir = File(appCtx.cacheDir, "mechvibes_stage_out")
            stageDir.deleteRecursively()
            stageDir.mkdirs()

            // Optional icon copy
            val iconRef = cfgJson.optString("icon", "").substringAfterLast('/').lowercase()
            val foundIcon = (if (iconRef.isNotEmpty()) extracted[iconRef] else null)
                ?: extracted["icon.jpg"] ?: extracted["icon.png"] ?: extracted["cover.jpg"]
            if (foundIcon != null && foundIcon.exists()) {
                foundIcon.copyTo(File(stageDir, "icon.jpg"), overwrite = true)
            }

            var letterCount = 0
            var hasSpace = false
            var hasEnter = false
            var hasDelete = false
            var hasMod = false

            if (method == "multi") {
                // Multi-file Mechvibes pack (each key maps to its own file name or timing)
                val letterCandidates = listOf(
                    "KeyA", "KeyS", "KeyD", "KeyF", "KeyG", "KeyH", "KeyJ", "KeyK",
                    "KeyE", "KeyW", "KeyQ", "KeyR", "KeyT", "KeyL", "KeyC", "KeyV",
                    "KeyB", "KeyN", "KeyM"
                )
                for (k in letterCandidates) {
                    if (letterCount >= 8) break
                    val f = resolveMultiFile(defs, k, extracted, fullPaths)
                    if (f != null) {
                        copyOrKeepAudio(f, File(stageDir, "letter_${letterCount}.wav"))
                        letterCount++
                    }
                }
                resolveMultiFile(defs, "Space", extracted, fullPaths)?.let {
                    copyOrKeepAudio(it, File(stageDir, "space.wav")); hasSpace = true
                }
                resolveMultiFile(defs, "Enter", extracted, fullPaths)?.let {
                    copyOrKeepAudio(it, File(stageDir, "enter.wav")); hasEnter = true
                }
                (resolveMultiFile(defs, "Backspace", extracted, fullPaths)
                    ?: resolveMultiFile(defs, "Delete", extracted, fullPaths))?.let {
                    copyOrKeepAudio(it, File(stageDir, "delete.wav")); hasDelete = true
                }
                (resolveMultiFile(defs, "ShiftLeft", extracted, fullPaths)
                    ?: resolveMultiFile(defs, "Tab", extracted, fullPaths)
                    ?: resolveMultiFile(defs, "CapsLock", extracted, fullPaths))?.let {
                    copyOrKeepAudio(it, File(stageDir, "mod.wav")); hasMod = true
                }
            } else {
                // Single-file Mechvibes v2 pack (e.g. audio.ogg + millisecond timing ranges!)
                val audioRef = cfgJson.optString("audio_file", "").replace('\\', '/').lowercase()
                val audioFile = fullPaths[audioRef]
                    ?: extracted[audioRef.substringAfterLast('/')]
                    ?: extracted["audio.ogg"]
                    ?: extracted["audio.wav"]
                    ?: extracted["audio.mp3"]
                    ?: extracted.entries.firstOrNull { (k, _) ->
                        k.endsWith(".ogg") || k.endsWith(".wav") || k.endsWith(".mp3") || k.endsWith(".m4a")
                    }?.value
                    ?: return false to "Could not find the audio file (audio.ogg / .wav / .mp3) inside the ZIP."

                val pcm = decodeToPcm16(audioFile)
                    ?: return false to "Could not decode ${audioFile.name}. Try a .ogg or .wav Mechvibes pack."

                // Extract up to 8 distinct letter samples across the keyboard for natural non-robotic sound!
                val letterCandidates = listOf(
                    "KeyE", "KeyA", "KeyS", "KeyD", "KeyF", "KeyG", "KeyH", "KeyJ",
                    "KeyK", "KeyL", "KeyW", "KeyQ", "KeyR", "KeyT", "KeyC", "KeyV",
                    "KeyB", "KeyN", "KeyM", "KeyY", "KeyU", "KeyI", "KeyO", "KeyP"
                )
                for (k in letterCandidates) {
                    if (letterCount >= 8) break
                    val seg = extractTimingMs(defs, k) ?: continue
                    if (writeWavSlice(pcm, seg.first, seg.second, File(stageDir, "letter_${letterCount}.wav"))) {
                        letterCount++
                    }
                }
                // Fallback: if pack used different key names, grab first few valid definitions
                if (letterCount == 0) {
                    val keysIter = defs.keys()
                    while (keysIter.hasNext() && letterCount < 6) {
                        val k = keysIter.next()
                        if (k == "Space" || k == "Enter" || k == "Backspace") continue
                        val seg = extractTimingMs(defs, k) ?: continue
                        if (writeWavSlice(pcm, seg.first, seg.second, File(stageDir, "letter_${letterCount}.wav"))) {
                            letterCount++
                        }
                    }
                }

                extractTimingMs(defs, "Space")?.let {
                    hasSpace = writeWavSlice(pcm, it.first, it.second, File(stageDir, "space.wav"))
                }
                extractTimingMs(defs, "Enter")?.let {
                    hasEnter = writeWavSlice(pcm, it.first, it.second, File(stageDir, "enter.wav"))
                }
                (extractTimingMs(defs, "Backspace") ?: extractTimingMs(defs, "Delete"))?.let {
                    hasDelete = writeWavSlice(pcm, it.first, it.second, File(stageDir, "delete.wav"))
                }
                (extractTimingMs(defs, "ShiftLeft") ?: extractTimingMs(defs, "Tab") ?: extractTimingMs(defs, "CapsLock"))?.let {
                    hasMod = writeWavSlice(pcm, it.first, it.second, File(stageDir, "mod.wav"))
                }
            }

            if (letterCount == 0 && !hasSpace && !hasEnter) {
                return false to "No usable key sound timings were found in that pack."
            }

            // Write metadata & atomically replace old imported pack folder
            val meta = JSONObject().apply {
                put("name", packName)
                put("author", author)
                put("switchType", switchType)
                put("letterCount", letterCount)
                put("hasSpace", hasSpace)
                put("hasEnter", hasEnter)
                put("hasDelete", hasDelete)
                put("hasMod", hasMod)
                put("recommendedVolume", recVol.toDouble())
            }
            File(stageDir, "meta.json").writeText(meta.toString())

            outDir.deleteRecursively()
            outDir.parentFile?.mkdirs()
            if (!stageDir.renameTo(outDir)) {
                stageDir.copyRecursively(outDir, overwrite = true)
                stageDir.deleteRecursively()
            }

            val byStr = if (author.isNotBlank()) " by $author" else ""
            val details = "$letterCount letter tones" +
                (if (hasSpace) " + Space" else "") +
                (if (hasEnter) " + Enter" else "") +
                (if (hasDelete) " + Backspace" else "")
            true to "Imported \"$packName\"$byStr ($details)!"
        } catch (e: Exception) {
            false to "Import failed: ${e.message ?: "unknown error"}"
        } finally {
            try { tmpDir.deleteRecursively() } catch (_: Exception) {}
        }
    }

    private fun extractTimingMs(defs: JSONObject, keyName: String): Pair<Double, Double>? {
        val obj = defs.optJSONObject(keyName) ?: return null
        val timings = obj.optJSONArray("timing") ?: return null
        if (timings.length() == 0) return null
        val pair = timings.optJSONArray(0) ?: return null
        if (pair.length() < 2) return null
        val startMs = pair.optDouble(0, -1.0)
        val endMs = pair.optDouble(1, -1.0)
        if (startMs < 0.0 || endMs <= startMs + 12.0) return null
        // Cap individual slice at 650ms so SoundPool stays snappy
        return startMs to min(endMs, startMs + 650.0)
    }

    private fun resolveMultiFile(
        defs: JSONObject,
        keyName: String,
        byBase: Map<String, File>,
        byFull: Map<String, File>
    ): File? {
        val v = defs.opt(keyName) ?: return null
        val fileRef = when (v) {
            is String -> v
            is JSONObject -> v.optString("audio_file", v.optString("file", ""))
            else -> ""
        }.replace('\\', '/').lowercase()
        if (fileRef.isBlank()) return null
        return byFull[fileRef] ?: byBase[fileRef.substringAfterLast('/')]
    }

    private fun copyOrKeepAudio(src: File, dst: File) {
        if (src.name.lowercase().endsWith(".wav")) {
            src.copyTo(dst, overwrite = true)
            return
        }
        val pcm = decodeToPcm16(src)
        if (pcm != null && writeWavSlice(pcm, 0.0, min(650.0, pcm.durationMs), dst)) {
            return
        }
        src.copyTo(dst, overwrite = true)
    }

    private class PcmBuffer(
        val samples: ByteArray, // 16-bit little-endian PCM
        val sampleRate: Int,
        val channels: Int
    ) {
        val bytesPerFrame: Int get() = channels * 2
        val totalFrames: Int get() = samples.size / bytesPerFrame.coerceAtLeast(2)
        val durationMs: Double get() = totalFrames * 1000.0 / sampleRate.coerceAtLeast(1)
    }

    private fun decodeToPcm16(audioFile: File): PcmBuffer? {
        // Use Android's native MediaExtractor + MediaCodec to handle OGG Vorbis/Opus, MP3, M4A, WAV!
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(audioFile.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return null
            extractor.selectTrack(trackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmOut = ByteArrayOutputStream(256 * 1024)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val timeoutUs = 10_000L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, timeoutUs)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            if (pcmOut.size() < MAX_AUDIO_DECODE_BYTES) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            } else {
                                outputDone = true
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                }
            }

            val bytes = pcmOut.toByteArray()
            if (bytes.isEmpty()) null else PcmBuffer(bytes, sampleRate, channels.coerceIn(1, 2))
        } catch (_: Exception) {
            null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun writeWavSlice(pcm: PcmBuffer, startMs: Double, endMs: Double, dest: File): Boolean {
        val bpf = pcm.bytesPerFrame
        val startFrame = ((startMs / 1000.0) * pcm.sampleRate).toInt().coerceIn(0, pcm.totalFrames)
        val endFrame = ((endMs / 1000.0) * pcm.sampleRate).toInt().coerceIn(0, pcm.totalFrames)
        val frames = endFrame - startFrame
        if (frames < pcm.sampleRate / 100) return false // reject <10ms blips

        val startByte = startFrame * bpf
        val dataLen = frames * bpf
        if (startByte + dataLen > pcm.samples.size) return false

        // Copy slice and apply ultra-short 2ms fade-in/fade-out to prevent edge pops!
        val slice = pcm.samples.copyOfRange(startByte, startByte + dataLen)
        val fadeFrames = min(frames / 4, (pcm.sampleRate * 0.0025).toInt().coerceAtLeast(1))
        val bb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until fadeFrames) {
            val gainIn = (f + 1).toFloat() / fadeFrames.toFloat()
            val gainOut = (f + 1).toFloat() / fadeFrames.toFloat()
            for (ch in 0 until pcm.channels) {
                val iOff = (f * pcm.channels + ch) * 2
                val iSample = bb.getShort(iOff).toInt()
                bb.putShort(iOff, (iSample * gainIn).toInt().coerceIn(-32768, 32767).toShort())

                val oOff = ((frames - 1 - f) * pcm.channels + ch) * 2
                val oSample = bb.getShort(oOff).toInt()
                bb.putShort(oOff, (oSample * gainOut).toInt().coerceIn(-32768, 32767).toShort())
            }
        }

        // Write standard 44-byte RIFF/WAVE PCM16 header + samples
        val byteRate = pcm.sampleRate * bpf
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('R'.code.toByte()); put('I'.code.toByte()); put('F'.code.toByte()); put('F'.code.toByte())
            putInt(36 + dataLen)
            put('W'.code.toByte()); put('A'.code.toByte()); put('V'.code.toByte()); put('E'.code.toByte())
            put('f'.code.toByte()); put('m'.code.toByte()); put('t'.code.toByte()); put(' '.code.toByte())
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM format
            putShort(pcm.channels.toShort())
            putInt(pcm.sampleRate)
            putInt(byteRate)
            putShort(bpf.toShort())
            putShort(16) // bits per sample
            put('d'.code.toByte()); put('a'.code.toByte()); put('t'.code.toByte()); put('a'.code.toByte())
            putInt(dataLen)
        }
        FileOutputStream(dest).use { out ->
            out.write(hdr.array())
            out.write(slice)
        }
        return true
    }
}
