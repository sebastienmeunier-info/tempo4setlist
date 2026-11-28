package com.drummer.metronome

import android.media.SoundPool
import kotlin.concurrent.withLock

class MetronomeEngine(
    private val pool: SoundPool,
    private val sounds: Map<SoundFactory.SoundType, Pair<Int, Int>>
) {
    @Volatile var beatsPerBar: Int = 4
    @Volatile var bpm: Int = 100
    @Volatile var volume: Float = 0.8f
    @Volatile var sound: SoundFactory.SoundType = SoundFactory.SoundType.CLICK

    var onBeat: ((beatIndex: Int) -> Unit)? = null

    private val lock = Object()
    private var running = false
    private var thread: Thread? = null

    fun start() {
        synchronized(lock) {
            if (running) return
            running = true
            thread = Thread {
                var beat = 0
                var next = System.nanoTime()
                val period: () -> Long = { 60_000_000_000L / bpm.coerceIn(20, 300) }
                while (running) {
                    val b = beat
                    val (normal, accent) = sounds[sound] ?: sounds.values.first()
                    val id = if (b == 0) accent else normal
                    pool.play(id, volume, volume, 1, 0, 1f)
                    onBeat?.invoke(b)
                    beat = (b + 1) % beatsPerBar.coerceIn(1, 16)
                    next += period()
                    val sleep = (next - System.nanoTime()) / 1_000_000
                    if (sleep > 0) {
                        try {
                            Thread.sleep(sleep, ((next - System.nanoTime()) % 1_000_000).toInt().coerceAtLeast(0))
                        } catch (_: InterruptedException) {
                            return@Thread
                        }
                    }
                }
            }.also { it.start() }
        }
    }

    fun stop() {
        synchronized(lock) {
            running = false
            thread?.interrupt()
            thread = null
        }
    }

    fun release() {
        stop()
        pool.release()
    }
}
