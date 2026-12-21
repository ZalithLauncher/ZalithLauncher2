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

package com.movtery.petlib

import android.opengl.GLES30
import com.movtery.petlib.engine.Billboard
import com.movtery.petlib.engine.GlRenderer
import com.movtery.petlib.engine.LIGHT_LEVELS
import com.movtery.petlib.engine.Lighting
import com.movtery.petlib.engine.Mat4
import com.movtery.petlib.engine.ModelData
import com.movtery.petlib.engine.ItemKind
import com.movtery.petlib.engine.MaterialClass
import com.movtery.petlib.engine.ModelSemantics
import com.movtery.petlib.engine.resolveMaterialClass
import com.movtery.petlib.engine.Skeleton
import com.movtery.petlib.engine.Texture
import com.movtery.petlib.engine.Vec2
import com.movtery.petlib.engine.Vec3
import com.movtery.petlib.engine.globalTransform
import com.movtery.petlib.engine.legacyBasisWithCamera
import com.movtery.petlib.engine.legacyViewProjectionWithCamera
import com.movtery.petlib.engine.nodeWorld
import com.movtery.petlib.engine.planPasses
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

private const val GL_NO_ERROR = 0
private const val GL_FRAMEBUFFER_COMPLETE = 0x8CD5
private const val GL_COLOR_BUFFER_BIT = 0x4000
private const val GL_DEPTH_BUFFER_BIT = 0x100
private const val GL_FALSE = 0
private const val GL_DEPTH_TEST = 0x0B71
private const val GL_BLEND = 0x0BE2
private const val GL_CULL_FACE = 0x0B44
private const val GL_DITHER = 0x0BD0
private const val GL_SCISSOR_TEST = 0x0C11
private const val GL_STENCIL_TEST = 0x0B90
private const val GL_POLYGON_OFFSET_FILL = 0x8037
private const val GL_FUNC_ADD = 0x8006
private const val GL_ONE = 1
private const val GL_ONE_MINUS_SRC_ALPHA = 0x0303
private const val GL_CCW = 0x0901
private const val GL_BACK = 0x0405
private const val GL_LESS = 0x0201
private const val GL_TRIANGLES = 4
private const val GL_FLOAT = 0x1406
private const val GL_UNSIGNED_INT = 0x1405
private const val GL_UNSIGNED_BYTE = 0x1401
private const val GL_ARRAY_BUFFER = 0x8892
private const val GL_ELEMENT_ARRAY_BUFFER = 0x8893
private const val GL_STATIC_DRAW = 0x88E4
private const val GL_TEXTURE_2D = 0x0DE1
private const val GL_TEXTURE0 = 0x84C0
private const val GL_TEXTURE1 = 0x84C1
private const val GL_TEXTURE_MIN_FILTER = 0x2801
private const val GL_TEXTURE_MAG_FILTER = 0x2800
private const val GL_TEXTURE_WRAP_S = 0x2802
private const val GL_TEXTURE_WRAP_T = 0x2803
private const val GL_NEAREST = 0x2600
private const val GL_CLAMP_TO_EDGE = 0x812F
private const val GL_RGBA8 = 0x8058
private const val GL_RGBA = 0x1908
private const val GL_R8 = 0x8229
private const val GL_RED = 0x1903
private const val GL_DEPTH_COMPONENT24 = 0x81A6
private const val GL_RENDERBUFFER = 0x8D41
private const val GL_FRAMEBUFFER = 0x8D40
private const val GL_COLOR_ATTACHMENT0 = 0x8CE0
private const val GL_DEPTH_ATTACHMENT = 0x8D00
private const val GL_UNPACK_ALIGNMENT = 0x0CF5


/** 模型顶点：位置 3 + UV 2 + 法线 3，共 8 个 f32（32 字节）。 */
private const val VERTEX_FLOATS = 8
private const val VERTEX_STRIDE = VERTEX_FLOATS * 4

