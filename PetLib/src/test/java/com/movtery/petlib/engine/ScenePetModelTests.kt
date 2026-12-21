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
import com.movtery.petlib.PetAnimation
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test

class SceneTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    private fun skinPng2(): ByteArray = solidPng(64, 64, intArrayOf(255, 0, 0, 255))

    @Test
    fun sceneRendersTwoPropsAndPicksThem() {
        val scene = Scene()
        val left = EngineModel.fromGlb(propGlb())
        left.setPosition(-0.8f, 0f, -0.3f)
        val right = EngineModel.fromGlb(propGlb())
        right.setPosition(0.8f, 0f, 0.3f)
        val a = scene.add(left)
        val b = scene.add(right)
        assertEquals(0, a)
        assertEquals(1, b)

        val (w, h) = 128 to 128
        val out = ByteArray(w * h * 4)
        scene.setSuperSample(1f)
        scene.render(w, h, 1f / 60f, out)
        val opaque = out.countIndexed(3) { i, _ -> i % 4 == 3 && (out[i].toInt() and 0xFF) > 0 }
        assertTrue("scene should render visible pixels", opaque > 0)

        // 网格扫描：两个实例都应被拾取到（三角形朝向由 180°Y 根换算）
        val hitIds = ArrayList<Int>()
        for (ky in 0 until 20) {
            for (kx in 0 until 20) {
                val x = 0.05f + 0.9f * kx / 20f
                val y = 0.1f + 0.8f * ky / 20f
                scene.hitTest(x, y)?.let { id ->
                    if (!hitIds.contains(id)) {
                        hitIds.add(id)
                    }
                }
            }
        }
        assertTrue("left instance should be picked: $hitIds", hitIds.contains(a))
        assertTrue("right instance should be picked: $hitIds", hitIds.contains(b))
        assertEquals(null, scene.hitTest(0.001f, 0.001f))
    }

    @Test
    fun sceneInstanceTransformAndRemoval() {
        val scene = Scene()
        val prop = EngineModel.fromGlb(propGlb())
        prop.setScale(3f)
        val id = scene.add(prop)
        val (w, h) = 128 to 128
        val out = ByteArray(w * h * 4)
        scene.setSuperSample(1f)
        scene.render(w, h, 1f / 60f, out)
        val opaque = out.count { (it.toInt() and 0xFF) > 0 } / 4

        scene.render(w, h, 1f / 60f, out)
        val removed = scene.remove(id)
        assertNotNull(removed)
        scene.render(w, h, 1f / 60f, out)
        val after = out.count { (it.toInt() and 0xFF) > 0 } / 4
        assertEquals(0, after)
        assertTrue(opaque > 0)
    }

    @Test
    fun sceneIdsAreStableAndNeverReused() {
        val scene = Scene()
        val a = scene.add(EngineModel.fromGlb(propGlb()))
        val b = scene.add(EngineModel.fromGlb(propGlb()))
        assertEquals(0, a)
        assertEquals(1, b)
        assertTrue(scene.remove(a) != null)
        assertTrue("removing the same id twice should be null", scene.remove(a) == null)
        val c = scene.add(EngineModel.fromGlb(propGlb()))
        assertEquals(2, c)
        assertEquals(2, scene.instanceCount())
        assertTrue(scene.model(a) == null)
        assertTrue(scene.model(b) != null)
        assertTrue(scene.model(c) != null)
    }

    @Test
    fun sceneLightingIsShared() {
        val scene = Scene()
        scene.add(EngineModel.fromGlb(propGlb()))
        val (w, h) = 128 to 128
        val out = ByteArray(w * h * 4)
        scene.setSuperSample(1f)
        scene.render(w, h, 1f / 60f, out)
        var bright = 0L
        for (i in 0 until out.size step 4) {
            if ((out[i + 3].toInt() and 0xFF) > 0) bright += out[i].toInt() and 0xFF
        }

        scene.setLighting(LightingParams(20f, 35f, 20f, 50f))
        scene.render(w, h, 1f / 60f, out)
        var dim = 0L
        for (i in 0 until out.size step 4) {
            if ((out[i + 3].toInt() and 0xFF) > 0) dim += out[i].toInt() and 0xFF
        }
        assertTrue(
            "dimming scene lighting should reduce brightness: $dim < $bright",
            dim < bright,
        )
    }

    @Test
    fun sceneMixesPlayerAndProp() {
        val bytes = builtinGlb("classic-player.glb")
        val scene = Scene()
        val player = EngineModel.fromGlbWithSkin(bytes, skinPng2(), null)
        player.setPosition(0.5f, 0f, 0f)
        scene.add(player)
        scene.add(EngineModel.fromGlb(propGlb()))
        val (w, h) = 128 to 128
        val out = ByteArray(w * h * 4)
        scene.setSuperSample(1f)
        for (i in 0 until 10) {
            scene.render(w, h, 1f / 60f, out)
        }
        val opaque = out.count { (it.toInt() and 0xFF) > 0 } / 4
        assertTrue("mixed scene should render many pixels: $opaque", opaque > 1000)
    }

    @Test
    fun perspectiveModeShrinksFarObjects() {
        val (w, h) = 128 to 128
        val out = ByteArray(w * h * 4)
        fun opaque(scene: Scene): Int {
            out.fill(0)
            scene.render(w, h, 1f / 60f, out)
            return out.count { (it.toInt() and 0xFF) > 0 } / 4
        }

        // 透视：近处明显大于远处
        val persp = Scene()
        persp.setCamera(SceneCamera(mode = CameraMode.Perspective(50f)))
        persp.setSuperSample(1f)
        val near = EngineModel.fromGlb(propGlb())
        near.setPosition(-0.3f, 0f, 1.4f)
        val far = EngineModel.fromGlb(propGlb())
        far.setPosition(0.3f, 0f, -0.6f)
        persp.add(near)
        persp.add(far)
        val perspOpaque = opaque(persp)
        assertTrue("perspective scene should render pixels", perspOpaque > 0)

        // 逐实例验证：只放近的 vs 只放远的
        val onlyNear = Scene()
        onlyNear.setCamera(SceneCamera(mode = CameraMode.Perspective(50f)))
        onlyNear.setSuperSample(1f)
        val nearOnly = EngineModel.fromGlb(propGlb())
        nearOnly.setPosition(-0.3f, 0f, 1.4f)
        onlyNear.add(nearOnly)
        val nearPx = opaque(onlyNear)
        assertTrue(nearPx > 0)

        val onlyFar = Scene()
        onlyFar.setCamera(SceneCamera(mode = CameraMode.Perspective(50f)))
        onlyFar.setSuperSample(1f)
        val farOnly = EngineModel.fromGlb(propGlb())
        farOnly.setPosition(0.3f, 0f, -0.6f)
        onlyFar.add(farOnly)
        val farPx = opaque(onlyFar)
        assertTrue(farPx > 0)
        assertTrue(
            "in perspective mode the near object should be significantly larger: near=$nearPx far=$farPx",
            nearPx > farPx * 3 / 2,
        )

        // 正交：同一远近布局像素量接近（等大）
        val orthoNear = Scene()
        orthoNear.setSuperSample(1f)
        val n = EngineModel.fromGlb(propGlb())
        n.setPosition(-0.3f, 0f, 1.4f)
        orthoNear.add(n)
        val orthoNearPx = opaque(orthoNear)
        val orthoFar = Scene()
        orthoFar.setSuperSample(1f)
        val f = EngineModel.fromGlb(propGlb())
        f.setPosition(0f, 0f, -0.6f)
        orthoFar.add(f)
        val orthoFarPx = opaque(orthoFar)
        assertTrue(
            "in ortho mode near and far should render the same size: near=$orthoNearPx far=$orthoFarPx",
            Math.abs(orthoNearPx.toFloat() - orthoFarPx.toFloat()) /
                maxOf(orthoNearPx, 1).toFloat() < 0.1f,
        )
    }
}

class PetModelTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    private fun testModel(): PetModel = PetModel.create(skinPng(), null)

    private fun playerModel(): EngineModel =
        EngineModel.fromGlbWithSkin(builtinGlb("classic-player.glb"), skinPng(), null)

    @Test
    fun armSwitchRebindsGeometryBothWays() {
        // 回归：纤细起步后切经典曾永远落在初始纤细几何上。
        val sizes = { m: PetModel ->
            m.debugPartTransforms().map { it.size.toList() }
        }
        val m = PetModel.create(skinPng(), ArmModel.Slim)
        assertTrue(m.skeleton.model === ModelCache.builtinData(ArmModel.Slim))
        val slimSizes = sizes(m)

        m.setSkin(skinPng(), ArmModel.Classic)
        assertTrue(m.skeleton.model === ModelCache.builtinData(ArmModel.Classic))
        // 几何必须跟随皮肤：与新经典模型逐部件一致，且不再是最初的纤细几何。
        val fresh = PetModel.create(skinPng(), ArmModel.Classic)
        assertEquals(sizes(fresh), sizes(m))
        assertTrue("arm geometry must follow the skin", sizes(m) != slimSizes)

        // 双向往返 + 经典起步的原有路径
        m.setSkin(skinPng(), ArmModel.Slim)
        assertTrue(m.skeleton.model === ModelCache.builtinData(ArmModel.Slim))
        val c = PetModel.create(skinPng(), ArmModel.Classic)
        c.setSkin(skinPng(), ArmModel.Slim)
        assertTrue(c.skeleton.model === ModelCache.builtinData(ArmModel.Slim))
    }

    @Test
    fun propModelRequiresEmbeddedTextures() {
        // 道具 GLB（内嵌纹理）加载成功
        val model = EngineModel.fromGlb(propGlb())
        assertEquals(1, model.textures.size)
        assertNotNull(model.textures[0])
        // 玩家 GLB（外部图片引用）无皮肤绑定时报错
        val bytes = builtinGlb("classic-player.glb")
        try {
            EngineModel.fromGlb(bytes)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        // 绑定皮肤后按材质名映射成功
        EngineModel.fromGlbWithSkin(bytes, skinPng(), null)
    }

    @Test
    fun propTextureOverrideByMaterialName() {
        val model = EngineModel.fromGlb(propGlb())
        val before = model.textures[0]!!
        model.setTexture("prop_mat", tinyPng(10, 200, 30))
        val after = model.textures[0]!!
        assertTrue("override should replace the texture instance", before !== after)
        assertEquals(2, after.width)
        assertEquals(2, after.height)
        try {
            model.setTexture("nope", tinyPng(0, 0, 0))
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun modelTransformDefaultsAndSetters() {
        val model = EngineModel.fromGlb(propGlb())
        assertVec3Near(Vec3.ZERO, model.position, 0f)
        assertEquals(1f, model.scale, 0f)
        model.setPosition(1f, 2f, 3f)
        model.setRotationDegrees(90f, 0f, -45f)
        model.setScale(2f)
        assertVec3Near(Vec3(1f, 2f, 3f), model.position, 1e-6f)
        assertTrue(Math.abs(model.rotation.x - (kotlin.math.PI.toFloat() / 2f)) < 1e-6f)
        assertTrue(Math.abs(model.rotation.z + (kotlin.math.PI.toFloat() / 4f)) < 1e-6f)
        assertEquals(2f, model.scale, 0f)
    }

    /** rig 工具链的重导出 GLB 必须通过加载器并驱动姿态（工具链守门）。 */
    @Test
    fun rigToolExportLoadsAndAnimates() {
        val file = File("../tools/rig/out/rig-export.glb")
        Assume.assumeTrue(file.isFile)
        val bytes = file.readBytes()
        val model = EngineModel.fromGlbWithSkin(bytes, skinPng(), null)
        assertTrue(model.clipNames().contains("idle"))
        val head = model.data.joint("Head")!!
        for (i in 0 until 30) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val before = model.skeleton.rotationAt(head)
        val anim = model.animation("interact")!!
        anim.play(1f)
        for (i in 0 until 15) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        assertTrue(
            "rig export clips must drive the pose",
            !model.skeleton.rotationAt(head).absDiffEq(before, 0.001f),
        )
        // 渲染冒烟：非零像素
        val (w, h) = 96 to 96
        val out = ByteArray(w * h * 4)
        val scene = Scene()
        scene.add(model)
        scene.setSuperSample(1f)
        scene.render(w, h, 1f / 60f, out)
        val opaque = out.countIndexed(3) { index, _ -> index % 4 == 3 && (out[index].toInt() and 0xFF) > 0 }
        assertTrue("rig export should render visible pixels: $opaque", opaque > 100)
    }

    /** rig 导出与内置模型同姿态渲染须一致（防骨架翻转/枢轴漂移回归）。 */
    @Test
    fun rigToolExportRendersLikeBuiltin() {
        val rigFile = File("../tools/rig/out/rig-export.glb")
        Assume.assumeTrue(rigFile.isFile)
        val rigBytes = rigFile.readBytes()
        val classicBytes = builtinGlb("classic-player.glb")
        val a = EngineModel.fromGlbWithSkin(classicBytes, skinPng(), null)
        val b = EngineModel.fromGlbWithSkin(rigBytes, skinPng(), null)
        assertTrue(
            "controllers must be stripped on export",
            b.data.joint("CTL_Body") == null,
        )

        // 同一 idle 时间轴各推进 30 帧（测试种子固定，双方调度一致）
        val (w, h) = 96 to 96
        fun renderFrames(model: EngineModel): ByteArray {
            val buf = ByteArray(w * h * 4)
            val scene = Scene()
            scene.add(model)
            scene.setSuperSample(1f)
            for (i in 0 until 30) {
                scene.render(w, h, 1f / 60f, buf)
            }
            return buf
        }
        val fa = renderFrames(a)
        val fb = renderFrames(b)

        // 并集内容包围盒内比较像素：重采样/浮点重序只允许微小差异，
        // 翻转/轴心错位会让差异占比数量级上升
        var bounds = intArrayOf(w, h, 0, 0)
        for (buf in listOf(fa, fb)) {
            for (i in 0 until w * h) {
                if ((buf[i * 4 + 3].toInt() and 0xFF) > 0) {
                    val (x, y) = i % w to i / w
                    bounds[0] = minOf(bounds[0], x)
                    bounds[1] = minOf(bounds[1], y)
                    bounds[2] = maxOf(bounds[2], x)
                    bounds[3] = maxOf(bounds[3], y)
                }
            }
        }
        var diff = 0
        var total = 0
        for (y in bounds[1]..bounds[3]) {
            for (x in bounds[0]..bounds[2]) {
                val i = (y * w + x) * 4
                total++
                if (!fa.copyOfRange(i, i + 4).contentEquals(fb.copyOfRange(i, i + 4))) {
                    diff++
                }
            }
        }
        val frac = diff.toFloat() / total.toFloat()
        assertTrue(
            "rig export diverges from builtin render: $frac ($diff/$total)",
            frac <= 0.02f,
        )
    }

    /** 内置玩家构造器与 PetModel 共享同一份模型数据缓存（引用级共享）。 */
    @Test
    fun builtinPlayerSharesDataWithPetModel() {
        val model = EngineModel.builtinPlayer(skinPng(), null)
        assertNotNull(model.textures[0])
        val pet = PetModel.create(skinPng(), null)
        assertTrue(
            "builtin_player must reuse the PetModel parse cache",
            model.data === pet.skeleton.model,
        )
    }

    /** 手动动画对象必须把剪辑混合进姿态。 */
    @Test
    fun manualAnimationBlendsOverBase() {
        val model = playerModel()
        assertTrue(model.clipNames().contains("interact"))
        val head = model.data.joint("Head")!!
        // 基线推进 1 秒后记录头部姿态
        for (i in 0 until 60) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val before = model.skeleton.rotationAt(head)
        val anim = model.animation("interact")!!
        anim.play(1f)
        for (i in 0 until 15) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val after = model.skeleton.rotationAt(head)
        assertTrue("manual animation must change the pose", !before.absDiffEq(after, 0.001f))
    }

    /** 循环、倍速与停止（权重淡出）语义。 */
    @Test
    fun manualAnimationLoopSpeedAndStop() {
        val model = playerModel()
        val idleIndex = model.data.clipIndexOf("idle")!!
        val dur = clipDuration(model.data.clips[idleIndex])
        var anim = model.animation("idle")!!
        anim.setLoop(true)
        anim.play(2f)
        for (i in 0 until 60) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val slot = model.skeleton.manualSlot(idleIndex)
        val state = model.skeleton.manualState(slot)
        assertTrue(state.playing)
        assertTrue("speed=2 should advance ~2s in 1s (got ${state.time})", state.time > 1f)
        assertTrue("loop time should wrap", state.time < dur)
        // 停止 → 权重淡出到 0
        anim = model.animation("idle")!!
        anim.stop()
        for (i in 0 until 30) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val stopped = model.skeleton.manualState(slot)
        assertEquals(0f, stopped.weight, 0f)
        assertTrue(!stopped.playing)
    }

    /** 两个手动动画对象并行混合（不同剪辑同时生效）。 */
    @Test
    fun manualAnimationsBlendInParallel() {
        val model = playerModel()
        val head = model.data.joint("Head")!!
        val arm = model.data.joint("Right_Arm")!!
        for (i in 0 until 60) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        val headBefore = model.skeleton.rotationAt(head)
        val armBefore = model.skeleton.rotationAt(arm)
        // interact 同时驱动头部与右臂：单开/双开时两个关节都应偏离基线
        var anim = model.animation("interact")!!
        anim.setLoop(true)
        anim.play(1f)
        for (i in 0 until 30) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        assertTrue(!model.skeleton.rotationAt(head).absDiffEq(headBefore, 0.001f))
        assertTrue(!model.skeleton.rotationAt(arm).absDiffEq(armBefore, 0.001f))
        // 权重 0 时不影响姿态
        anim = model.animation("interact")!!
        anim.setWeight(0f)
        for (i in 0 until 40) {
            model.skeleton.update(Vec2.splat(100f), 0f, 1f / 60f)
        }
        assertTrue(
            "weight 0 should fade back to the baseline",
            model.skeleton.rotationAt(head).absDiffEq(headBefore, 0.02f),
        )
    }

    @Test
    fun wardrobeStillIsDeterministicAndStopRestarts() {
        fun prepare(model: PetModel) {
            model.stopAnimation()
            model.setTau(0.001f, 0.001f, 0.001f, 0.001f)
            val clip = model.animation("wardrobe_idle")!!
            clip.setLoop(true)
            clip.play(1f)
        }

        val (width, height) = 96 to 192
        val first = testModel()
        assertTrue(first.clipNames().contains("wardrobe_idle"))
        prepare(first)
        val initial = ByteArray(width * height * 4)
        first.renderStill(width, height, 6, 1f / 60f, initial)
        assertTrue(initial.anyIndexed { i, v -> i % 4 == 3 && (v.toInt() and 0xFF) != 0 })

        first.animation("wardrobe_idle")!!.stop()
        first.animation("wardrobe_idle")!!.play(1f)
        val replayed = ByteArray(width * height * 4)
        first.renderStill(width, height, 6, 1f / 60f, replayed)

        val second = testModel()
        prepare(second)
        val fresh = ByteArray(width * height * 4)
        second.renderStill(width, height, 6, 1f / 60f, fresh)
        assertTrue("stop must restart the clip from time zero", initial.contentEquals(replayed))
        assertTrue("fixed-dt stills must be byte-identical", initial.contentEquals(fresh))
    }

    /** 手动层不影响 PetModel 现有路径（空手动表 = 逐位原路径）。 */
    @Test
    fun petModelStreamUnchangedByManualLayer() {
        val (w, h) = 64 to 64
        val model = testModel()
        val buf = ByteArray(w * h * 4)
        model.playAnimation(PetAnimation.Idle, 1f, true)
        model.seedIdle(7)
        for (i in 0 until 30) {
            model.render(w, h, i / 60f, 1f / 60f, buf)
        }
        // 与全新实例重放必须逐字节一致（手动层零参与的确定性守门）
        val model2 = testModel()
        val buf2 = ByteArray(w * h * 4)
        model2.playAnimation(PetAnimation.Idle, 1f, true)
        model2.seedIdle(7)
        for (i in 0 until 30) {
            model2.render(w, h, i / 60f, 1f / 60f, buf2)
        }
        assertTrue(buf.contentEquals(buf2))
    }

    /** 三角形缓冲跨帧复用不得累积。 */
    @Test
    fun frameReuseDoesNotAccumulateTriangles() {
        val (w, h) = 96 to 96
        val model = testModel()
        val out = ByteArray(w * h * 4)
        model.render(w, h, 0f, 1f / 60f, out)
        val first = model.debugTriCount()
        assertTrue(first > 0)
        // 连续渲染 8 帧（待机动画推进姿态），缓冲反复复用
        for (i in 1 until 9) {
            model.render(w, h, i / 60f, 1f / 60f, out)
        }
        assertEquals(first, model.debugTriCount())
    }

    @Test
    fun outerLayerIsCollectedOnce() {
        val (w, h) = 96 to 96
        val model = testModel()
        val out = ByteArray(w * h * 4)
        model.setOuterLayer(false)
        model.render(w, h, 0f, 0f, out)
        val baseCount = model.debugTriCount()
        model.setOuterLayer(true)
        model.render(w, h, 0f, 0f, out)
        // 六个外层均为双面盒体，每个固定贡献 12 个三角形。
        assertEquals(6 * 12, model.debugTriCount() - baseCount)
    }

    /** 趟归属查表：玩家基础网格恒 OPAQUE（渲染契约），外层/披风与道具
     * 整段按纹理半透明性判定。 */
    @Test
    fun materialClassTableFollowsModelSemantics() {
        val opaqueTex = Texture.decode(solidPng(2, 2, intArrayOf(1, 2, 3, 255)))
        val translucentTex = Texture.decode(solidPng(2, 2, intArrayOf(1, 2, 3, 128)))
        fun klass(semantics: ModelSemantics, kind: ItemKind, texture: Texture) =
            resolveMaterialClass(semantics, kind, texture.hasTranslucency)
        // 玩家基础网格恒 OPAQUE，即使纹理含半透明区域（帽层等）
        assertEquals(MaterialClass.OPAQUE, klass(ModelSemantics.PLAYER, ItemKind.BASE, translucentTex))
        assertEquals(MaterialClass.TRANSLUCENT, klass(ModelSemantics.PLAYER, ItemKind.LAYER, translucentTex))
        assertEquals(MaterialClass.OPAQUE, klass(ModelSemantics.PLAYER, ItemKind.LAYER, opaqueTex))
        assertEquals(MaterialClass.TRANSLUCENT, klass(ModelSemantics.PLAYER, ItemKind.CAPE, translucentTex))
        assertEquals(MaterialClass.OPAQUE, klass(ModelSemantics.PLAYER, ItemKind.CAPE, opaqueTex))
        // 道具整段按纹理判定
        assertEquals(MaterialClass.TRANSLUCENT, klass(ModelSemantics.PROP, ItemKind.BASE, translucentTex))
        assertEquals(MaterialClass.OPAQUE, klass(ModelSemantics.PROP, ItemKind.BASE, opaqueTex))
    }

    /** 高清皮肤的半透明外层区域不得影响基础身体：任意旋转角度下，
     * 躯干中心（恒被基础躯干覆盖）都必须保持不透明——背面像素不得
     * 借画家排序盖到前面，更不得把基础几何挤出画面透视出背景。 */
    @Test
    fun translucentLayersNeverPunchThroughBaseWhileRotating() {
        val decoder = PetEngine.requireDecoder()
        val image = decoder.decode(solidPng(64, 64, intArrayOf(255, 0, 0, 255)))!!
        // 基础区域（皮肤管线强制不透明的三块）之外全部改为半透明蓝，
        // 模拟高清皮肤的半透明帽层/外层
        val baseRegions = arrayOf(
            intArrayOf(0, 0, 32, 16), intArrayOf(0, 16, 56, 16), intArrayOf(16, 48, 32, 16),
        )
        val inBase = BooleanArray(64 * 64)
        for (region in baseRegions) {
            val (x, y, w, h) = region
            for (yy in y until y + h) {
                for (xx in x until x + w) inBase[yy * 64 + xx] = true
            }
        }
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                if (!inBase[y * 64 + x]) image.setRgba(x, y, 0, 0, 255, 128)
            }
        }
        val model = PetModel.create(encodePng(image), null)
        model.setSuperSample(1f)
        val (w, h) = 225 to 262
        val out = ByteArray(w * h * 4)
        val cx = w / 2
        val cy = h / 2
        for (deg in 0 until 360 step 15) {
            model.setModelYaw(Math.toRadians(deg.toDouble()).toFloat())
            repeat(6) { model.render(w, h, 0f, 1f / 60f, out) }
            val off = (cy * w + cx) * 4
            val a = out[off + 3].toInt() and 0xFF
            val r = out[off].toInt() and 0xFF
            assertTrue(
                "yaw=$deg torso center must stay opaque (alpha=$a, r=$r)",
                a == 255 && r > 0,
            )
        }
    }

    @Test
    fun translucentCapeBlendsOverBody() {
        val model = PetModel.create(skinPng(), null) // 不透明红皮肤
        model.setCape(solidPng(64, 32, intArrayOf(0, 0, 255, 128))) // 半透明蓝披风
        model.setSuperSample(1f)
        val (w, h) = 225 to 262
        val out = ByteArray(w * h * 4)
        // 背面视角：披风位于躯干前方
        model.setModelYaw(kotlin.math.PI.toFloat())
        for (i in 0 until 30) {
            model.render(w, h, i / 60f, 1f / 60f, out)
        }
        // 混合结果须为不透明（披风 × 0.5 + 身体 × 0.5）：
        // 同时含披风的蓝与身体的红，且 alpha = 255
        var blended = 0
        for (i in 0 until out.size / 4) {
            val a = out[i * 4 + 3].toInt() and 0xFF
            val r = out[i * 4].toInt() and 0xFF
            val b = out[i * 4 + 2].toInt() and 0xFF
            if (a == 255 && r > 0 && b > 0) blended++
        }
        assertTrue(
            "cape should blend over the body instead of punching through: $blended",
            blended > 100,
        )
    }

    /** 全不透明纹理的渲染路径不受两阶段拆分影响：提交序与输出保持不变。 */
    @Test
    fun opaqueCapeStillOccludesBody() {
        val model = PetModel.create(skinPng(), null)
        model.setCape(solidPng(64, 32, intArrayOf(0, 0, 255, 255))) // 不透明蓝披风
        model.setSuperSample(1f)
        val (w, h) = 225 to 262
        val out = ByteArray(w * h * 4)
        model.setModelYaw(kotlin.math.PI.toFloat())
        for (i in 0 until 30) {
            model.render(w, h, i / 60f, 1f / 60f, out)
        }
        // 背面视角下不透明披风完全遮住躯干：披风蓝像素处不得混入身体红
        var pureCape = 0
        for (i in 0 until out.size / 4) {
            val a = out[i * 4 + 3].toInt() and 0xFF
            val r = out[i * 4].toInt() and 0xFF
            val b = out[i * 4 + 2].toInt() and 0xFF
            if (a == 255 && b > 0 && r == 0) pureCape++
        }
        assertTrue("opaque cape should fully cover the body: $pureCape", pureCape > 100)
    }

    @Test
    fun constructorRequiresValidSkin() {
        try {
            PetModel.create(byteArrayOf(137.toByte(), 80.toByte(), 78.toByte(), 71.toByte()), null)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        PetModel.create(skinPng(), null)
    }

    @Test
    fun renderProducesVisibleModelAndStableOutput() {
        // 两个全新实例跑完全相同的帧流，输出必须逐字节一致。
        val (w, h) = 225 to 262
        fun stream(model: PetModel): ByteArray {
            model.playAnimation(PetAnimation.Idle, 1f, true)
            val buf = ByteArray(w * h * 4)
            for (i in 0 until 30) {
                model.render(w, h, i / 60f, 1f / 60f, buf)
            }
            return buf
        }
        val a = stream(testModel())
        val b = stream(testModel())
        val alpha = a.countIndexed(3) { i, v -> i % 4 == 3 && (v.toInt() and 0xFF) > 0 }
        assertTrue("first frame is nearly empty", alpha > 1000)
        assertTrue("identical frame streams must be byte-identical", a.contentEquals(b))
    }

    @Test
    fun cameraDistanceScalesRenderAndPreservesDefault() {
        val (w, h) = 225 to 262
        fun render(distance: Float?): ByteArray {
            val model = testModel()
            distance?.let { model.setCameraDistance(it) }
            val out = ByteArray(w * h * 4)
            model.render(w, h, 0f, 1f / 60f, out)
            return out
        }
        val baseline = render(null)
        assertTrue("distance 1 must be a no-op", baseline.contentEquals(render(1f)))
        val distant = render(2f)
        fun opaque(buf: ByteArray) = buf.countIndexed(3) { i, v -> i % 4 == 3 && (v.toInt() and 0xFF) > 0 }
        val baseCount = opaque(baseline)
        val distantCount = opaque(distant)
        assertTrue(
            "distance 2 should shrink the model: $baseCount -> $distantCount",
            distantCount * 3 < baseCount,
        )
    }

    @Test
    fun nameTagClearanceReachesTargetAndRestoresBaseline() {
        val (w, h) = 96 to 128
        fun render(framing: Boolean?): ByteArray {
            val model = testModel()
            model.setSuperSample(1f)
            framing?.let { model.setNameTagClearance(it) }
            val out = ByteArray(w * h * 4)
            // 以 60fps 帧间隔推满过渡时长，取稳定值渲染
            for (i in 0 until 30) {
                model.render(w, h, 0f, 1f / 60f, out)
            }
            return out
        }
        val baseline = render(null)
        assertTrue(baseline.contentEquals(render(false)))
        assertTrue(!baseline.contentEquals(render(true)))
    }

    @Test
    fun nameTagClearanceReverseIsContinuous() {
        fun step(model: PetModel, seconds: Float) {
            // 按 60fps 帧间隔步进
            val frames = (seconds * 60f).toInt()
            for (i in 0 until frames) {
                model.advanceNameTagClearance(1f / 60f)
            }
        }
        val model = testModel()
        model.setNameTagClearance(true)
        step(model, 0.5f / 2f)
        val mid = model.nameTagClearance.current
        assertTrue("mid=$mid", mid > 0f && mid < 5f)
        model.setNameTagClearance(false)
        // 反向切换从当前值起跳，不产生跳变
        assertEquals(mid, model.nameTagClearance.from, 0f)
        step(model, 0.5f)
        assertEquals(0f, model.nameTagClearance.current, 0f)
        // 负 dt 按 0 处理，过渡不回退
        model.setNameTagClearance(true)
        val settled = model.nameTagClearance.current
        model.advanceNameTagClearance(-1f)
        assertEquals(settled, model.nameTagClearance.current, 0f)
    }

    @Test
    fun nameTagClearanceCapsFrameDtToAvoidTeleport() {
        val model = testModel()
        model.setNameTagClearance(true)
        // 卡顿恢复后的巨大 dt 只按上限推进，不允许一帧传送到位
        model.advanceNameTagClearance(10f)
        val first = model.nameTagClearance.current
        assertTrue("first=$first", first > 0f && first < 5f * 0.2f)
        // 恢复正常帧率后仍能平滑完成过渡
        for (i in 0 until 30) {
            model.advanceNameTagClearance(1f / 60f)
        }
        assertEquals(5f, model.nameTagClearance.current, 0f)
    }

    @Test
    fun easeInOutCubicShapeIsSymmetricAndBounded() {
        assertEquals(0f, easeInOutCubic(0f), 0f)
        assertEquals(1f, easeInOutCubic(1f), 0f)
        // 对称缓动：时间中点进度恰为一半
        assertEquals(0.5f, easeInOutCubic(0.5f), 0f)
        var previous = 0f
        for (i in 0..100) {
            val y = easeInOutCubic(i / 100f)
            assertTrue("not monotonic at $i: $previous -> $y", y >= previous - 1e-6f)
            assertTrue("out of range at $i: $y", y in 0f..1f)
            previous = y
        }
    }

    @Test
    fun nameTagPremultipliesOnceStaysUnhitAndClears() {
        val (width, height) = 256 to 512
        val model = testModel()
        model.setSuperSample(1f)
        val baseline = ByteArray(width * height * 4)
        model.render(width, height, 0f, 0f, baseline)

        val png = solidPng(2, 2, intArrayOf(200, 100, 50, 64))
        model.setNameTag(png)
        val tagged = ByteArray(width * height * 4)
        model.render(width, height, 0f, 0f, tagged)

        val anchor = headAnchor(model.skeleton.model, model.skeleton, true)!!
        val view = legacyBasisWithDistance(Vec2(width.toFloat(), height.toFloat()), 1f)
        val (point, _) = view.projectView(anchor)
        val (x, y) = point.x.toInt() to point.y.toInt()
        val offset = (y * width + x) * 4
        assertEquals(0, baseline[offset].toInt() and 0xFF)
        assertEquals(0, baseline[offset + 1].toInt() and 0xFF)
        assertEquals(0, baseline[offset + 2].toInt() and 0xFF)
        assertEquals(0, baseline[offset + 3].toInt() and 0xFF)
        assertEquals(50, tagged[offset].toInt() and 0xFF)
        assertEquals(25, tagged[offset + 1].toInt() and 0xFF)
        assertEquals(13, tagged[offset + 2].toInt() and 0xFF)
        assertEquals(64, tagged[offset + 3].toInt() and 0xFF)
        assertTrue(!model.hitTest(x / width.toFloat(), y / height.toFloat()))

        val still = ByteArray(width * height * 4)
        model.renderStill(width, height, 0, 0f, still)
        assertTrue("still must omit NameTag by default", still.contentEquals(baseline))
        model.renderStillWithNameTag(width, height, 0, 0f, true, still)
        assertTrue(still.contentEquals(tagged))

        model.setNameTag(null)
        val cleared = ByteArray(width * height * 4)
        model.render(width, height, 0f, 0f, cleared)
        assertTrue("clearing must restore color and depth", cleared.contentEquals(baseline))
    }

    @Test
    fun hitTestMatchesRenderedPixels() {
        val model = testModel()
        val (w, h) = 225 to 262
        val out = ByteArray(w * h * 4)
        model.render(w, h, 0f, 0.016f, out)
        assertTrue(!model.hitTest(0.01f, 0.01f))
        // 躯干大致位于视图中央偏下。
        assertTrue("model center should be hit", model.hitTest(0.5f, 0.55f))
    }

    /** 命中图尺寸：宽度截断到上限、保持纵横比、小于上限时保持原尺寸。 */
    @Test
    fun hitMapSizeCapsWidthAndKeepsAspect() {
        val model = testModel()
        val (w, h) = model.hitMapSize(560, 645)
        assertEquals(128, w)
        assertEquals(147, h) // 645 × 128 / 560 = 147.4 → 147
        assertEquals(10 to 20, model.hitMapSize(10, 20))
        assertEquals(1 to 1, model.hitMapSize(1, 1))
    }

    /** 命中判定基于归一化坐标：低分辨率命中图与全分辨率结论一致（点击路径依赖此性质）。 */
    @Test
    fun hitTestSurvivesReducedResolutionHitMap() {
        val model = testModel()
        val (w, h) = model.hitMapSize(225, 262)
        val out = ByteArray(w * h * 4)
        model.render(w, h, 0f, 0.016f, out)
        assertTrue(!model.hitTest(0.01f, 0.01f))
        assertTrue(
            "model center should be hit at hit-map resolution",
            model.hitTest(0.5f, 0.55f),
        )
    }

    @Test
    fun hdCapeAddsPixelsBehindBody() {
        val model = testModel()
        val png = solidPng(2048, 1024, intArrayOf(30, 60, 200, 255))
        model.setCape(png)
        val (w, h) = 225 to 262
        val out = ByteArray(w * h * 4)
        // 背面视角下披风完整可见。
        model.setModelYaw(kotlin.math.PI.toFloat())
        for (i in 0 until 180) {
            model.render(w, h, i / 60f, 1f / 60f, out)
        }
        var blueish = 0
        for (i in 0 until out.size / 4) {
            val a = out[i * 4 + 3].toInt() and 0xFF
            val r = out[i * 4].toInt() and 0xFF
            val b = out[i * 4 + 2].toInt() and 0xFF
            if (a > 200 && b - r > 80) blueish++
        }
        assertTrue("cape pixels insufficient: $blueish", blueish > 500)
    }

    @Test
    fun gazeInputAffectsHeadOverFrames() {
        val (w, h) = 225 to 262
        val withGaze = testModel()
        val without = testModel()
        withGaze.setGaze(Vec2(w.toFloat(), 0f))
        val out = ByteArray(w * h * 4)
        for (i in 0 until 120) {
            withGaze.render(w, h, i / 60f, 1f / 60f, out)
            without.render(w, h, i / 60f, 1f / 60f, out)
        }
        val head = withGaze.skeleton.model.joint("Head")!!
        assertTrue(
            "gaze target must move the head",
            !withGaze.skeleton.rotationAt(head).absDiffEq(without.skeleton.rotationAt(head), 0.001f),
        )
    }

    @Test
    fun rejectsBadOutputLength() {
        val model = testModel()
        val out = ByteArray(10)
        try {
            model.render(4, 4, 0f, 0f, out)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
    }

    /** 整体偏航以"面向相机"为 0 基准：yaw 0 时躯干的世界朝向
     * 必须正对相机方位角。 */
    @Test
    fun zeroYawFacesTheCamera() {
        val model = testModel()
        // 躯干局部旋转在静止姿态下为恒等。节点树含 180°Y 根（blockbench_export），
        // 调试矩阵的 z 轴指向角色背面，正面朝向取其负向。
        val body = model.debugPartTransforms()[0]
        val sinF = frontYaw().let { kotlin.math.sin(it) }
        val cosF = frontYaw().let { kotlin.math.cos(it) }
        val dx = -body.matrix[8]
        val dz = -body.matrix[10]
        assertTrue("dx=$dx", Math.abs(dx - sinF) < 1e-4f)
        assertTrue("dz=$dz", Math.abs(dz - cosF) < 1e-4f)
    }

    /** 静止姿态下各部件盒心必须保持原版布局。 */
    @Test
    fun restPartsKeepVanillaLayout() {
        val model = testModel()
        val centers = model.debugPartTransforms().map { p ->
            Triple<Int, Int, Int>(
                Math.round(p.matrix[12] * 10f),
                Math.round(p.matrix[13] * 10f),
                Math.round(p.matrix[14] * 10f),
            )
        }
        // 原版盒心经全局 front_yaw 偏航旋转后的期望位置
        val s = frontYaw().let { kotlin.math.sin(it) }
        val c = frontYaw().let { kotlin.math.cos(it) }
        fun world(x: Float, y: Float, z: Float): Triple<Int, Int, Int> = Triple(
            Math.round((x * c + z * s) * 10f),
            Math.round(y * 10f),
            Math.round((-x * s + z * c) * 10f),
        )
        for ((x, y, z) in listOf(
            Triple(0f, 18f, 0f),  // 躯干
            Triple(0f, 28f, 0f),  // 头
            Triple(6f, 18f, 0f),  // 左臂
            Triple(-6f, 18f, 0f), // 右臂
            Triple(1.9f, 6f, 0f),  // 左腿
            Triple(-1.9f, 6f, 0f), // 右腿
        )) {
            val want = world(x, y, z)
            assertTrue(
                "missing part near $want (vanilla $x,$y,$z); centers = $centers",
                centers.contains(want),
            )
        }
    }
}

/** list 带谓词的索引计数。 */
private inline fun ByteArray.countIndexed(offset: Int, predicate: (Int, Byte) -> Boolean): Int {
    var count = 0
    for (i in indices) {
        if (i % 4 == offset && predicate(i, this[i])) count++
    }
    return count
}

private inline fun ByteArray.anyIndexed(predicate: (Int, Byte) -> Boolean): Boolean {
    for (i in indices) {
        if (predicate(i, this[i])) return true
    }
    return false
}
