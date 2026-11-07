/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.note_weaver.audio

import com.movtery.zalithlauncher.note_weaver.format.NbsLayer
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** 引擎级集成测试：真实混音线程 + 假 PCM 输出与假解码器，覆盖装载即播到释放的全流程 */
class NbsPlayerEngineTest {

    /** 假 PCM 输出：写入即记账（缓冲深度恒 0，不会武装锚定），按块延时模拟设备节流 */
    private class FakeSink(private val writeDelayMs: Long = 2) : NbsAudioSink {
        override var consumedFrames = 0L
            private set
        override val capacityFrames: Long = 19_200L
        override var started = false
            private set
        var totalWritten = 0L
            private set
        val flushCount = AtomicInteger(0)

        override fun writeBlocking(pcm: ShortArray, frameCount: Int): Int {
            Thread.sleep(writeDelayMs)
            totalWritten += frameCount
            consumedFrames += frameCount
            return frameCount
        }

        override fun ensureStarted() {
            started = true
        }

        override fun pause() {
            started = false
        }

        override fun flush() {
            started = false
            flushCount.incrementAndGet()
            consumedFrames = 0L
        }

        override fun release() {
            started = false
        }
    }

    private val fakeDecoder = NbsSampleDecoder { DecodedSample(FloatArray(480) { 0.5f }, 48_000) }

    private fun song(lengthTicks: Int, tempo: Float = 10f): Pair<NbsSong, SoundResolution> {
        val layers = mapOf(
            0 to NbsLayer(0, "", 100, 100,
                (0 until lengthTicks).associateWith { NbsNote(0, 45, 100, 100, 0) })
        )
        val song = NbsSong(
            version = 5, lengthTicks = lengthTicks, layerCount = 1,
            title = "t$lengthTicks", author = "", originalAuthor = "", description = "",
            tempo = tempo, loop = false, maxLoopCount = 0, loopStartTick = 0,
            layers = layers, customInstruments = emptyList()
        )
        val sounds = SoundResolution(
            sounds = listOf(InstrumentSound(0, "minecraft/sounds/note/harp.ogg", "36", File("fake"))),
            missing = emptySet()
        )
        return song to sounds
    }

    private fun engine(sink: FakeSink) =
        NbsPlayerEngine(InstrumentSampleBank(decoder = fakeDecoder), sink)

    @Test
    fun `load with autoplay plays through to the end`() = runBlocking {
        val sink = FakeSink()
        val engine = engine(sink)
        val (song, sounds) = song(40)

        // 先订阅再装载：假输出下播放推进极快，避免错过状态窗口
        val finished = async {
            withTimeout(10_000) {
                engine.state.first { it.playState == NbsPlayState.STOPPED && it.totalTicks == 40 }
            }
        }
        engine.load(song, sounds, autoPlay = true)
        finished.await()

        val endFrame = (40 * SongTimeline.OUTPUT_RATE / 10.0).toLong()
        assertTrue("written ${sink.totalWritten} >= endFrame $endFrame", sink.totalWritten >= endFrame)
        engine.release()
    }

    @Test
    fun `pause and resume keep the song alive`() = runBlocking {
        val sink = FakeSink(writeDelayMs = 5)
        val engine = engine(sink)
        val (song, sounds) = song(400) // 足够长：假输出下也不会在操作间隙播完

        val playing = async { withTimeout(10_000) { engine.state.first { it.playState == NbsPlayState.PLAYING } } }
        engine.load(song, sounds, autoPlay = true)
        playing.await()

        engine.pause()
        withTimeout(10_000) { engine.state.first { it.playState == NbsPlayState.PAUSED } }
        // 状态回调先于设备动作发出：等设备真正暂停
        withTimeout(10_000) { while (sink.started) kotlinx.coroutines.delay(10) }

        engine.play()
        withTimeout(10_000) { engine.state.first { it.playState == NbsPlayState.PLAYING } }
        withTimeout(10_000) { while (!sink.started) kotlinx.coroutines.delay(10) }
        engine.release()
    }

    @Test
    fun `switching song while playing flushes and plays the new one`() = runBlocking {
        val sink = FakeSink(writeDelayMs = 5)
        val engine = engine(sink)
        val (songA, soundsA) = song(400)

        val playing = async { withTimeout(10_000) { engine.state.first { it.playState == NbsPlayState.PLAYING } } }
        engine.load(songA, soundsA, autoPlay = true)
        playing.await()

        val (songB, soundsB) = song(10)
        val switched = async {
            withTimeout(10_000) {
                engine.state.first { it.playState == NbsPlayState.PLAYING && it.totalTicks == 10 }
            }
        }
        engine.load(songB, soundsB, autoPlay = true)
        switched.await()

        assertTrue(sink.flushCount.get() >= 2)
        engine.release()
    }

    @Test
    fun `replay restarts after natural finish`() = runBlocking {
        val sink = FakeSink()
        val engine = engine(sink)
        val (song, sounds) = song(8)

        val finished = async {
            withTimeout(10_000) {
                engine.state.first { it.playState == NbsPlayState.STOPPED && it.totalTicks == 8 }
            }
        }
        engine.load(song, sounds, autoPlay = true)
        finished.await()

        val replaying = async { withTimeout(10_000) { engine.state.first { it.playState == NbsPlayState.PLAYING } } }
        engine.play() // 自然结束后再播放 = 重播
        replaying.await()
        engine.release()
    }

    @Test
    fun `decode failure leaves silent instrument without crashing`() = runBlocking {
        val sink = FakeSink()
        val failingBank = InstrumentSampleBank(decoder = { null })
        val engine = NbsPlayerEngine(failingBank, sink)
        val (song, sounds) = song(4)

        val finished = async {
            withTimeout(10_000) {
                engine.state.first { it.playState == NbsPlayState.STOPPED && it.totalTicks == 4 }
            }
        }
        engine.load(song, sounds, autoPlay = true)
        val state = finished.await()

        assertEquals(0, state.decodedSamples)
        assertEquals(1, state.totalSamples)
        engine.release()
    }
}