private val MODEL_VERTEX_SHADER = """
#version 300 es
precision highp float;
layout(location = 0) in vec3 a_position;
layout(location = 1) in vec2 a_uv;
layout(location = 2) in vec3 a_normal;
uniform mat4 u_world;
uniform mat4 u_view_projection;
uniform vec3 u_light_direction;
uniform float u_contrast;
uniform float u_brightness;
out vec2 v_uv;
out float v_shade;
void main() {
    vec4 world = u_world * vec4(a_position, 1.0);
    gl_Position = u_view_projection * world;
    v_uv = a_uv;
    vec3 normal = normalize(mat3(u_world) * a_normal);
    float t = (dot(normal, u_light_direction) + 1.0) * 0.5;
    t = clamp(0.5 + (t - 0.5) * u_contrast, 0.0, 1.0);
    v_shade = (0.35 + 0.65 * t) * u_brightness;
}
""".trimIndent() + "\n"

private val MODEL_FRAGMENT_SHADER = """
#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_texture;
uniform sampler2D u_lut;
in vec2 v_uv;
in float v_shade;
out vec4 out_color;
void main() {
    vec4 base = texture(u_texture, v_uv);
    int alpha = int(floor(base.a * 255.0 + 0.5));
    if (alpha < 16) {
        discard;
    }
    int level = int(floor(clamp(v_shade / 1.5, 0.0, 1.0) * 127.0 + 0.5));
    int red = int(floor(base.r * 255.0 + 0.5));
    int green = int(floor(base.g * 255.0 + 0.5));
    int blue = int(floor(base.b * 255.0 + 0.5));
    vec3 lit = vec3(
        texelFetch(u_lut, ivec2(red, level * 3), 0).r,
        texelFetch(u_lut, ivec2(green, level * 3 + 1), 0).r,
        texelFetch(u_lut, ivec2(blue, level * 3 + 2), 0).r
    );
    out_color = vec4(lit * base.a, base.a);
}
""".trimIndent() + "\n"

private val NAME_TAG_VERTEX_SHADER = """
#version 300 es
precision highp float;
uniform mat4 u_view_projection;
uniform vec3 u_center;
uniform vec3 u_right;
uniform vec3 u_up;
uniform float u_half_width;
uniform float u_half_height;
out vec2 v_uv;
const vec2 CORNERS[6] = vec2[6](
    vec2(-1.0, 1.0), vec2(-1.0, -1.0), vec2(1.0, 1.0),
    vec2(1.0, 1.0), vec2(-1.0, -1.0), vec2(1.0, -1.0)
);
void main() {
    vec2 corner = CORNERS[gl_VertexID];
    vec3 world = u_center + u_right * (corner.x * u_half_width)
        + u_up * (corner.y * u_half_height);
    gl_Position = u_view_projection * vec4(world, 1.0);
    v_uv = vec2((corner.x + 1.0) * 0.5, (1.0 - corner.y) * 0.5);
}
""".trimIndent() + "\n"

private val NAME_TAG_FRAGMENT_SHADER = """
#version 300 es
precision highp float;
uniform sampler2D u_texture;
in vec2 v_uv;
out vec4 out_color;
void main() {
    vec4 base = texture(u_texture, v_uv);
    if (base.a * 255.0 < 16.0) {
        discard;
    }
    out_color = vec4(base.rgb * base.a, base.a);
}
""".trimIndent() + "\n"

private val PRESENT_VERTEX_SHADER = """
#version 300 es
precision highp float;
void main() {
    vec2 point = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(point * 2.0 - 1.0, 0.0, 1.0);
}
""".trimIndent() + "\n"

