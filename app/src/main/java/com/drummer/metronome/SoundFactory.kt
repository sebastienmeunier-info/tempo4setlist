package com.drummer.metronome

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

object SoundFactory {

    enum class SoundType(val label: String) {
        CLICK("Clic sec"),
        WOODBLOCK("Bloc de bois"),
        BEEP("Bip électronique"),
        RIM("Rim de caisse claire")
    }

    private const val SAMPLE_RATE = 44100

    fun build(context: Context): Pair<SoundPool, Map<SoundType, Pair<Int, Int>>> {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()

        val ids = mutableMapOf<SoundType, Pair<Int, Int>>()
        SoundType.values().forEachIndexed { index, type ->
            val normal = pool.load(writeTemp(context, "m_normal_$index", getWav(type, false)).absolutePath, 1)
            val accent = pool.load(writeTemp(context, "m_accent_$index", getWav(type, true)).absolutePath, 1)
            ids[type] = normal to accent
        }
        return pool to ids
    }

    private fun getWav(type: SoundType, accent: Boolean): ByteArray =
        wav(generate(type, accent))

    private fun generate(type: SoundType, accent: Boolean): ShortArray {
        val len = (SAMPLE_RATE * 0.12).toInt()
        val data = ShortArray(len)
        val baseFreq = when (type) {
            SoundType.CLICK -> 2200.0
            SoundType.WOODBLOCK -> 900.0
            SoundType.BEEP -> 880.0
            SoundType.RIM -> 350.0
        } * if (accent) 1.5 else 1.0
        val gain = if (accent) 1.0 else 0.6

        for (i in data.indices) {
            val t = i.toDouble() / SAMPLE_RATE
            val phase = 2.0 * Math.PI * baseFreq * t
            val envelope = Math.exp(-t * when (type) {
                SoundType.CLICK -> 120.0
                SoundType.WOODBLOCK -> 60.0
                SoundType.BEEP -> 25.0
                SoundType.RIM -> 45.0
            })
            val sample = when (type) {
                SoundType.CLICK -> Math.sin(phase)
                SoundType.WOODBLOCK -> Math.sin(phase) * 0.7 + Math.sin(phase * 2.7) * 0.3
                SoundType.BEEP -> Math.sin(phase)
                SoundType.RIM -> Math.sin(phase) * 0.5 +
                    (Math.random() * 2 - 1) * 0.4 * Math.exp(-t * 90.0)
            }
            data[i] = (sample * envelope * gain * Short.MAX_VALUE * 0.9).toInt().toShort()
        }
        return data
    }

    private fun wav(pcm: ShortArray): ByteArray {
        val dataSize = pcm.size * 2
        val out = java.io.ByteArrayOutputStream(44 + dataSize)
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataSize)
        out.write(header.array())
        val data = java.nio.ByteBuffer.allocate(dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) data.putShort(s)
        out.write(data.array())
        return out.toByteArray()
    }

    private fun writeTemp(context: Context, prefix: String, bytes: ByteArray): java.io.File =
        java.io.File.createTempFile(prefix, ".wav", context.cacheDir).apply {
            writeBytes(bytes)
        }
}
