package com.xkeyboard

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Physical-modeled 48kHz acoustic synthesizer & zero-latency SoundPool player.
 * Models Gasket-Mounted Marbly Mechanical (Kreo Swarm style), Hall Effect Magnetic
 * (Hive HE style), Tactile Click-Bar, Crisp Pebble, Dew Drop, and Felt Damp profiles
 * with distinct Letter, Spacebar, Backspace, and Enter acoustics.
 */
object SoundManager {

    enum class KeyRole {
        LETTER,
        SPACE,
        DELETE,
        ENTER
    }

    private const val SAMPLE_RATE = 48000
    private const val FILE_PREFIX = "xkb_v4_"

    private var soundPool: SoundPool? = null
    private var clickId = 0
    private var mechCremeId = 0
    private var hallEffectId = 0
    private var tactileClickyId = 0
    private var popId = 0
    private var matteId = 0
    private var spaceThockId = 0
    private var spaceHeId = 0
    private var deleteSnapId = 0
    @Volatile
    private var isInitialized = false
    private var strokeCounter = 0

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            try {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                soundPool = SoundPool.Builder()
                    .setMaxStreams(12)
                    .setAudioAttributes(audioAttributes)
                    .build()

                Thread {
                    try {
                        val cacheDir = context.cacheDir
                        cleanupOldCache(cacheDir)

                        val files = listOf(
                            "${FILE_PREFIX}click.wav" to ::generatePebbleClick,
                            "${FILE_PREFIX}mech_creamy.wav" to ::generateCreamyGasketThock,
                            "${FILE_PREFIX}hall_effect.wav" to ::generateHallEffectMagnetic,
                            "${FILE_PREFIX}tactile_clicky.wav" to ::generateTactileMechanical,
                            "${FILE_PREFIX}pop.wav" to ::generateDewDrop,
                            "${FILE_PREFIX}matte.wav" to ::generateSoftMatte,
                            "${FILE_PREFIX}space_thock.wav" to ::generateSpaceStabilizer,
                            "${FILE_PREFIX}space_he.wav" to ::generateSpaceHallEffect,
                            "${FILE_PREFIX}delete.wav" to ::generateDeleteSnap
                        ).map { (name, gen) ->
                            val f = File(cacheDir, name)
                            if (!f.exists() || f.length() < 100) writeWav(f, gen())
                            f
                        }

                        val sp = soundPool ?: return@Thread
                        clickId = sp.load(files[0].absolutePath, 1)
                        mechCremeId = sp.load(files[1].absolutePath, 1)
                        hallEffectId = sp.load(files[2].absolutePath, 1)
                        tactileClickyId = sp.load(files[3].absolutePath, 1)
                        popId = sp.load(files[4].absolutePath, 1)
                        matteId = sp.load(files[5].absolutePath, 1)
                        spaceThockId = sp.load(files[6].absolutePath, 1)
                        spaceHeId = sp.load(files[7].absolutePath, 1)
                        deleteSnapId = sp.load(files[8].absolutePath, 1)
                        isInitialized = true
                    } catch (_: Throwable) {
                    }
                }.start()
            } catch (_: Throwable) {
            }
        }
    }

    private fun cleanupOldCache(cacheDir: File) {
        runCatching {
            cacheDir.listFiles()?.forEach { f ->
                if ((f.name.startsWith("xkeyboard_") || f.name.startsWith("xkb_v3_")) && f.name.endsWith(".wav")) {
                    f.delete()
                }
            }
        }
    }

    fun play(type: String, volume: Float = 0.85f, role: KeyRole = KeyRole.LETTER) {
        val pool = soundPool ?: return
        if (type == "OFF") return
        val baseVol = volume.coerceIn(0.05f, 1.0f)

        val (soundId, rate, volScale) = when (role) {
            KeyRole.SPACE -> when (type) {
                "HALL_EFFECT" -> Triple(if (spaceHeId > 0) spaceHeId else hallEffectId, 0.96f, 1.08f)
                "POP" -> Triple(popId, 0.78f, 1.08f)
                else -> Triple(if (spaceThockId > 0) spaceThockId else mechCremeId, 1.0f, 1.08f)
            }
            KeyRole.DELETE -> when (type) {
                "HALL_EFFECT" -> Triple(hallEffectId, 1.12f, 0.92f)
                "TACTILE_CLICKY" -> Triple(tactileClickyId, 1.10f, 0.92f)
                "MECHANICAL" -> Triple(mechCremeId, 1.12f, 0.90f)
                "POP" -> Triple(popId, 1.15f, 0.88f)
                else -> Triple(if (deleteSnapId > 0) deleteSnapId else clickId, 1.02f, 0.88f)
            }
            KeyRole.ENTER -> when (type) {
                "HALL_EFFECT" -> Triple(if (spaceHeId > 0) spaceHeId else hallEffectId, 0.92f, 1.10f)
                "TACTILE_CLICKY" -> Triple(tactileClickyId, 0.88f, 1.12f)
                "POP" -> Triple(popId, 0.86f, 1.10f)
                "SOFT_MATTE" -> Triple(matteId, 0.86f, 1.10f)
                else -> Triple(if (mechCremeId > 0) mechCremeId else clickId, 0.88f, 1.12f)
            }
            KeyRole.LETTER -> {
                // Hall Effect linears are famously uniform in acoustics; mechanical switches get organic variance
                val jitter = if (type == "HALL_EFFECT") {
                    when (strokeCounter++ % 3) {
                        0 -> 1.00f
                        1 -> 0.992f
                        else -> 1.008f
                    }
                } else {
                    when (strokeCounter++ % 5) {
                        0 -> 1.00f
                        1 -> 0.975f
                        2 -> 1.025f
                        3 -> 0.988f
                        else -> 1.015f
                    }
                }
                val id = when (type) {
                    "MECHANICAL" -> mechCremeId
                    "HALL_EFFECT" -> hallEffectId
                    "TACTILE_CLICKY" -> tactileClickyId
                    "POP" -> popId
                    "SOFT_MATTE" -> matteId
                    else -> clickId
                }
                Triple(id, jitter, 1.0f)
            }
        }

        if (soundId > 0) {
            val finalVol = (baseVol * volScale).coerceIn(0.05f, 1.0f)
            pool.play(soundId, finalVol, finalVol, 1, 0, rate)
        }
    }

    // 1. Creamy Gasket Marbly Thock (Kreo Swarm / Poron Foam + IXPE + PBT linear feel, ~46ms)
    private fun generateCreamyGasketThock(): ShortArray {
        val numSamples = (SAMPLE_RATE * 46) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(1337)
        var lp = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / numSamples
            // Heavily foam-damped stem impulse (no harsh high ping)
            lp = 0.78 * lp + 0.22 * rng.nextDouble(-1.0, 1.0)
            val stemImpact = lp * exp(-t * 900.0)
            // Marbly IXPE switch-pad midrange "pop" around 560Hz -> 360Hz
            val marblyFreq = 560.0 - 200.0 * progress
            val marblyPop = sin(2.0 * PI * marblyFreq * t) * exp(-t * 210.0)
            // Deep Poron-damped PBT cavity thock (235Hz -> 130Hz + warm 115Hz sub)
            val thockFreq = 235.0 - 105.0 * progress
            val thockBody = (0.72 * sin(2.0 * PI * thockFreq * t) + 0.42 * sin(2.0 * PI * 118.0 * t)) * exp(-t * 82.0)
            val fadeIn = minOf(1.0, i / 20.0)
            val fadeOut = minOf(1.0, (numSamples - i) / 64.0)
            val combined = (0.28 * stemImpact + 0.34 * marblyPop + 0.56 * thockBody) * fadeIn * fadeOut
            samples[i] = (combined * 29500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // 2. Hall Effect Magnetic (Hive HE / Wooting style: zero metal leaf, clean surgical clack + snappy return, ~30ms)
    private fun generateHallEffectMagnetic(): ShortArray {
        val numSamples = (SAMPLE_RATE * 30) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(4207)
        var lp = 0.0
        val returnStart = (SAMPLE_RATE * 16) / 1000 // Clean upstroke clack ~16ms later
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / numSamples
            lp = 0.48 * lp + 0.52 * rng.nextDouble(-1.0, 1.0)
            // Clean tight polymer pole bottom-out (no scratchy leaf noise)
            val poleClick = lp * exp(-t * 1400.0)
            val plateClack = sin(2.0 * PI * (940.0 - 220.0 * p) * t) * exp(-t * 340.0)
            val tightChassis = sin(2.0 * PI * (360.0 - 90.0 * p) * t) * exp(-t * 175.0)
            // Rapid-trigger spring top-out tick
            val upstroke = if (i >= returnStart) {
                val tu = (i - returnStart).toDouble() / SAMPLE_RATE
                0.24 * sin(2.0 * PI * 1380.0 * tu) * exp(-tu * 680.0)
            } else {
                0.0
            }
            val fadeIn = minOf(1.0, i / 12.0)
            val fadeOut = minOf(1.0, (numSamples - i) / 40.0)
            val combined = (0.36 * poleClick + 0.38 * plateClack + 0.32 * tightChassis + upstroke) * fadeIn * fadeOut
            samples[i] = (combined * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // 3. Tactile Clicky Mechanical (Two-stage metal leaf / click-bar actuation snap + PBT bottom-out, ~40ms)
    private fun generateTactileMechanical(): ShortArray {
        val numSamples = (SAMPLE_RATE * 40) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(777)
        var lp = 0.0
        val bottomDelay = (SAMPLE_RATE * 6) / 1000
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = 0.35 * lp + 0.65 * rng.nextDouble(-1.0, 1.0)
            // Stage 1: Crisp click-bar / metal leaf snap
            val clickBar = (0.65 * sin(2.0 * PI * 2650.0 * t) + 0.35 * lp) * exp(-t * 1200.0)
            // Stage 2 (~6ms later): Housing bottom-out thock
            val bottom = if (i >= bottomDelay) {
                val tb = (i - bottomDelay).toDouble() / SAMPLE_RATE
                val freq = 310.0 - 110.0 * (tb / 0.034).coerceIn(0.0, 1.0)
                (0.75 * sin(2.0 * PI * freq * tb) + 0.25 * lp * exp(-tb * 700.0)) * exp(-tb * 115.0)
            } else {
                0.0
            }
            val fadeIn = minOf(1.0, i / 10.0)
            val fadeOut = minOf(1.0, (numSamples - i) / 44.0)
            val combined = (0.46 * clickBar + 0.62 * bottom) * fadeIn * fadeOut
            samples[i] = (combined * 28500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // 4. Crisp Pebble Click (~16ms)
    private fun generatePebbleClick(): ShortArray {
        val numSamples = (SAMPLE_RATE * 16) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(42)
        var lpNoise = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            lpNoise = 0.65 * lpNoise + 0.35 * rng.nextDouble(-1.0, 1.0)
            val snap = lpNoise * exp(-t * 1450.0)
            val bodyFreq = 260.0 - 95.0 * (i.toDouble() / numSamples)
            val body = sin(2.0 * PI * bodyFreq * t) * exp(-t * 210.0)
            val shimmer = sin(2.0 * PI * 1480.0 * t) * exp(-t * 720.0)
            val fadeIn = minOf(1.0, i / 14.0)
            val fadeOut = (1.0 - (i.toDouble() / numSamples)).coerceIn(0.0, 1.0)
            val mixed = (0.48 * snap + 0.42 * body + 0.18 * shimmer) * fadeIn * fadeOut
            samples[i] = (mixed * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // 5. Dew & Mist Drop (~34ms)
    private fun generateDewDrop(): ShortArray {
        val numSamples = (SAMPLE_RATE * 34) / 1000
        val samples = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val progress = i.toDouble() / numSamples
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 420.0 + 540.0 * (progress * progress)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * progress) * exp(-t * 58.0)
            val wave = 0.85 * sin(phase) + 0.15 * sin(phase * 2.0)
            samples[i] = (wave * env * 27500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // 6. Quiet Felt Damp (~18ms)
    private fun generateSoftMatte(): ShortArray {
        val numSamples = (SAMPLE_RATE * 18) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(7)
        var lp = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / numSamples
            lp = 0.82 * lp + 0.18 * rng.nextDouble(-1.0, 1.0)
            val thump = sin(2.0 * PI * (185.0 - 70.0 * p) * t) * exp(-t * 175.0)
            val velvet = lp * exp(-t * 620.0)
            val fadeIn = minOf(1.0, i / 24.0)
            val fadeOut = (1.0 - p)
            val combined = (0.72 * thump + 0.28 * velvet) * fadeIn * fadeOut
            samples[i] = (combined * 25000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // Warm Poron-damped Spacebar Stabilizer Thock (~46ms)
    private fun generateSpaceStabilizer(): ShortArray {
        val numSamples = (SAMPLE_RATE * 46) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(99)
        var lp = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / numSamples
            lp = 0.76 * lp + 0.24 * rng.nextDouble(-1.0, 1.0)
            val lowBody = sin(2.0 * PI * (175.0 - 75.0 * p) * t) * exp(-t * 78.0)
            val barClick = lp * exp(-t * 880.0)
            val fadeIn = minOf(1.0, i / 22.0)
            val fadeOut = minOf(1.0, (numSamples - i) / 58.0)
            val mixed = (0.76 * lowBody + 0.28 * barClick) * fadeIn * fadeOut
            samples[i] = (mixed * 30500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // Snappy Stabilized Spacebar for Hall Effect Magnetic (~34ms)
    private fun generateSpaceHallEffect(): ShortArray {
        val numSamples = (SAMPLE_RATE * 34) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(314)
        var lp = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / numSamples
            lp = 0.56 * lp + 0.44 * rng.nextDouble(-1.0, 1.0)
            val body = sin(2.0 * PI * (245.0 - 95.0 * p) * t) * exp(-t * 115.0)
            val clack = sin(2.0 * PI * 720.0 * t) * exp(-t * 360.0)
            val snap = lp * exp(-t * 1100.0)
            val fadeIn = minOf(1.0, i / 16.0)
            val fadeOut = minOf(1.0, (numSamples - i) / 44.0)
            val mixed = (0.58 * body + 0.28 * clack + 0.24 * snap) * fadeIn * fadeOut
            samples[i] = (mixed * 29500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    // Crisp Backspace Detent Snap (~14ms)
    private fun generateDeleteSnap(): ShortArray {
        val numSamples = (SAMPLE_RATE * 14) / 1000
        val samples = ShortArray(numSamples)
        val rng = Random(2026)
        var lp = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / numSamples
            lp = 0.50 * lp + 0.50 * rng.nextDouble(-1.0, 1.0)
            val crisp = lp * exp(-t * 1550.0)
            val tone = sin(2.0 * PI * (340.0 + 180.0 * p) * t) * exp(-t * 280.0)
            val fadeIn = minOf(1.0, i / 12.0)
            val fadeOut = 1.0 - p
            val mixed = (0.52 * crisp + 0.48 * tone) * fadeIn * fadeOut
            samples[i] = (mixed * 27000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    private fun writeWav(file: File, pcmData: ShortArray) {
        val totalAudioLen = pcmData.size * 2
        val totalDataLen = totalAudioLen + 36
        val byteRate = SAMPLE_RATE * 2

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = 1; header[23] = 0
        header[24] = (SAMPLE_RATE and 0xff).toByte()
        header[25] = ((SAMPLE_RATE shr 8) and 0xff).toByte()
        header[26] = ((SAMPLE_RATE shr 16) and 0xff).toByte()
        header[27] = ((SAMPLE_RATE shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = 2; header[33] = 0
        header[34] = 16; header[35] = 0

        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()

        FileOutputStream(file).use { out ->
            out.write(header)
            val byteBuf = ByteBuffer.allocate(pcmData.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in pcmData) {
                byteBuf.putShort(sample)
            }
            out.write(byteBuf.array())
        }
    }
}
