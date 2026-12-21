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

package com.movtery.petlib.engine

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RenderTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    @Test
    fun legacyZeroOrNanTargetYOffsetPreservesBasisAndMatrixBits() {
        val view = Vec2(225f, 262f)
        for (distance in listOf(1f, 2.25f)) {
            val original = legacyBasisWithDistance(view, distance)
            for (targetYOffset in listOf(0f, Float.NaN)) {
                val shifted = legacyBasisWithCamera(view, distance, targetYOffset)
                assertBits("right", original.right, shifted.right)
                assertBits("up", original.up, shifted.up)
                assertBits("dir", original.dir, shifted.dir)
                assertEquals(original.scale.toBits(), shifted.scale.toBits())
                assertBits("origin", original.origin, shifted.origin)
                for (point in listOf(Vec3.ZERO, Vec3(8f, 32f, -4f), Vec3(-6f, 18f, 3f))) {
                    val a = original.projectView(point)
                    val b = shifted.projectView(point)
                    assertBits("proj", a.first, b.first)
                    assertEquals(a.second.toBits(), b.second.toBits())
                }
                assertTrue(
                    legacyViewProjection(view.x, view.y, distance).toColsArray()
                        .contentEquals(
                            legacyViewProjectionWithCamera(view.x, view.y, distance, targetYOffset)
                                .toColsArray(),
                        ),
                )
            }
        }
    }

    private fun assertBits(label: String, a: Vec3, b: Vec3) {
        assertEquals("$label.x", a.x.toBits(), b.x.toBits())
        assertEquals("$label.y", a.y.toBits(), b.y.toBits())
        assertEquals("$label.z", a.z.toBits(), b.z.toBits())
    }

    @Test
    fun legacyTargetYOffsetShiftsImageDownWithMatchingGpuAndGaze() {
        val view = Vec2(225f, 262f)
        val distance = 1.7f
        val targetYOffset = 6.5f
        val original = legacyBasisWithCamera(view, distance, 0f)
        val shifted = legacyBasisWithCamera(view, distance, targetYOffset)
        val gaze = GazeRig.legacyWithCamera(view, distance, targetYOffset)
        assertBits("right", original.right, shifted.right)
        assertBits("up", original.up, shifted.up)
        assertBits("dir", original.dir, shifted.dir)
        assertEquals(original.scale.toBits(), shifted.scale.toBits())
        assertVec3Near(Vec3(0f, 15f + targetYOffset, 0f), shifted.origin, 0f)

        val horizontal = sqrt(30f * 30f + 70f * 70f)
        val baseElevation = atan2(23f, horizontal)
        val expectedDy = targetYOffset * cos(baseElevation) * original.scale
        val gpu = legacyViewProjectionWithCamera(view.x, view.y, distance, targetYOffset)
        for (point in listOf(Vec3.ZERO, Vec3(8f, 32f, -4f), Vec3(-6f, 18f, 3f))) {
            val before = original.projectView(point).first
            val expected = shifted.projectView(point).first
            assertTrue(Math.abs(expected.x - before.x) < 1e-4f)
            assertTrue(
                "screenY delta: ${expected.y - before.y} != $expectedDy",
                Math.abs(expected.y - before.y - expectedDy) < 1e-4f,
            )
            val gazePoint = gaze.basis.projectView(point)
            assertBits("gaze", expected, gazePoint.first)

            val clip = mulVec4(gpu, point.x, point.y, point.z)
            val actual = Vec3(
                (clip[0] / clip[3] + 1f) * view.x * 0.5f,
                (1f - clip[1] / clip[3]) * view.y * 0.5f,
                clip[2] / clip[3],
            )
            assertTrue("x: $actual != $expected", Math.abs(actual.x - expected.x) < 1e-4f)
            assertTrue("y: $actual != $expected", Math.abs(actual.y - expected.y) < 1e-4f)
            assertTrue(Math.abs(actual.z - expected.z / 256f) < 1e-6f)
        }
    }

    /** 列主序矩阵乘 (x, y, z, 1)。 */
    private fun mulVec4(m: Mat4, x: Float, y: Float, z: Float): FloatArray {
        val c = m.toColsArray()
        return floatArrayOf(
            c[0] * x + c[4] * y + c[8] * z + c[12],
            c[1] * x + c[5] * y + c[9] * z + c[13],
            c[2] * x + c[6] * y + c[10] * z + c[14],
            c[3] * x + c[7] * y + c[11] * z + c[15],
        )
    }

    @Test
    fun boxFilterTilesTheSourceExactlyOnce() {
        for ((src, dst) in listOf(900 to 360, 630 to 420, 540 to 270, 3 to 7)) {
            val filter = boxFilter(src, dst)
            assertEquals(dst, filter.size)
            val covered = LongArray(src)
            for (entry in filter) {
                assertTrue(entry.start < src)
                for ((j, factor) in entry.factors.withIndex()) {
                    assertTrue(factor > 0)
                    covered[entry.start + j] += factor.toLong()
                }
            }
            assertTrue(
                "$src->$dst: ${covered.contentToString()}",
                covered.all { it == 256L },
            )
        }
    }

    @Test
    fun downsampleAveragesPremultipliedColors() {
        val frame = Frame(4, 4, withInstances = true)
        // 两行不透明红（预乘 RGBA），两行半透明红。
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val off = (y * 4 + x) * 4
                val v = if (y < 2) {
                    byteArrayOf(255.toByte(), 0, 0, 255.toByte())
                } else {
                    byteArrayOf(128.toByte(), 0, 0, 128.toByte())
                }
                v.copyInto(frame.pixels, off)
            }
        }
        val out = ByteArray(2 * 2 * 4)
        frame.presentInto(out, 2, 2)
        // 上行 = 不透明红；下行 = 一半透明 → 预乘减半。
        assertEquals(255, out[0].toInt() and 0xFF)
        assertEquals(0, out[1].toInt() and 0xFF)
        assertEquals(0, out[2].toInt() and 0xFF)
        assertEquals(255, out[3].toInt() and 0xFF)
        assertEquals(255, out[4].toInt() and 0xFF)
        assertEquals(0, out[5].toInt() and 0xFF)
        assertEquals(0, out[6].toInt() and 0xFF)
        assertEquals(255, out[7].toInt() and 0xFF)
        assertEquals(128, out[8].toInt() and 0xFF)
        assertEquals(0, out[9].toInt() and 0xFF)
        assertEquals(0, out[10].toInt() and 0xFF)
        assertEquals(128, out[11].toInt() and 0xFF)
    }

    @Test
    fun downsampleExactDoubleMatchesWeightedReference() {
        val frame = Frame(4, 4, withInstances = true)
        for (i in 0 until frame.pixels.size / 4) {
            frame.pixels[i * 4] = (i * 53 % 256).toByte()
            frame.pixels[i * 4 + 1] = (i * 97 % 256).toByte()
            frame.pixels[i * 4 + 2] = (i * 29 % 256).toByte()
            frame.pixels[i * 4 + 3] = (i * 11 % 255).toByte()
        }
        val out = ByteArray(2 * 2 * 4)
        frame.presentInto(out, 2, 2)
        // 参考值：按通用盒式滤波权重（每源像素 256/256）逐通道独立计算。
        for (y in 0 until 2) {
            for (x in 0 until 2) {
                val expected = ByteArray(4)
                for (ch in 0 until 4) {
                    var acc = 0L
                    for (dy in 0 until 2) {
                        for (dx in 0 until 2) {
                            val si = ((y * 2 + dy) * 4 + x * 2 + dx) * 4 + ch
                            acc += (frame.pixels[si].toInt() and 0xFF) * 65536L
                        }
                    }
                    expected[ch] = ((acc + 131072L) / 262144L).toByte()
                }
                val off = (y * 2 + x) * 4
                assertTrue(
                    "pixel ($x,$y)",
                    expected.contentEquals(out.copyOfRange(off, off + 4)),
                )
            }
        }
    }

    /** 矩形清屏的不变量：零写入的一帧必须不留任何上一帧痕迹。 */
    @Test
    fun drawClearsEverythingLeftByThePreviousFrame() {
        val light = Lighting(LightingParams())

        val frame = Frame(8, 8, withInstances = true)
        // 人为留下上一帧的写入痕迹与深度
        for (y in 1 until 3) {
            for (x in 2 until 5) {
                val off = (y * 8 + x) * 4
                frame.pixels[off] = 9
                frame.pixels[off + 1] = 9
                frame.pixels[off + 2] = 9
                frame.pixels[off + 3] = 255.toByte()
                frame.depth[y * 8 + x] = 1f
            }
        }
        frame.bounds = intArrayOf(2, 1, 5, 3)
        frame.drawCollected(emptyList(), emptyList(), light, false)
        assertTrue(frame.pixels.all { it.toInt() == 0 })
        assertTrue(frame.depth.all { it.isInfinite() })
    }

    /** 并行条带与单线程必须产出逐字节一致的帧。 */
    @Test
    fun parallelRasterMatchesSerialOutput() {
        fun stream(threads: Int): List<ByteArray> {
            rasterThreadOverride = threads
            val model = PetModel.create(solidPng(64, 64, intArrayOf(120, 90, 60, 255)), null)
            model.playAnimation(com.movtery.petlib.PetAnimation.Walking, 1f, true)
            val (w, h) = 150 to 170
            val frames = ArrayList<ByteArray>()
            for (i in 0 until 40) {
                val out = ByteArray(w * h * 4)
                model.render(w, h, i / 60f, 1f / 60f, out)
                frames.add(out)
            }
            return frames
        }

        val serial = stream(1)
        val parallel = stream(4)
        rasterThreadOverride = 0
        assertEquals(serial.size, parallel.size)
        for (i in serial.indices) {
            assertTrue("frame $i differs", serial[i].contentEquals(parallel[i]))
        }
    }
}

class LightingTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    @Test
    fun shadeStaysInFloorRange() {
        val p = LightingParams()
        val light = Lighting(p)
        for (n in listOf(
            Vec3(1f, 0f, 0f), Vec3(-1f, 0f, 0f), Vec3(0f, 1f, 0f),
            Vec3(0f, 0f, 1f), Vec3(0f, 0f, -1f), Vec3(1f, 1f, 1f),
        )) {
            val s = light.shade(n)
            assertTrue("$n: $s", s in 0.3f..1.6f)
        }
    }

    @Test
    fun prepareReusesLevelsOnSameParams() {
        val p = LightingParams()
        val light = Lighting(p)
        val first = light.levels()
        light.prepare(p)
        assertTrue(first === light.levels())
    }
}

class NameTagTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    @Test
    fun billboardUsesCameraPlaneAndTextureAspect() {
        val board = Billboard.create(Vec3(1f, 2f, 3f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), 5f)
        val vertices = board.vertices()
        assertEquals(2f, board.halfHeight, 1e-6f)
        assertEquals(10f, board.halfWidth, 1e-6f)
        assertVec3Near(Vec3(-9f, 2f, 5f), vertices[0].first, 1e-6f)
        assertVec3Near(Vec3(-9f, 2f, 1f), vertices[1].first, 1e-6f)
        assertEquals(0f, vertices[0].second.x, 0f)
        assertEquals(0f, vertices[0].second.y, 0f)
        assertEquals(1f, vertices[3].second.x, 0f)
        assertEquals(1f, vertices[3].second.y, 0f)
    }

    @Test
    fun headAnchorIsHalfBlockAboveHeadTop() {
        val data = ModelCache.builtinData(com.movtery.petlib.ArmModel.Classic)
        val skeleton = Skeleton(data)
        val anchor = headAnchor(skeleton.model, skeleton, false)!!
        assertTrue("anchor = $anchor", Math.abs(anchor.y - 40f) < 1e-4f)
    }

    @Test
    fun headAnchorTracksLiveHeadPose() {
        val data = ModelCache.builtinData(com.movtery.petlib.ArmModel.Classic)
        val skeleton = Skeleton(data)
        skeleton.update(Vec2.splat(100f), 0f, 0f)
        val before = headAnchor(skeleton.model, skeleton, true)!!
        val head = skeleton.model.joint("Head")!!
        skeleton.setRotation(head, Quat.fromRotationX(0.4f))
        val after = headAnchor(skeleton.model, skeleton, true)!!
        assertTrue(!before.absDiffEq(after, 0.01f))
        assertTrue(Math.abs(after.y - before.y) > 0.01f)
    }

    @Test
    fun missingHeadDisablesNameTag() {
        val data = ModelCache.cached(propGlb())
        val skeleton = Skeleton(data)
        assertTrue(headAnchor(skeleton.model, skeleton, true) == null)
    }

    @Test
    fun headAnchorAppliesGlobalYawOnce() {
        val data = ModelCache.builtinData(com.movtery.petlib.ArmModel.Classic)
        val skeleton = Skeleton(data)
        skeleton.setYawTarget(1.2f)
        skeleton.update(Vec2.splat(100f), 0f, 1f)
        val anchor = headAnchor(skeleton.model, skeleton, true)!!
        val global = globalTransform(skeleton)
        val head = skeleton.model.joint("Head")!!
        val world = ArrayList<Mat4?>(skeleton.model.nodes.size)
        repeat(skeleton.model.nodes.size) { world.add(null) }
        val chain = ArrayList<Int>()
        val headWorld = nodeWorld(skeleton.model, skeleton, Mat4.IDENTITY, head, world, chain)
        val localTop = headWorld.transformPoint3(Vec3(0f, 8f, 0f))
        val expected = global.transformPoint3(localTop) + Vec3(0f, 8f, 0f)
        assertVec3Near(expected, anchor, 0.5f)
    }
}
