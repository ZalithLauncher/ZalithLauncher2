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

import com.movtery.zalithlauncher.note_weaver.audio.effects.EchoConfig
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.format.NbsLayer
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/** 混音核心的纯 JVM 测试：调度、循环、状态机、限幅、声部预算与墙钟锚定 */
class NbsMixerCoreTest {

    private val sampleRate get() = SongTimeline.OUTPUT_RATE
    private val blockFrames get() = SongTimeline.BLOCK_FRAMES

    /** 合成音源：恒幅 [amplitude] 的 [frames] 帧单声道样本 */
    private fun sample(frames: Int = 480, amplitude: Float = 0.5f, rate: Int = 48_000) =
        DecodedSample(FloatArray(frames) { amplitude }, rate)

    private fun song(
        tempo: Float = 10f,
        lengthTicks: Int = 100,
        loop: Boolean = false,
        maxLoopCount: Int = 0,
        loopStartTick: Int = 0,
        layers: Map<Int, NbsLayer>
    ) = NbsSong(
        version = 5,
        lengthTicks = lengthTicks,
        layerCount = layers.size,
        title = "t",
        author = "a",
        originalAuthor = "",
        description = "",
        tempo = tempo,
        loop = loop,
        maxLoopCount = maxLoopCount,
        loopStartTick = loopStartTick,
        layers = layers,
        customInstruments = emptyList()
    )

    private fun note(key: Int = 45, velocity: Int = 100, panning: Int = 100, pitchCents: Int = 0) =
        NbsNote(instrument = 0, key = key, velocity = velocity, panning = panning, pitchCents = pitchCents)

    /** 每层在 [ticks] 的每个 tick 放一个音符（[layerCount] 层叠加），键位随层错开 */
    private fun denseLayers(layerCount: Int, ticks: IntRange, key: Int = 45): Map<Int, NbsLayer> =
        (0 until layerCount).associateWith { layer ->
            NbsLayer(layer, "", 100, 100, ticks.associateWith { tick -> note(key = key + layer) })
        }

    private fun core(
        song: NbsSong,
        samples: Map<Int, DecodedSample?> = mapOf(0 to sample()),
        autoPlay: Boolean = true,
        maxVoices: Int = NbsMixerCore.DEFAULT_MAX_VOICES,
        leadCapacity: Long = 0L,
        states: MutableList<NbsPlaybackState>? = null,
        noteEvents: MutableList<NbsNotePlaybackEvent>? = null
    ): NbsMixerCore {
        val core = NbsMixerCore({ states?.add(it) }, maxVoices, leadCapacity) { noteEvents?.add(it) }
        core.handleCommand(LoadCommand(buildTimeline(song), samples, autoPlay))
        return core
    }

    private fun renderBlock(core: NbsMixerCore): ShortArray {
        val block = ShortArray(blockFrames * 2)
        core.renderBlock(block)
        return block
    }

    private fun renderBlocks(core: NbsMixerCore, count: Int) {
        repeat(count) { renderBlock(core) }
    }

    private fun renderUntilFinished(core: NbsMixerCore, maxBlocks: Int = 500): Int {
        var blocks = 0
        while (core.mixState != MixState.FINISHED && blocks < maxBlocks) {
            renderBlock(core)
            blocks++
        }
        return blocks
    }

    @Test
    fun `note events report immediately per tick with sorted layer slots`() {
        val layers = mapOf(
            4 to NbsLayer(4, "", 100, 100, mapOf(1 to note())),
            1 to NbsLayer(1, "", 100, 100, mapOf(1 to note()))
        )
        val events = mutableListOf<NbsNotePlaybackEvent>()
        val core = core(song(layers = layers), noteEvents = events)
        events.clear()

        // tempo 10：tick 1 的音符位于帧 4800，渲染到所在块即上报，无需等待设备消费
        renderBlocks(core, 3)
        assertEquals(1, events.size)
        assertEquals(1, events.single().tick)
        assertEquals(setOf(0, 1), events.single().layerSlots)
        assertEquals(2, events.single().layerCount)
    }