private val PRESENT_FRAGMENT_SHADER = """
#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_image;
uniform int u_ratio;
out vec4 out_color;
void main() {
    ivec2 source = ivec2(gl_FragCoord.xy) * u_ratio;
    vec4 color = texelFetch(u_image, source, 0);
    if (u_ratio == 2) {
        color += texelFetch(u_image, source + ivec2(1, 0), 0);
        color += texelFetch(u_image, source + ivec2(0, 1), 0);
        color += texelFetch(u_image, source + ivec2(1, 1), 0);
        color *= 0.25;
        color = floor(color * 255.0 + 0.5) / 255.0;
    }
    out_color = color;
}
""".trimIndent() + "\n"

private class DrawRange(
    val node: Int,
    val material: Int,
    val kind: ItemKind,
    /** IBO 字节偏移 */
    val offset: Int,
    val count: Int,
)

/** 渲染趟输入项：绘制段 + 纹理句柄 + 视深（仅半透明趟使用）。 */
private class GpuDrawItem(
    val range: DrawRange,
    val textureId: Int,
    val depth: Float,
    val translucent: Boolean,
)

private class CachedTexture(val texture: Texture, val id: Int)

/** GLES3 渲染后端：与 CPU 路径同一姿态管线与投影矩阵，
 * 内部 FBO 渲染后经呈现 pass 直出到当前 EGL surface。
 * 须在持有 EGL 上下文的线程调用；release 显式释放全部 GL 对象。 */
internal class PetGlRenderer private constructor() : GlRenderer {
    private var modelProgram = 0
    private var presentProgram = 0
    private var nameTagProgram = 0
    private var modelUniforms: IntArray = IntArray(0)
    private var nameTagUniforms: IntArray = IntArray(0)
    private var presentImage = 0
    private var presentRatio = 0
    private var vbo = 0
    private var ibo = 0
    private var vao = 0
    private var presentVao = 0
    /** 网格缓存键：上次上传的模型数据引用 */
    private var cachedData: ModelData? = null
    private val ranges = ArrayList<DrawRange>()
    /** 各绘制段的模型空间质心 */
    private val rangeCentroids = ArrayList<Vec3>()
    private val textures = ArrayList<CachedTexture>()
    private var lut = 0
    private var lutSignature: IntArray? = null
    private var fbo = 0
    private var color = 0
    private var depth = 0
    private var targetWidth = 0
    private var targetHeight = 0
    private val world = ArrayList<Mat4?>()
    private val chain = ArrayList<Int>()

    companion object {
        fun create(): PetGlRenderer? {
            val renderer = PetGlRenderer()
            val error = renderer.initialize()
            if (error != null) {
                renderer.release()
                return null
            }
            return renderer
        }
    }

    private fun initialize(): String? {
        modelProgram = createProgram(MODEL_VERTEX_SHADER, MODEL_FRAGMENT_SHADER)
            ?: return lastProgramError ?: "Failed to create OpenGL programs."
        modelUniforms = arrayOf(
            "u_world", "u_view_projection", "u_texture", "u_lut",
            "u_light_direction", "u_contrast", "u_brightness",
        ).map { uniformLocation(modelProgram, it) }.toIntArray()
        presentProgram = createProgram(PRESENT_VERTEX_SHADER, PRESENT_FRAGMENT_SHADER)
            ?: return lastProgramError ?: "Failed to create OpenGL programs."
        presentImage = uniformLocation(presentProgram, "u_image")
        presentRatio = uniformLocation(presentProgram, "u_ratio")
        nameTagProgram = createProgram(NAME_TAG_VERTEX_SHADER, NAME_TAG_FRAGMENT_SHADER)
            ?: return lastProgramError ?: "Failed to create OpenGL programs."
        nameTagUniforms = arrayOf(
            "u_view_projection", "u_center", "u_right", "u_up",
            "u_half_width", "u_half_height", "u_texture",
        ).map { uniformLocation(nameTagProgram, it) }.toIntArray()
        val ids = IntArray(2)
        GLES30.glGenTextures(1, ids, 0)
        lut = ids[0]
        GLES30.glGenVertexArrays(1, ids, 1)
        presentVao = ids[1]
        if (lut == 0 || presentVao == 0) {
            return "Failed to create OpenGL LUT or present VAO."
        }
        GLES30.glActiveTexture(GL_TEXTURE1)
        GLES30.glBindTexture(GL_TEXTURE_2D, lut)
        configureTexture()
        return checkGl("OpenGL initialization")
    }

