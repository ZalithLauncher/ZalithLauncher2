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

import com.movtery.petlib.ArmModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GltfTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    private fun load(bytes: ByteArray): Gltf.GltfDocument = Gltf.parse(bytes)

    private fun classicGltf(): Gltf.GltfDocument = load(vendoredClassicGltf())

    private fun classicGlb(): Gltf.GltfDocument = load(builtinGlb("classic-player.glb"))

    private fun nodeByName(doc: Gltf.GltfDocument, name: String): Gltf.GltfNode =
        doc.nodes.firstOrNull { it.name == name } ?: error("missing node $name")

    @Test
    fun parsesVendoredGltfAndGlbIdentically() {
        val gltf = classicGltf()
        val glb = classicGlb()
        assertEquals(gltf.nodes.size, glb.nodes.size)
        assertEquals(gltf.animations.size, glb.animations.size)
        for ((a, b) in gltf.animations.zip(glb.animations)) {
            assertEquals(a.name, b.name)
            assertEquals(a.channels.size, b.channels.size)
            for (ca in a.channels.zip(b.channels)) {
                assertTrue(ca.first.rotationKeys.contentEquals(ca.second.rotationKeys))
                assertTrue(ca.first.translationKeys.contentEquals(ca.second.translationKeys))
            }
        }
        assertEquals(gltf.meshes.size, glb.meshes.size)
        // 网格属性（UV/法线/位置/索引）也必须一致
        for (ma in gltf.meshes.zip(glb.meshes)) {
            for (pa in ma.first.primitives.zip(ma.second.primitives)) {
                assertTrue("positions", pa.first.positions.contentEquals(pa.second.positions))
                assertTrue("uvs", pa.first.uvs.contentEquals(pa.second.uvs))
                assertTrue("indices", pa.first.indices.contentEquals(pa.second.indices))
                assertEquals(pa.first.material, pa.second.material)
            }
        }
    }

    @Test
    fun headFrontFaceUvsAreVanilla() {
        for (doc in listOf(classicGltf(), classicGlb())) {
            val headNode = nodeByName(doc, "Head")
            val mesh = doc.meshes[doc.nodes[headNode.children[0]].mesh!!]
            val prim = mesh.primitives[0]
            // 全部 24 个 UV 与 vanilla 布局逐角点核对（×64 换算到像素域，
            // 容差 0.1 px 覆盖 FBX 的半纹素内缩）
            val vanilla = arrayOf(
                floatArrayOf(8f, 16f), floatArrayOf(16f, 16f), floatArrayOf(16f, 8f), floatArrayOf(8f, 8f),
                floatArrayOf(24f, 16f), floatArrayOf(32f, 16f), floatArrayOf(32f, 8f), floatArrayOf(24f, 8f),
                floatArrayOf(24f, 8f), floatArrayOf(16f, 8f), floatArrayOf(16f, 0f), floatArrayOf(24f, 0f),
                floatArrayOf(16f, 0f), floatArrayOf(8f, 0f), floatArrayOf(8f, 8f), floatArrayOf(16f, 8f),
                floatArrayOf(16f, 16f), floatArrayOf(24f, 16f), floatArrayOf(24f, 8f), floatArrayOf(16f, 8f),
                floatArrayOf(0f, 16f), floatArrayOf(8f, 16f), floatArrayOf(8f, 8f), floatArrayOf(0f, 8f),
            )
            for (k in prim.uvs.indices step 2) {
                val u = prim.uvs[k] * 64f
                val v = prim.uvs[k + 1] * 64f
                val expected = vanilla[k / 2]
                assertTrue(
                    "head uv[$k] = $u,$v (expected ${expected[0]},${expected[1]})",
                    Math.abs(u - expected[0]) < 0.1 && Math.abs(v - expected[1]) < 0.1,
                )
            }
        }
    }

    @Test
    fun vendoredNodeTreeAndMaterials() {
        val doc = classicGltf()
        assertEquals(listOf(0), doc.roots)
        for (name in arrayOf("Body", "Head", "Left_Arm", "Right_Arm", "Left_Leg", "Right_Leg", "Cape")) {
            nodeByName(doc, name)
        }
        // 左臂静止平移 (−5, 10, 0) GLTF 单位 ÷16 = (−0.3125, 0.625, 0)
        val arm = nodeByName(doc, "Left_Arm")
        assertTrue(Math.abs(arm.translation[0] - -0.3125f) < 1e-6f)
        assertTrue(Math.abs(arm.translation[1] - 0.625f) < 1e-6f)
        // 材质：Mat（皮肤）与 cape（披风）
        assertEquals(2, doc.materials.size)
        assertEquals("cape", doc.materials[1].name)
        // 披风网格绑定 cape 材质（网格在 Cape_2 子节点上）
        val capeNode = nodeByName(doc, "Cape")
        val capeChild = doc.nodes[capeNode.children[0]]
        val capeMesh = doc.meshes[capeChild.mesh ?: error("Cape_2 should have a mesh")]
        assertEquals(1, capeMesh.primitives.size)
        assertEquals(1, capeMesh.primitives[0].material)
        // 网格尺寸：每部件 24 顶点 36 索引
        val headNode = nodeByName(doc, "Head")
        val child = doc.nodes[headNode.children[0]]
        val headMesh = doc.meshes[child.mesh!!]
        assertEquals(24, headMesh.primitives[0].positions.size / 3)
        assertEquals(36, headMesh.primitives[0].indices.size)
    }

    @Test
    fun vendoredAnimationNamesAndUniformTimes() {
        val doc = classicGltf()
        val names = doc.animations.map { it.name }
        for (expected in arrayOf("idle", "idle_sub_1", "idle_sub_2", "idle_sub_3", "interact")) {
            assertTrue("missing animation $expected: $names", names.contains(expected))
        }
        val idle = doc.animations.first { it.name == "idle" }
        // idle 含 Body/Head/双臂/双腿/Cape 七条通道（节点合并后）
        assertEquals(7, idle.channels.size)
        for (channel in idle.channels) {
            val times = channel.rotationTimes
            if (times is Gltf.Times.Uniform) {
                assertTrue("fps = ${times.fps}", Math.abs(times.fps - 30f) < 0.01f)
            }
        }
    }

    @Test
    fun rejectsBadGlb() {
        try {
            Gltf.parse("not a glb".toByteArray())
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        val truncated = builtinGlb("classic-player.glb").copyOfRange(0, 10)
        try {
            Gltf.parse(truncated)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun base64DecodeMatchesExpected() {
        assertEquals(0, Gltf.base64Decode("").size)
        assertEquals("hello".toByteArray().contentEquals(Gltf.base64Decode("aGVsbG8=")), true)
        assertEquals("hello!".toByteArray().contentEquals(Gltf.base64Decode("aGVsbG8h")), true)
        assertEquals("hello".toByteArray().contentEquals(Gltf.base64Decode("aGVs\nbG8=")), true)
        try {
            Gltf.base64Decode("a=")
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        try {
            Gltf.base64Decode("aGVsbG8")
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun parsesEmbeddedMaterialTextureFromGlb() {
        val doc = Gltf.parse(propGlb())
        assertEquals(1, doc.materials.size)
        assertEquals("prop_mat", doc.materials[0].name)
        assertEquals(0, doc.materials[0].baseColorTexture)
        assertEquals(listOf(0), doc.textures)
        val png = tinyPng(200, 40, 90)
        assertEquals(1, doc.images.size)
        val data = doc.images[0] as Gltf.ImageSource.Data
        assertTrue(data.bytes.contentEquals(png))
    }

    @Test
    fun vendoredPlayerOmitsDefaultTextureDeclarations() {
        for (doc in listOf(classicGltf(), classicGlb())) {
            assertEquals(0, doc.images.size)
            assertEquals(0, doc.textures.size)
            assertTrue(doc.materials.all { it.baseColorTexture == null })
        }
    }
}

class ModelDataTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    @Test
    fun clipDurationUsesEachChannelsOwnKeyCount() {
        val clip = RuntimeClip.create(
            "mixed",
            listOf(
                0 to RuntimeChannel(
                    rotation = listOf(Quat.IDENTITY, Quat.IDENTITY),
                    rotationTimes = Gltf.Times.Uniform(10f),
                    translation = FloatArray(21 * 3),
                    translationTimes = Gltf.Times.General(floatArrayOf(0f, 0.05f)),
                )
            ),
        )
        assertTrue(Math.abs(clip.duration - 0.1f) < 1e-6f)
    }

    @Test
    fun runtimeRotationKeysMatchLegacyNormalization() {
        val doc = Gltf.parse(builtinGlb("classic-player.glb"))
        val data = ModelData.parse(builtinGlb("classic-player.glb"))
        for ((source, runtime) in doc.animations.zip(data.clips)) {
            for ((sourceChannel, runtimeEntry) in source.channels.zip(runtime.channels)) {
                val runtimeChannel = runtimeEntry.second
                val sourceKeys = sourceChannel.rotationKeys
                assertEquals(sourceKeys.size / 4, runtimeChannel.rotation.size)
                for (k in runtimeChannel.rotation.indices) {
                    val expected = Quat.fromXYZW(
                        sourceKeys[k * 4], sourceKeys[k * 4 + 1],
                        sourceKeys[k * 4 + 2], sourceKeys[k * 4 + 3],
                    ).normalize()
                    assertEquals(expected.x.toBits(), runtimeChannel.rotation[k].x.toBits())
                    assertEquals(expected.y.toBits(), runtimeChannel.rotation[k].y.toBits())
                    assertEquals(expected.z.toBits(), runtimeChannel.rotation[k].z.toBits())
                    assertEquals(expected.w.toBits(), runtimeChannel.rotation[k].w.toBits())
                }
            }
        }
    }

    @Test
    fun builtinModelsParseAndCache() {
        val classic = ModelCache.builtinData(ArmModel.Classic)
        val again = ModelCache.builtinData(ArmModel.Classic)
        assertTrue("cache should return the same instance", classic === again)
        val slim = ModelCache.builtinData(ArmModel.Slim)
        assertTrue("two arm models should cache separately", classic !== slim)

        // 内置模型契约：具名关节齐全
        for (name in arrayOf("Body", "Head", "Left_Arm", "Right_Arm", "Left_Leg", "Right_Leg", "Cape")) {
            assertNotNull("missing joint $name", classic.joint(name))
        }
        // 具名剪辑齐全
        assertNotNull(classic.clip("idle"))
        assertNotNull(classic.clip("interact"))
        val subs = classic.clipsWithPrefix("idle_sub_")
        assertEquals(3, subs.size)
        // 子动画顺序按文档序确定（调度器的种子回放依赖此顺序）
        val names = subs.map { classic.clips[it].name }
        assertEquals(listOf("idle_sub_1", "idle_sub_2", "idle_sub_3"), names)
    }

    @Test
    fun builtinModelsKeepLegacyClipsAndAddWardrobeIdle() {
        for (arm in listOf(ArmModel.Classic, ArmModel.Slim)) {
            val data = ModelCache.builtinData(arm)
            val names = data.clips.map { it.name }
            assertEquals(
                listOf(
                    "CINEMA_4D_Main", "idle", "idle_sub_1", "idle_sub_2",
                    "idle_sub_3", "interact", "wardrobe_idle", "wardrobe_cape",
                ),
                names,
            )
            val wardrobe = data.clip("wardrobe_idle")!!
            assertTrue(wardrobe.duration > 0.9f)
            assertEquals(8, wardrobe.channels.size)
        }
    }

    @Test
    fun builtinModelsCarryWardrobeCapePose() {
        for (arm in listOf(ArmModel.Classic, ArmModel.Slim)) {
            val data = ModelCache.builtinData(arm)
            val clip = data.clip("wardrobe_cape")!!
            assertEquals(8, clip.channels.size)
            assertTrue(Math.abs(clip.duration - 59f / 60f) < 1e-3f)
            // 单帧姿势铺满整段：各通道首末键一致
            for ((node, channel) in clip.channels) {
                val name = data.nodes[node].name ?: ""
                val first = channel.rotation.first()
                val last = channel.rotation.last()
                assertTrue("$name rotation drifts", first.absDiffEq(last, 1e-6f))
                assertTrue(
                    "$name translation drift",
                    channel.translation[0] == channel.translation[channel.translation.size - 3] &&
                        channel.translation[1] == channel.translation[channel.translation.size - 2] &&
                        channel.translation[2] == channel.translation[channel.translation.size - 1],
                )
            }
            fun rotationOf(node: Int): Quat =
                clip.channels.first { it.first == node }.second.rotation[0]
            // 背身：Orbit 绕竖轴转过大半圈
            val orbit = rotationOf(data.joint("Orbit")!!)
            val yaw = eulerYXZYaw(orbit).toDegreesF()
            assertTrue("orbit yaw = $yaw", Math.abs(yaw) in 150f..180f)
            // 披风剪辑值落在内置模型的 Cape 关节帧上，与静止旋转仅差摆姿角度
            val cape = data.joint("Cape")!!
            val offset = rotationOf(cape).angleBetween(data.nodes[cape].restRotation)
            assertTrue("cape off its rest frame", offset.toDegreesF() < 10f)
        }
    }

    /** glam EulerRot::YXZ 的 yaw 抽取（旋转 = Ry·Rx·Rz）。 */
    private fun eulerYXZYaw(q: Quat): Float {
        val m = Mat4.fromQuat(q)
        // R = Ry·Rx·Rz：R02 = sy·cx，R22 = cy·cx
        return atan2f(m.zAxis.x, m.zAxis.z)
    }

    @Test
    fun drawListWalksTreeWithMaterialMapping() {
        val data = ModelCache.builtinData(ArmModel.Classic)
        // 13 个 primitive（12 皮肤 + 1 披风）
        assertEquals(13, data.drawList.size)
        val capes = data.drawList.count { materialIsCape(data.materials[it.material].name) }
        assertEquals(1, capes)
        // 外层组：6 个 Layer 网格（帽/身/双臂/双腿外层）
        val layers = data.drawList.count { it.kind == ItemKind.LAYER }
        assertEquals(6, layers)
        // 先序：首项是头部基础网格（树中第一个带网格节点为 Head_2）
        assertEquals(ItemKind.BASE, data.drawList[0].kind)
        assertEquals("Head_2", data.nodes[data.drawList[0].node].name)
    }

    /** 解析期 ItemKind 判定：披风材质网格为 CAPE，"_Layer" 节点为 LAYER，其余为 BASE。 */
    @Test
    fun itemKindsAreResolvedAtParseTime() {
        val data = ModelCache.builtinData(ArmModel.Classic)
        val kinds = data.drawList.groupingBy { it.kind }.eachCount()
        assertEquals(1, kinds.getValue(ItemKind.CAPE))
        assertEquals(6, kinds.getValue(ItemKind.LAYER))
        assertEquals(data.drawList.size - 7, kinds.getValue(ItemKind.BASE))
    }

    @Test
    fun propModelLoadsEmbeddedTextures() {
        val data = ModelCache.cached(propGlb())
        assertEquals(1, data.materials.size)
        val embedded = data.materials[0].embedded
        assertNotNull("prop material should have an embedded texture", embedded)
        assertEquals(2, embedded!!.width)
        assertEquals(2, embedded.height)
    }

    @Test
    fun identicalContentSharesCachedParse() {
        val bytes = propGlb()
        val a = ModelCache.cached(bytes)
        val b = ModelCache.cached(bytes)
        assertTrue("same content should hit the same cached instance", a === b)
    }

    @Test
    fun nodeTreeParentsResolved() {
        val data = ModelCache.builtinData(ArmModel.Classic)
        val arm = data.joint("Right_Arm")!!
        val body = data.joint("Body")!!
        assertEquals(body, data.nodes[arm].parent)
        // 静止平移按 1 单位 = 16 像素换算：肩点 (−5, 10, 0) 像素
        val left = data.joint("Left_Arm")!!
        assertVec3Near(Vec3(-5f, 10f, 0f), data.nodes[left].restTranslation, 1e-4f)
    }

    @Test
    fun classicAndSlimShareNodeStructure() {
        // 骨架绑定一份模型数据；臂型切换仅替换几何侧。
        val classic = ModelCache.builtinData(ArmModel.Classic)
        val slim = ModelCache.builtinData(ArmModel.Slim)
        assertEquals(classic.nodes.size, slim.nodes.size)
        // 只比较驱动节点与网格节点：编辑器辅助节点（无网格、不驱动）
        // 在两份文件间本就不同，且与渲染无关。
        for ((index, pair) in classic.nodes.zip(slim.nodes).withIndex()) {
            val (a, b) = pair
            assertEquals(a.name, b.name)
            assertEquals(a.parent, b.parent)
            val isMeshNode = classic.drawList.any { it.node == index }
            if (classic.driven[index] || isMeshNode) {
                assertVec3Near(b.restTranslation, a.restTranslation, 1e-3f)
            }
        }
        assertEquals(classic.drawList.size, slim.drawList.size)
    }
}

/** glam Quat::angle_between 的容差安全移植。 */
private fun Quat.angleBetween(other: Quat): Float {
    val dot = normalize().dot(other.normalize())
    val clamped = dot.coerceIn(-1f, 1f)
    return 2f * kotlin.math.acos(clamped)
}

private fun atan2f(y: Float, x: Float): Float = kotlin.math.atan2(y, x)