    @Test
    fun `decode failure produces no note event`() {
        val events = mutableListOf<NbsNotePlaybackEvent>()
        val core = core(
            song = song(layers = denseLayers(1, 0..0)),
            samples = mapOf(0 to null),
            noteEvents = events
        )
        events.clear()

        renderBlock(core)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `each tick reports its own note event`() {
        val events = mutableListOf<NbsNotePlaybackEvent>()
        val core = core(song(layers = denseLayers(2, 0..1)), noteEvents = events)
        events.clear()

        renderBlocks(core, 3)

        assertEquals(2, events.size)
        assertEquals(0, events[0].tick)
        assertEquals(setOf(0, 1), events[0].layerSlots)
        assertEquals(1, events[1].tick)
        assertEquals(setOf(0, 1), events[1].layerSlots)
    }

    @Test
    fun `every note triggers exactly once at high tempo`() {
        // 30 tps（1600 帧/tick），100 tick × 8 层 = 800 音符
        val core = core(
            song(tempo = 30f, lengthTicks = 100, layers = denseLayers(8, 0..99))
        )

        val blocks = renderUntilFinished(core)

        assertEquals(MixState.FINISHED, core.mixState)
        assertEquals(800, core.triggeredNotes)
        // 160000 帧正文 + 48000 帧余音 = 208000 / 2400 ≈ 87 块
        assertTrue("blocks=$blocks should cover body + tail", blocks in 80..100)
    }

    @Test
    fun `loop wrap is seamless and drops no notes`() {
        // tempo 7 → 非块对齐的曲尾（endFrame=61714），回卷过冲区音符不得丢失
        // loopStartTick=3，无限循环；60 块恰好 = 首圈 + 2 个完整循环段
        val core = core(
            song(tempo = 7f, lengthTicks = 9, loop = true, maxLoopCount = 0, loopStartTick = 3,
                layers = denseLayers(1, 0..8))
        )
        val timeline = core.timeline!!

        renderBlocks(core, 60)

        // 首圈 9 个音符（tick 0..8），之后每圈只重放循环段 6 个（tick 3..8）
        assertEquals(9 + 6 * 2, core.triggeredNotes)
        // 60×2400 = 144000 = endFrame(61714) + 2×(endFrame-loopStart)(41143)：恰好抵达第三次回卷点
        assertEquals(timeline.endFrame, core.songFrame)
        assertEquals(MixState.PLAYING, core.mixState)

        // 第 61 块执行回卷并继续播放循环段：tick 3 的音符在回卷后立即再次触发
        renderBlock(core)
        assertEquals(timeline.loopStartFrame + blockFrames, core.songFrame)
        assertEquals(9 + 6 * 2 + 1, core.triggeredNotes)
    }

    @Test
    fun `counted loops stop after configured wraps`() {
        // 限循环 2 次：总触发 = 首圈 9 + 2 圈 × 6
        val core = core(
            song(tempo = 7f, lengthTicks = 9, loop = true, maxLoopCount = 2, loopStartTick = 3,
                layers = denseLayers(1, 0..8))
        )

        renderUntilFinished(core)

        assertEquals(MixState.FINISHED, core.mixState)
        assertEquals(9 + 6 * 2, core.triggeredNotes)
        assertEquals(0, core.loopsLeft)
    }

    @Test
    fun `disabling song loop stops at the natural end and clears loop state`() {
        val states = ArrayList<NbsPlaybackState>()
        val core = core(
            song(tempo = 7f, lengthTicks = 9, loop = true, maxLoopCount = 0, loopStartTick = 3,
                layers = denseLayers(1, 0..8)),
            states = states
        )
        assertTrue(states.last().loopEnabled)
        assertEquals(0, states.last().loopRemaining)

        assertEquals(SinkOp.NONE, core.handleCommand(SetLoopEnabledCommand(false)))
        renderUntilFinished(core)

        assertFalse(core.loopEnabled)
        assertFalse(states.last().loopEnabled)
        assertEquals(null, states.last().loopRemaining)
        assertEquals(MixState.FINISHED, core.mixState)
        assertEquals(9, core.triggeredNotes)
    }

    @Test
    fun `loop can be reenabled without changing the song configuration`() {
        val core = core(
            song(tempo = 7f, lengthTicks = 9, loop = true, maxLoopCount = 1, loopStartTick = 3,
                layers = denseLayers(1, 0..8))
        )
        core.handleCommand(SetLoopEnabledCommand(false))
        core.handleCommand(SetLoopEnabledCommand(true))

        renderUntilFinished(core)

        assertTrue(core.timeline!!.loopEnabled)
        assertTrue(core.loopEnabled)
        assertEquals(9 + 6, core.triggeredNotes)
        assertEquals(0, core.loopsLeft)
    }

    @Test
    fun `enabling loop does not force a song without a loop section to repeat`() {
        val core = core(
            song(tempo = 7f, lengthTicks = 9, loop = false, loopStartTick = 3,
                layers = denseLayers(1, 0..8))
        )

        core.handleCommand(SetLoopEnabledCommand(true))
        renderUntilFinished(core)

        assertFalse(core.loopEnabled)
        assertEquals(MixState.FINISHED, core.mixState)
        assertEquals(9, core.triggeredNotes)
    }

    @Test
    fun `natural end enters finished after tail and reports stopped`() {
        val states = ArrayList<NbsPlaybackState>()
        val core = core(
            song(lengthTicks = 4, layers = denseLayers(1, 0..3)),
            states = states
        )

        renderUntilFinished(core)

        assertEquals(MixState.FINISHED, core.mixState)
        core.emitState()
        val last = states.last()
        assertEquals(NbsPlayState.STOPPED, last.playState)
        assertEquals(4, last.totalTicks)
        assertTrue(last.currentTick in 0..3)
    }

    @Test
    fun `pause freezes position and resume continues`() {
        val core = core(song(lengthTicks = 100, layers = denseLayers(1, 0..99)))
        renderBlocks(core, 3)

        assertEquals(SinkOp.PAUSE, core.handleCommand(PauseCommand))
        val frozen = core.songFrame
        assertFalse(core.isPlaying)

        assertEquals(SinkOp.NONE, core.handleCommand(PlayCommand))
        assertTrue(core.isPlaying)
        renderBlock(core)

        assertEquals(frozen + blockFrames, core.songFrame)
    }

    @Test
    fun `seek while playing flushes and keeps playing from target`() {
        val core = core(song(lengthTicks = 100, layers = denseLayers(1, 0..99)))
        renderBlocks(core, 3)

        assertEquals(SinkOp.FLUSH, core.handleCommand(SeekCommand(10)))

        assertEquals(MixState.PLAYING, core.mixState)
        assertEquals(core.timeline!!.frameOfTick(10), core.songFrame)
        assertTrue(core.voices.isEmpty())
        assertEquals(0L, core.writtenFrames)
    }

    @Test
    fun `seek while stopped moves position without playing`() {
        val core = core(song(lengthTicks = 100, layers = denseLayers(1, 0..99)), autoPlay = false)

        assertEquals(SinkOp.NONE, core.handleCommand(SeekCommand(50)))

        assertEquals(MixState.READY, core.mixState)
        assertEquals(core.timeline!!.frameOfTick(50), core.songFrame)
        // 从 seek 位置开播
        assertEquals(SinkOp.FLUSH, core.handleCommand(PlayCommand))
        assertEquals(MixState.PLAYING, core.mixState)
    }

    @Test
    fun `replay from finished restarts at zero with loop count reset`() {
        val core = core(
            song(lengthTicks = 9, tempo = 7f, loop = true, maxLoopCount = 1, loopStartTick = 3,
                layers = denseLayers(1, 0..8))
        )
        renderUntilFinished(core)
        assertEquals(MixState.FINISHED, core.mixState)
        assertEquals(0, core.loopsLeft)

        assertEquals(SinkOp.FLUSH, core.handleCommand(PlayCommand))

        assertEquals(MixState.PLAYING, core.mixState)
        assertEquals(0L, core.songFrame)
        assertEquals(1, core.loopsLeft) // 循环次数随重播重置
    }

    @Test
    fun `load while playing switches song immediately`() {
        val core = core(song(lengthTicks = 100, layers = denseLayers(1, 0..99)))
        renderBlocks(core, 5)
        assertEquals(MixState.PLAYING, core.mixState)
        assertTrue(core.voices.isNotEmpty())

        val songB = song(lengthTicks = 40, layers = denseLayers(1, 0..39))
        val op = core.handleCommand(LoadCommand(buildTimeline(songB), mapOf(0 to sample()), autoPlay = true))

        assertEquals(SinkOp.FLUSH, op) // 旧流作废：切歌不残留旧音频
        assertEquals(MixState.PLAYING, core.mixState)
        assertEquals(0L, core.songFrame)
        assertEquals(0L, core.writtenFrames)
        assertTrue(core.voices.isEmpty())
        assertEquals(40, core.timeline!!.lengthTicks)
    }

    @Test
    fun `load without autoplay stays ready`() {
        val states = ArrayList<NbsPlaybackState>()
        val core = core(
            song(lengthTicks = 10, layers = denseLayers(1, 0..9)),
            autoPlay = false, states = states
        )

        assertEquals(MixState.READY, core.mixState)
        assertEquals(NbsPlayState.STOPPED, states.last().playState)
        assertEquals(10, states.last().totalTicks)
    }

    @Test
    fun `limiter does not step the output across block boundaries`() {
        // 底噪 0.9 恒幅长音，瞬态落在块 1 中段（帧 3200）：逐样本限幅只在瞬态超幅处压，
        // 未过载的帧（含块边界与瞬态之前的帧）输出必须保持连续
        val layers = mapOf(
            0 to NbsLayer(0, "", 100, 100, mapOf(0 to note())),
            1 to NbsLayer(1, "", 100, 100, mapOf(2 to NbsNote(instrument = 1, key = 45, velocity = 100, panning = 100, pitchCents = 0)))
        )
        val core = core(
            song(tempo = 30f, lengthTicks = 8, layers = layers),
            samples = mapOf(
                0 to sample(frames = 4800, amplitude = 0.9f),
                1 to sample(frames = 4800, amplitude = 0.9f)
            )
        )

        val block0 = renderBlock(core) // 帧 [0, 2400)：仅底噪 0.9
        val block1 = renderBlock(core) // 帧 [2400, 4800)：帧 3200 起叠加，块峰值 1.8×0.707 ≈ 1.27

        // 块边界连续性：底噪未过载，前后块的输出幅值必须一致（无预压制台阶）
        val tail = block0[(blockFrames - 1) * 2]
        assertEquals(tail, block1[0])
        assertEquals(tail, block1[(blockFrames / 3 - 1) * 2]) // 瞬态（块内偏移 800）之前的帧同样不受影响

        // 峰值恰好压到满幅，不越限
        var maxAmp = 0
        for (s in block1) maxAmp = maxOf(maxAmp, abs(s.toInt()))
        assertTrue("peak $maxAmp must not clip", maxAmp <= 32767)
    }

    @Test
    fun `limiter prevents clipping under dense chord`() {
        // 64 层同 tick 相同音符叠加峰值约 45，限幅器必须压到安全增益
        val loudLayers = (0 until 64).associateWith { l -> NbsLayer(l, "", 100, 100, mapOf(0 to note())) }
        val loud = mapOf(0 to sample(frames = 4800, amplitude = 1.0f))
        val core = core(
            song(lengthTicks = 10, layers = loudLayers),
            samples = loud
        )

        val block = renderBlock(core)

        var max = 0
        for (s in block) max = maxOf(max, abs(s.toInt()))
        assertTrue("peak $max must not clip", max <= 32767)
        assertTrue("limiter should engage hard, gain=${core.limiterGain}", core.limiterGain < 0.05f)
    }

    @Test
    fun `limiter releases slowly after loud passage`() {
        val loudLayers = (0 until 64).associateWith { l -> NbsLayer(l, "", 100, 100, mapOf(0 to note())) }
        val loud = mapOf(0 to sample(frames = 4800, amplitude = 1.0f))
        val core = core(
            song(lengthTicks = 10, layers = loudLayers),
            samples = loud
        )
        renderBlock(core)
        assertTrue(core.limiterGain < 0.05f)

        // 音符播完后继续渲染静音块：按 0.05/块 恢复（约 1s 回满）
        renderUntilFinished(core)
        renderBlocks(core, 120)

        assertEquals(1f, core.limiterGain, 1e-4f)
    }

    @Test
    fun `voice cap steals nearly finished voices`() {
        // 上限 4，同 tick 8 音符长样本：全部触发但活跃 voice 不超上限
        val longSample = mapOf(0 to sample(frames = 48000, amplitude = 0.5f))
        val core = core(
            song(lengthTicks = 10, layers = denseLayers(8, 0..0)),
            samples = longSample,
            maxVoices = 4
        )

        renderBlock(core)

        assertEquals(8, core.triggeredNotes)
        assertEquals(4, core.voices.size)
    }

    @Test
    fun `pitch rate matches NBS formula`() {
        // NBS: pitch = 0.5×2^((key+inst.key-78+pit/100)/12)，本实现等价形式 rate = src/out×2^((key-45+offset+pit/100)/12)
        val sample441 = mapOf(0 to sample(rate = 44_100))

        // key 45 → 原速
        val c1 = core(song(lengthTicks = 10, layers = denseLayers(1, 0..0, key = 45)), samples = sample441)
        renderBlock(c1)
        assertEquals(44_100f / 48_000f, c1.voices[0].rate, 1e-5f)

        // key 57 → 高八度 ×2
        val c2 = core(song(lengthTicks = 10, layers = denseLayers(1, 0..0, key = 57)), samples = sample441)
        renderBlock(c2)
        assertEquals(44_100f / 48_000f * 2f, c2.voices[0].rate, 1e-5f)

        // 细分音高 +100 音分 → 半音
        val c3 = core(
            song(lengthTicks = 10, layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(key = 45, pitchCents = 100)))
            )),
            samples = sample441
        )
        renderBlock(c3)
        val expect = 44_100.0 / 48_000.0 * 2.0.pow(1.0 / 12.0)
        assertEquals(expect.toFloat(), c3.voices[0].rate, 1e-5f)
    }

    @Test
    fun `notes with unresolved instrument are silent`() {
        val core = core(
            song(lengthTicks = 10, layers = denseLayers(2, 0..9)),
            samples = mapOf(0 to null) // 解码失败：静音
        )

        val blocks = renderUntilFinished(core)

        assertEquals(0, core.triggeredNotes)
        assertEquals(MixState.FINISHED, core.mixState)
        assertTrue(blocks > 0)
    }

    @Test
    fun `zero tempo is clamped instead of crashing`() {
        // NBS 运行时把 tempo 下限钳到 0.25：对齐之而非抛异常
        val timeline = buildTimeline(song(tempo = 0f, lengthTicks = 10, layers = emptyMap()))

        assertEquals(192_000L, timeline.tickFrames[1])
    }

    @Test
    fun `events landing on block edge frames are triggered`() {
        // 高速度下事件帧可恰好落在块最后一帧（tempo 43.46 的帧位截断），调度窗口加宽必须兜住
        val core = core(
            song(tempo = 43.46f, lengthTicks = 8335,
                layers = mapOf(0 to NbsLayer(0, "", 100, 100, mapOf(4861 to note(), 7034 to note()))))
        )

        renderUntilFinished(core, maxBlocks = 5000)

        assertEquals(2, core.triggeredNotes)
    }

    @Test
    fun `state flow reflects lifecycle transitions`() {
        val states = ArrayList<NbsPlaybackState>()
        val core = core(
            song(lengthTicks = 100, layers = denseLayers(1, 0..99)),
            autoPlay = false, states = states
        )
        assertEquals(NbsPlayState.STOPPED, states.last().playState)

        core.handleCommand(PlayCommand)
        assertEquals(NbsPlayState.PLAYING, states.last().playState)

        core.handleCommand(PauseCommand)
        assertEquals(NbsPlayState.PAUSED, states.last().playState)

        core.handleCommand(PlayCommand)
        assertEquals(NbsPlayState.PLAYING, states.last().playState)
    }

    @Test
    fun `progress accounts for unconsumed buffer`() {
        val states = ArrayList<NbsPlaybackState>()
        val core = core(song(lengthTicks = 100, layers = denseLayers(1, 0..99)), states = states)
        renderBlocks(core, 4) // 写入 4 块未消费
        core.consumedFrames = blockFrames.toLong() // 设备只播完 1 块

        core.emitState()

        // 调度在 4 块处，消费在 1 块处 → 对外进度回退到消费位置：uiFrame = 2400 帧 = tick 0
        val expected = core.timeline!!.tickOfFrame(blockFrames.toLong())
        assertEquals(expected, states.last().currentTick)
        assertEquals(NbsPlayState.PLAYING, states.last().playState)
    }

    @Test
    fun `velocity and pan flow into rendered audio`() {
        // 单音符 velocity=50 → 输出幅值约为样本幅值 × 0.5（恒功率居中 ×√0.5）
        val core = core(
            song(lengthTicks = 10, layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(velocity = 50)))
            )),
            samples = mapOf(0 to sample(frames = 4800, amplitude = 1.0f))
        )

        val block = renderBlock(core)

        val first = abs(block[0].toInt()) / 32767f
        assertEquals(0.5f * 0.7071f, first, 0.01f)
    }

    @Test
    fun `budget shrinks under overload but tempo keeps pace`() {
        // 预算目标压到 1ns 迫使预算收缩到下限：代价是裁 voice，调度游标仍按块精确推进
        val core = core(
            song(lengthTicks = 200, layers = denseLayers(128, 0..0)),
            samples = mapOf(0 to sample(frames = 48_000)),
            maxVoices = 128
        )
        core.budgetTargetNs = 1L

        for (block in 1..8) {
            renderBlock(core)
            assertEquals("tempo must not drag at block $block", block * blockFrames.toLong(), core.songFrame)
            assertTrue("voices ${core.voices.size} over budget ${core.voiceBudget}", core.voices.size <= core.voiceBudget)
        }

        assertEquals(min(NbsMixerCore.BUDGET_FLOOR, 128), core.voiceBudget)
        assertEquals(128, core.triggeredNotes) // 起音调度不受预算影响
        assertEquals(0, core.skippedEvents) // 未消费，锚定不触发
    }

    @Test
    fun `budget recovers toward ceiling when render cost is low`() {
        val core = core(
            song(lengthTicks = 200, layers = denseLayers(128, 0..0)),
            samples = mapOf(0 to sample(frames = 48_000)),
            maxVoices = 128
        )
        core.budgetTargetNs = 1L
        renderBlocks(core, 8)
        assertTrue("budget should floor, got ${core.voiceBudget}", core.voiceBudget <= NbsMixerCore.BUDGET_FLOOR)

        // 余量充足（目标放到极大）：预算逐块回升向上限
        core.budgetTargetNs = Long.MAX_VALUE
        renderBlocks(core, 20)

        assertEquals(128, core.voiceBudget)
    }

    /** 锚定测试通用谱面：tempo 10（4800 帧/tick），tick 帧位 0 / 9600 / 24000 / 28800 */
    private fun anchorSong() = song(
        lengthTicks = 40,
        layers = mapOf(
            0 to NbsLayer(0, "", 100, 100, mapOf(
                0 to note(), 2 to note(), 5 to note(), 6 to note()
            ))
        )
    )

    /** 建立稳态缓冲深度：逐块渲染，每块后令消费游标落在满缓冲处（written - 19200） */
    private fun renderSteady(core: NbsMixerCore, blocks: Int) {
        repeat(blocks) {
            renderBlock(core)
            core.consumedFrames = core.writtenFrames - 19_200
        }
    }

    @Test
    fun `anchor fast forwards when lead dips below steady floor`() {
        // leadCapacity 19200（8 块缓冲）：稳态建立后制造 300ms 供给赤字，
        // 快进量 = 稳态下沿与当前深度之差，跳过区间内的事件不再触发（节拍优先）
        val core = core(anchorSong(), leadCapacity = 19_200L)
        renderSteady(core, 10)
        assertEquals(2, core.triggeredNotes) // tick 0、tick 2 已触发
        assertEquals(0, core.skippedEvents)

        core.consumedFrames += 14_400 // lead 19200 → 4800，跌破下沿 14400
        renderBlock(core)

        // jump = 14400 - 4800 = 9600（200ms）：tick 5（帧 24000）、tick 6（帧 28800）被跳过
        assertEquals((10 * blockFrames + 9_600 + blockFrames).toLong(), core.songFrame)
        assertEquals(11 * blockFrames.toLong(), core.outputFrames)
        assertEquals(core.writtenFrames - 9_600, core.outputFrames)
        assertEquals(2, core.skippedEvents)
        assertEquals(2, core.triggeredNotes)
        assertEquals(MixState.PLAYING, core.mixState)
    }

    @Test
    fun `anchor stays idle when lead dips within tolerance`() {
        val core = core(anchorSong(), leadCapacity = 19_200L)
        renderSteady(core, 10)

        core.consumedFrames += 2_400 // lead 16800，仍在下沿 14400 之上
        renderBlock(core)

        assertEquals(11 * blockFrames.toLong(), core.songFrame) // 恰好推进一块，无快进
        assertEquals(0, core.skippedEvents)
    }

    @Test
    fun `anchor stays idle before the lead reaches steady state`() {
        // 流刚起步、缓冲未满：不武装，深度异常也不跳（避免开局误跳过开头音符）
        val core = core(anchorSong(), leadCapacity = 19_200L)
        renderBlocks(core, 2)
        core.consumedFrames = core.writtenFrames + 4_800 // lead = -4800，若武装必触发

        renderBlock(core)

        assertEquals(3 * blockFrames.toLong(), core.songFrame)
        assertEquals(0, core.skippedEvents)
    }

    @Test
    fun `echo beyond dry tail is rendered before natural finish`() {
        val core = core(song(lengthTicks = 1, layers = denseLayers(1, 0..0)))
        core.handleCommand(
            SetEffectsCommand(
                MasterEffectsConfig(
                    echo = EchoConfig(enabled = true, delayMs = 1_500f, feedback = 0f, wet = 1f)
                )
            )
        )
        val echoFrame = 72_000
        var renderedFrames = 0
        var echoRendered = false
        while (core.mixState != MixState.FINISHED && renderedFrames < sampleRate * 12) {
            val block = renderBlock(core)
            if (echoFrame in renderedFrames until renderedFrames + blockFrames) {
                val index = (echoFrame - renderedFrames) * 2
                echoRendered = block[index] != 0.toShort() || block[index + 1] != 0.toShort()
            }
            renderedFrames += blockFrames
        }

        assertTrue("first echo must survive the one-second dry tail", echoRendered)
        assertEquals(MixState.FINISHED, core.mixState)
    }

    @Test
    fun `effect tail cap starts after the last voice rather than the song end`() {
        val core = core(
            song(lengthTicks = 1, layers = denseLayers(1, 0..0)),
            samples = mapOf(0 to sample(frames = sampleRate * 11))
        )
        core.handleCommand(
            SetEffectsCommand(
                MasterEffectsConfig(
                    echo = EchoConfig(enabled = true, delayMs = 10f, feedback = 0.9f, wet = 1f)
                )
            )
        )

        renderBlocks(core, sampleRate * 11 / blockFrames + 2)

        assertEquals(MixState.RING_OUT, core.mixState)
    }
}