    override fun render(
        skeleton: Skeleton,
        textures: List<Texture?>,
        light: Lighting,
        outerLayer: Boolean,
        width: Int,
        height: Int,
        cameraDistance: Float,
        cameraTargetYOffset: Float,
        superSample: Float,
        nameTag: Texture?,
    ): String? {
        val ratio = when (superSample) {
            1f -> 1
            2f -> 2
            else -> return "OpenGL rendering supports super_sample 1 or 2, got $superSample."
        }
        if (width == 0 || height == 0) {
            return "OpenGL dimensions must be positive."
        }
        val outputWidth = width
        val outputHeight = height
        // 与 CPU render_impl 使用同一取整规则，禁止隐式更换倍率。
        val fw = maxOf(Math.round(width * superSample), 1)
        val fh = maxOf(Math.round(height * superSample), 1)
        val targetWidth = fw
        val targetHeight = fh

        val data = skeleton.model
        if (cachedData !== data) {
            rebuildMesh(data)?.let { return it }
            cachedData = data
        }
        ensureTarget(fw, fh, targetWidth, targetHeight)?.let { return it }
        syncTextures(textures, nameTag)?.let { return it }
        syncLighting(light)?.let { return it }

        val projection = legacyViewProjectionWithCamera(
            fw.toFloat(), fh.toFloat(), cameraDistance, cameraTargetYOffset,
        )
        GLES30.glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, targetWidth, targetHeight)
        GLES30.glDisable(GL_DITHER)
        GLES30.glDisable(GL_SCISSOR_TEST)
        GLES30.glDisable(GL_STENCIL_TEST)
        GLES30.glDisable(GL_POLYGON_OFFSET_FILL)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glDepthMask(true)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClearDepthf(1f)
        GLES30.glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GL_DEPTH_TEST)
        GLES30.glDepthFunc(GL_LESS)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GL_BLEND)
        GLES30.glBlendEquation(GL_FUNC_ADD)
        GLES30.glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glFrontFace(GL_CCW)
        GLES30.glCullFace(GL_BACK)
        GLES30.glUseProgram(modelProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glUniform1i(modelUniforms[2], 0)
        GLES30.glUniform1i(modelUniforms[3], 1)
        GLES30.glActiveTexture(GL_TEXTURE1)
        GLES30.glBindTexture(GL_TEXTURE_2D, lut)
        val direction = light.direction()
        GLES30.glUniform3f(
            modelUniforms[4], direction.x, direction.y, direction.z,
        )
        GLES30.glUniform1f(modelUniforms[5], light.contrast())
        GLES30.glUniform1f(modelUniforms[6], light.brightness())
        val projectionValues = projection.toColsArray()
        GLES30.glUniformMatrix4fv(modelUniforms[1], 1, false, projectionValues, 0)

        world.clear()
        repeat(data.nodes.size) { world.add(null) }
        chain.clear()
        val global = globalTransform(skeleton)
        val view = legacyBasisWithCamera(
            Vec2(fw.toFloat(), fh.toFloat()),
            cameraDistance, cameraTargetYOffset,
        )
        // 拆分与排序规则与 CPU 后端共享同一实现（RenderPlan.kt）。
        val items = ArrayList<GpuDrawItem>(ranges.size)
        for ((index, range) in ranges.withIndex()) {
            if (range.kind == ItemKind.LAYER && !outerLayer) {
                continue
            }
            val texture = textures.getOrNull(range.material) ?: continue
            val textureId = textureId(texture)
                ?: return "OpenGL texture cache is missing an active model texture."
            val translucent = resolveMaterialClass(
                ModelSemantics.PLAYER, range.kind, texture.hasTranslucency,
            ) == MaterialClass.TRANSLUCENT
            var depth = 0f
            if (translucent) {
                val centroidWorld = nodeWorld(data, skeleton, global, range.node, world, chain)
                    .transformPoint3(rangeCentroids[index])
                val (projected, _) = view.projectView(centroidWorld)
                depth = projected.z
            }
            items.add(GpuDrawItem(range, textureId, depth, translucent))
        }
        val plan = planPasses(items, { it.translucent }, { it.depth })
        for (item in plan.opaque) {
            drawModelRange(item.range, item.textureId, data, skeleton, global)
        }
        checkGl("OpenGL model draw")?.let { return it }

        if (plan.translucent.isNotEmpty()) {
            GLES30.glDepthMask(false)
            for (item in plan.translucent) {
                drawModelRange(item.range, item.textureId, data, skeleton, global)
            }
            checkGl("OpenGL translucent draw")?.let { return it }
        }

        if (nameTag != null) {
            val board: Billboard? = com.movtery.petlib.engine.billboard(
                data, skeleton, nameTag, outerLayer, view,
            )
            if (board != null) {
                val textureId = textureId(nameTag)
                    ?: return "OpenGL texture cache is missing the NameTag texture."
                GLES30.glUseProgram(nameTagProgram)
                GLES30.glBindVertexArray(presentVao)
                GLES30.glDisable(GL_CULL_FACE)
                GLES30.glEnable(GL_DEPTH_TEST)
                GLES30.glDepthMask(false)
                GLES30.glEnable(GL_BLEND)
                GLES30.glActiveTexture(GL_TEXTURE0)
                GLES30.glBindTexture(GL_TEXTURE_2D, textureId)
                GLES30.glUniform1i(nameTagUniforms[6], 0)
                GLES30.glUniform3f(
                    nameTagUniforms[1], board.center.x, board.center.y, board.center.z,
                )
                GLES30.glUniform3f(
                    nameTagUniforms[2], board.right.x, board.right.y, board.right.z,
                )
                GLES30.glUniform3f(nameTagUniforms[3], board.up.x, board.up.y, board.up.z)
                GLES30.glUniform1f(nameTagUniforms[4], board.halfWidth)
                GLES30.glUniform1f(nameTagUniforms[5], board.halfHeight)
                GLES30.glUniformMatrix4fv(nameTagUniforms[0], 1, false, projectionValues, 0)
                GLES30.glDrawArrays(GL_TRIANGLES, 0, 6)
                checkGl("OpenGL NameTag draw")?.let { return it }
            }
        }

        GLES30.glBindFramebuffer(GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, outputWidth, outputHeight)
        GLES30.glDisable(GL_DEPTH_TEST)
        GLES30.glDisable(GL_CULL_FACE)
        GLES30.glDisable(GL_BLEND)
        GLES30.glDisable(GL_DITHER)
        GLES30.glDepthMask(false)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(presentProgram)
        GLES30.glBindVertexArray(presentVao)
        GLES30.glActiveTexture(GL_TEXTURE0)
        GLES30.glBindTexture(GL_TEXTURE_2D, color)
        GLES30.glUniform1i(presentImage, 0)
        GLES30.glUniform1i(presentRatio, ratio)
        GLES30.glDrawArrays(GL_TRIANGLES, 0, 3)
        return checkGl("OpenGL present")
    }

    private fun drawModelRange(
        range: DrawRange,
        textureId: Int,
        data: ModelData,
        skeleton: Skeleton,
        global: Mat4,
    ) {
        if (range.kind == ItemKind.LAYER) {
            GLES30.glDisable(GL_CULL_FACE)
        } else {
            GLES30.glEnable(GL_CULL_FACE)
        }
        GLES30.glActiveTexture(GL_TEXTURE0)
        GLES30.glBindTexture(GL_TEXTURE_2D, textureId)
        val nodeWorld = nodeWorld(data, skeleton, global, range.node, world, chain)
        val worldValues = nodeWorld.toColsArray()
        GLES30.glUniformMatrix4fv(modelUniforms[0], 1, false, worldValues, 0)
        GLES30.glDrawElements(GL_TRIANGLES, range.count, GL_UNSIGNED_INT, range.offset)
    }

    private fun rebuildMesh(data: ModelData): String? {
        val vertexData = ArrayList<Float>(1024)
        val indexData = ArrayList<Int>(1024)
        val newRanges = ArrayList<DrawRange>(data.drawList.size)
        val newCentroids = ArrayList<Vec3>(data.drawList.size)
        for (item in data.drawList) {
            val primitive = data.primitive(item)
            val base = vertexData.size / VERTEX_FLOATS
            val first = indexData.size
            val count = primitive.positions.size / 3
            var sumX = 0f
            var sumY = 0f
            var sumZ = 0f
            for (index in 0 until count) {
                val px = primitive.positions[index * 3]
                val py = primitive.positions[index * 3 + 1]
                val pz = primitive.positions[index * 3 + 2]
                vertexData.add(px)
                vertexData.add(py)
                vertexData.add(pz)
                vertexData.add(primitive.uvs[index * 2])
                vertexData.add(primitive.uvs[index * 2 + 1])
                vertexData.add(primitive.normals[index * 3])
                vertexData.add(primitive.normals[index * 3 + 1])
                vertexData.add(primitive.normals[index * 3 + 2])
                sumX += px
                sumY += py
                sumZ += pz
            }
            for (index in primitive.indices) {
                val mapped = base + index
                if (index < 0 || mapped >= Int.MAX_VALUE) {
                    return "OpenGL mesh index overflow."
                }
                if (mapped >= vertexData.size / VERTEX_FLOATS) {
                    return "OpenGL mesh index is out of bounds."
                }
                indexData.add(mapped)
            }
            newRanges.add(
                DrawRange(
                    node = item.node,
                    material = item.material,
                    kind = item.kind,
                    offset = first * 4,
                    count = indexData.size - first,
                )
            )
            newCentroids.add(
                if (count > 0) Vec3(sumX / count, sumY / count, sumZ / count) else Vec3.ZERO
            )
        }
        if (vertexData.isEmpty() || indexData.isEmpty()) {
            return "OpenGL model has no triangles."
        }
        val vertexBytes = vertexData.size * 4
        val indexBytes = indexData.size * 4

        deleteMesh()
        val ids = IntArray(3)
        GLES30.glGenBuffers(1, ids, 0)
        vbo = ids[0]
        GLES30.glGenBuffers(1, ids, 1)
        ibo = ids[1]
        GLES30.glGenVertexArrays(1, ids, 2)
        vao = ids[2]
        if (vbo == 0 || ibo == 0 || vao == 0) {
            deleteMesh()
            return "Failed to create OpenGL mesh objects."
        }
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GL_ARRAY_BUFFER, vertexBytes, floatBufferOf(vertexData), GL_STATIC_DRAW)
        GLES30.glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GL_ELEMENT_ARRAY_BUFFER, indexBytes, intBufferOf(indexData), GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GL_FLOAT, false, VERTEX_STRIDE, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GL_FLOAT, false, VERTEX_STRIDE, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GL_FLOAT, false, VERTEX_STRIDE, 20)
        val error = checkGl("OpenGL mesh upload")
        if (error != null) {
            deleteMesh()
            return error
        }
        ranges.clear()
        ranges.addAll(newRanges)
        rangeCentroids.clear()
        rangeCentroids.addAll(newCentroids)
        return null
    }

    private fun ensureTarget(width: Int, height: Int, glWidth: Int, glHeight: Int): String? {
        if (fbo == 0) {
            val ids = IntArray(3)
            GLES30.glGenFramebuffers(1, ids, 0)
            fbo = ids[0]
            GLES30.glGenTextures(1, ids, 1)
            color = ids[1]
            GLES30.glGenRenderbuffers(1, ids, 2)
            depth = ids[2]
            if (fbo == 0 || color == 0 || depth == 0) {
                releaseTarget()
                return "Failed to create OpenGL framebuffer objects."
            }
        }
        if (targetWidth == width && targetHeight == height) {
            return null
        }
        targetWidth = 0
        targetHeight = 0
        GLES30.glActiveTexture(GL_TEXTURE0)
        GLES30.glBindTexture(GL_TEXTURE_2D, color)
        configureTexture()
        GLES30.glTexImage2D(
            GL_TEXTURE_2D, 0, GL_RGBA8, glWidth, glHeight, 0, GL_RGBA, GL_UNSIGNED_BYTE, null,
        )
        GLES30.glBindRenderbuffer(GL_RENDERBUFFER, depth)
        GLES30.glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, glWidth, glHeight)
        GLES30.glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(
            GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0,
        )
        GLES30.glFramebufferRenderbuffer(
            GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth,
        )
        checkGl("OpenGL framebuffer allocation")?.let { return it }
        val status = GLES30.glCheckFramebufferStatus(GL_FRAMEBUFFER)
        if (status != GL_FRAMEBUFFER_COMPLETE) {
            return String.format("OpenGL framebuffer is incomplete: 0x%04X.", status)
        }
        targetWidth = width
        targetHeight = height
        return null
    }

    private fun syncTextures(textures: List<Texture?>, nameTag: Texture?): String? {
        val desired = ArrayList<Texture>()
        for (texture in textures) {
            texture?.let { if (desired.none { old -> old === it }) desired.add(it) }
        }
        nameTag?.let { if (desired.none { old -> old === it }) desired.add(it) }
        val kept = ArrayList<CachedTexture>(this.textures.size)
        for (cached in this.textures) {
            if (desired.any { it === cached.texture }) {
                kept.add(cached)
            } else {
                GLES30.glDeleteTextures(1, intArrayOf(cached.id), 0)
            }
        }
        this.textures.clear()
        this.textures.addAll(kept)
        for (texture in desired) {
            if (this.textures.none { it.texture === texture }) {
                val id = uploadTexture(texture) ?: return lastUploadError
                this.textures.add(CachedTexture(texture, id))
            }
        }
        return null
    }

    private var lastUploadError: String? = null

    private fun textureId(texture: Texture): Int? =
        textures.firstOrNull { it.texture === texture }?.id

    private fun syncLighting(light: Lighting): String? {
        val signature = light.signature()
        if (lutSignature?.contentEquals(signature) == true) {
            return null
        }
        val levels = light.flatLevels()
        GLES30.glActiveTexture(GL_TEXTURE1)
        GLES30.glBindTexture(GL_TEXTURE_2D, lut)
        GLES30.glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        val buffer = ByteBuffer.allocateDirect(levels.size).order(ByteOrder.nativeOrder())
        buffer.put(levels)
        buffer.position(0)
        GLES30.glTexImage2D(
            GL_TEXTURE_2D, 0, GL_R8, 256, LIGHT_LEVELS * 3, 0, GL_RED, GL_UNSIGNED_BYTE, buffer,
        )
        checkGl("OpenGL lighting LUT upload")?.let { return it }
        lutSignature = signature
        return null
    }

    /** 在当前线程的 EGL 上下文释放全部 GL 对象；普通析构不调用 GL。 */
    override fun release() {
        deleteMesh()
        for (cached in textures) {
            GLES30.glDeleteTextures(1, intArrayOf(cached.id), 0)
        }
        textures.clear()
        if (lut != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(lut), 0)
        }
        if (presentVao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(presentVao), 0)
        }
        if (modelProgram != 0) {
            GLES30.glDeleteProgram(modelProgram)
        }
        if (presentProgram != 0) {
            GLES30.glDeleteProgram(presentProgram)
        }
        if (nameTagProgram != 0) {
            GLES30.glDeleteProgram(nameTagProgram)
        }
        lut = 0
        presentVao = 0
        modelProgram = 0
        presentProgram = 0
        nameTagProgram = 0
        lutSignature = null
        world.clear()
        chain.clear()
        releaseTarget()
    }

    private fun deleteMesh() {
        if (vbo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
        }
        if (ibo != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(ibo), 0)
        }
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        }
        vbo = 0
        ibo = 0
        vao = 0
        cachedData = null
        ranges.clear()
        rangeCentroids.clear()
    }

    private fun releaseTarget() {
        if (fbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        }
        if (color != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(color), 0)
        }
        if (depth != 0) {
            GLES30.glDeleteRenderbuffers(1, intArrayOf(depth), 0)
        }
        fbo = 0
        color = 0
        depth = 0
        targetWidth = 0
        targetHeight = 0
    }

    // ---- 以下为 GL 辅助 ----

    private var lastProgramError: String? = null

    private fun uniformLocation(program: Int, name: String): Int {
        val location = GLES30.glGetUniformLocation(program, name)
        if (location < 0) {
            lastProgramError = "OpenGL uniform $name not found."
        }
        return location
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int? {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (vertexShader == 0 || fragmentShader == 0) {
            return null
        }
        val program = GLES30.glCreateProgram()
        if (program == 0) {
            return null
        }
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == GL_FALSE) {
            lastProgramError = "Program link failed: ${GLES30.glGetProgramInfoLog(program)}"
            GLES30.glDeleteProgram(program)
            return null
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            return 0
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == GL_FALSE) {
            lastProgramError = "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}"
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun checkGl(operation: String): String? {
        val error = GLES30.glGetError()
        if (error != GL_NO_ERROR) {
            return String.format("%s failed: 0x%04X", operation, error)
        }
        return null
    }

    private fun uploadTexture(texture: Texture): Int? {
        if (texture.width <= 0 || texture.height <= 0) {
            lastUploadError = "OpenGL texture dimensions must be positive."
            return null
        }
        val expected = texture.width.toLong() * texture.height * 4
        if (texture.pixels.size.toLong() != expected) {
            lastUploadError = "OpenGL texture pixel buffer has the wrong length."
            return null
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        if (id == 0) {
            lastUploadError = "Failed to create OpenGL texture."
            return null
        }
        GLES30.glActiveTexture(GL_TEXTURE0)
        GLES30.glBindTexture(GL_TEXTURE_2D, id)
        configureTexture()
        GLES30.glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        val buffer = ByteBuffer.allocateDirect(texture.pixels.size)
            .order(ByteOrder.nativeOrder())
        buffer.put(texture.pixels)
        buffer.position(0)
        GLES30.glTexImage2D(
            GL_TEXTURE_2D, 0, GL_RGBA8, texture.width, texture.height, 0,
            GL_RGBA, GL_UNSIGNED_BYTE, buffer,
        )
        val error = checkGl("OpenGL texture upload")
        if (error != null) {
            GLES30.glDeleteTextures(1, intArrayOf(id), 0)
            lastUploadError = error
            return null
        }
        return id
    }
}

private fun configureTexture() {
    GLES30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
    GLES30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
    GLES30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
    GLES30.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
}

private fun floatBufferOf(values: List<Float>): FloatBuffer {
    val buffer = ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    for (value in values) {
        buffer.put(value)
    }
    buffer.position(0)
    return buffer
}

private fun intBufferOf(values: List<Int>): ByteBuffer {
    val buffer = ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
    for (value in values) {
        buffer.putInt(value)
    }
    buffer.position(0)
    return buffer
}
