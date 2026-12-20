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

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.abs
import kotlin.math.floor

/** glTF 2.0 子集解析：GLB 二进制容器与内嵌 data URI 的 .gltf。
 *
 * 仅支持项目模型契约要求的子集：
 * - 单 buffer（GLB BIN chunk 或 data URI）
 * - TRS 节点树（不接受 matrix）
 * - 三角形网格 primitive（POSITION/NORMAL/TEXCOORD_0，f32；索引 u16/u32）
 * - 材质名（供皮肤/披风映射），不解析 PBR 参数
 * - 动画 rotation/translation 通道，LINEAR 插值，标量时间轴
 */
internal object Gltf {

    /** 动画时间轴：均匀网格（帧率恒定，O(1) 采样）或一般时间点（对分查找）。 */
    sealed class Times {
        /** 均匀网格：每秒帧数 */
        class Uniform(val fps: Float) : Times()

        /** 任意非均匀时间点（秒，单调不减） */
        class General(val times: FloatArray) : Times()

        /** 时间轴时长：均匀网格由键数与采样率推算，一般时间轴取末键。 */
        fun duration(keys: Int): Float = when (this) {
            is Uniform -> (maxOf(keys, 1) - 1) / fps
            is General -> times.lastOrNull() ?: 0f
        }
    }

    /** 图片来源：内嵌字节可解码为纹理；外部引用由运行时纹理覆盖（皮肤/披风）。 */
    sealed class ImageSource {
        class Data(val bytes: ByteArray) : ImageSource()
        object External : ImageSource()
    }

    class GltfNode(
        val name: String?,
        val children: List<Int>,
        /** 局部平移（glTF 单位），x3 */
        val translation: FloatArray,
        /** 局部旋转 (x, y, z, w) */
        val rotation: FloatArray,
        /** 局部缩放 */
        val scale: FloatArray,
        /** 网格索引（document.meshes 下标） */
        val mesh: Int?,
    )

    class GltfPrimitive(
        /** 位置，平铺 x3 */
        val positions: FloatArray,
        /** 法线，平铺 x3 */
        val normals: FloatArray,
        /** UV，平铺 x2 */
        val uvs: FloatArray,
        val indices: IntArray,
        /** 材质索引（document.materials 下标） */
        val material: Int,
    )

    class GltfMesh(val primitives: List<GltfPrimitive>)

    class GltfMaterial(
        val name: String?,
        /** 基色纹理索引（document.textures 下标）；未绑定为 null */
        val baseColorTexture: Int?,
    )

    /** 动画通道：同一节点的旋转与平移合并为一条。 */
    class GltfAnimChannel(
        /** 目标节点索引 */
        val node: Int,
        /** 旋转四元数键，平铺 (x, y, z, w) */
        var rotationKeys: FloatArray = FloatArray(0),
        /** 平移键，平铺 x3 */
        var translationKeys: FloatArray = FloatArray(0),
        /** 旋转通道时间轴；平移通道时间轴 */
        var rotationTimes: Times? = null,
        var translationTimes: Times? = null,
    )

    class GltfAnimClip(val name: String, val channels: List<GltfAnimChannel>)

    class GltfDocument(
        val nodes: List<GltfNode>,
        val meshes: List<GltfMesh>,
        val materials: List<GltfMaterial>,
        /** 纹理表：每项为图片索引（textures[i].source） */
        val textures: List<Int>,
        /** 图片表：内嵌或外部引用 */
        val images: List<ImageSource>,
        val animations: List<GltfAnimClip>,
        /** 场景根节点（scenes[0].nodes） */
        val roots: List<Int>,
    )

    private const val COMPONENT_F32 = 5126
    private const val COMPONENT_U16 = 5123
    private const val COMPONENT_U32 = 5125

    /** 解析模型字节（GLB 容器或内嵌 .gltf）。数据非法时抛 [IllegalArgumentException]。 */
    fun parse(bytes: ByteArray): GltfDocument {
        val isGlb = bytes.size >= 4 &&
            bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
        return if (isGlb) {
            val (json, bin) = parseGlb(bytes)
            buildDocument(json, bin)
        } else {
            val json = parseJson(bytes, "glTF JSON parse failed")
            buildDocument(json, null)
        }
    }

    private fun parseJson(bytes: ByteArray, context: String): JsonObject =
        try {
            val element = JsonParser.parseString(String(bytes, Charsets.UTF_8))
            if (element.isJsonObject) element.asJsonObject
            else throw IllegalArgumentException("$context: expected a JSON object")
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw IllegalArgumentException("$context: ${error.message}")
        }

    /** 解析 GLB 容器头与两个 chunk，返回 (JSON, BIN)。 */
    private fun parseGlb(bytes: ByteArray): Pair<JsonObject, ByteArray> {
        if (bytes.size < 20) {
            throw IllegalArgumentException("incomplete GLB file")
        }
        val magic = leU32(bytes, 0)
        val version = leU32(bytes, 4)
        val total = leU32(bytes, 8)
        if (magic != 0x46546C67L) {
            throw IllegalArgumentException("invalid GLB magic")
        }
        if (version != 2L) {
            throw IllegalArgumentException("unsupported GLB version: $version")
        }
        if (total > bytes.size) {
            throw IllegalArgumentException("GLB declared length exceeds file size")
        }
        val jsonLen = leU32(bytes, 12).toInt()
        if (!bytes.contentMatchesAt(16, "JSON")) {
            throw IllegalArgumentException("first GLB chunk is not JSON")
        }
        if (20 + jsonLen > bytes.size) {
            throw IllegalArgumentException("GLB JSON chunk out of bounds")
        }
        val json = parseJson(bytes.copyOfRange(20, 20 + jsonLen), "GLB JSON parse failed")

        var bin = ByteArray(0)
        var pos = 20 + jsonLen
        if (pos + 8 <= bytes.size) {
            val binLen = leU32(bytes, pos).toInt()
            if (!bytes.contentMatchesAt(pos + 4, "BIN\u0000")) {
                throw IllegalArgumentException("second GLB chunk is not BIN")
            }
            pos += 8
            if (pos + binLen > bytes.size) {
                throw IllegalArgumentException("GLB BIN chunk out of bounds")
            }
            bin = bytes.copyOfRange(pos, pos + binLen)
        }
        return json to bin
    }

    private fun ByteArray.contentMatchesAt(offset: Int, text: String): Boolean {
        if (offset + text.length > size) return false
        for (i in text.indices) {
            if (this[offset + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private fun leU32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)

    /** 手写 base64 解码（标准字母表，容忍空白）。 */
    internal fun base64Decode(input: String): ByteArray {
        fun value(b: Byte): Int = when (b) {
            in 'A'.code.toByte()..'Z'.code.toByte() -> b - 'A'.code.toByte()
            in 'a'.code.toByte()..'z'.code.toByte() -> b - 'a'.code.toByte() + 26
            in '0'.code.toByte()..'9'.code.toByte() -> b - '0'.code.toByte() + 52
            '+'.code.toByte() -> 62
            '/'.code.toByte() -> 63
            else -> throw IllegalArgumentException(
                "invalid base64 character ${"%#04x".format(b)}"
            )
        }
        val clean = input.mapNotNull { c ->
            val code = c.code
            if (code == ' '.code || code == '\t'.code || code == '\n'.code ||
                code == '\r'.code || code == 12 || code == 11
            ) null else code.toByte()
        }.toByteArray()
        if (clean.size % 4 != 0) {
            throw IllegalArgumentException("base64 length not a multiple of 4")
        }
        val out = ByteArray(clean.size * 3 / 4)
        var written = 0
        var chunkStart = 0
        while (chunkStart < clean.size) {
            val chunk = clean.copyOfRange(chunkStart, chunkStart + 4)
            chunkStart += 4
            var pad = 0
            for (i in 3 downTo 0) {
                if (chunk[i] == '='.code.toByte()) pad++ else break
            }
            if (pad > 2) {
                throw IllegalArgumentException("invalid base64 padding")
            }
            var acc = 0
            for (slot in 0 until 4) {
                val b = chunk[slot]
                if (b == '='.code.toByte()) {
                    // 填充位之后不允许再有数据位
                    for (rest in slot until 4) {
                        if (chunk[rest] != '='.code.toByte()) {
                            throw IllegalArgumentException("invalid base64 padding position")
                        }
                    }
                    continue
                }
                acc = acc or (value(b) shl (18 - slot * 6))
            }
            val outputs = 3 - pad
            val shifts = intArrayOf(16, 8, 0)
            for (k in 0 until outputs) {
                out[written++] = ((acc shr shifts[k]) and 0xFF).toByte()
            }
        }
        return out.copyOf(written)
    }

    /** 从 JSON 提取内嵌 buffer：仅支持 data URI，返回其二进制内容。 */
    private fun embeddedBuffer(json: JsonObject): ByteArray {
        val buffers = json.arr("buffers")
            ?: throw IllegalArgumentException("missing buffers")
        if (buffers.size() != 1) {
            throw IllegalArgumentException(
                "only a single buffer is supported, got ${buffers.size()}"
            )
        }
        val uri = buffers[0].obj()?.str("uri")
            ?: throw IllegalArgumentException(
                "buffer lacks an embedded data URI (external .bin unsupported)"
            )
        if (!uri.startsWith("data:")) {
            throw IllegalArgumentException("buffer URI is not an embedded data URI")
        }
        val payload = uri.split(',').getOrNull(1)
            ?: throw IllegalArgumentException("data URI missing payload")
        return base64Decode(payload)
    }

    // ---- Gson 访问辅助（模拟 serde_json 索引的 null 宽容语义） ----

    private fun JsonObject?.arr(name: String): JsonArray? =
        this?.get(name)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonElement?.obj(): JsonObject? =
        this?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject?.obj(name: String): JsonObject? = this?.get(name)?.obj()

    /** 等价 serde_json 索引：缺失或 null 返回 null。 */
    private fun JsonObject?.e(name: String): JsonElement? = this?.get(name)

    private fun JsonElement?.str(): String? =
        this?.takeIf { it.isJsonPrimitive && asJsonPrimitive.isString }?.asString

    private fun JsonObject?.str(name: String): String? = this?.get(name).str()

    /** serde_json `as_u64` 语义：仅无符号整数值可取，小数与负数返回 null。 */
    private fun JsonElement?.uint(): Int? {
        if (this == null || !isJsonPrimitive) return null
        return try {
            val value = asJsonPrimitive.asNumber.toDouble()
            if (value >= 0 && value == floor(value) && value <= Int.MAX_VALUE) value.toInt() else null
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonElement?.f32(): Float? {
        if (this == null || !isJsonPrimitive) return null
        return try {
            asJsonPrimitive.asDouble.toFloat()
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonArray.getOrNull(index: Int): JsonElement? =
        if (index >= 0 && index < size()) get(index) else null

    /** 构建文档：`bin` 为 GLB BIN chunk；null 时从 JSON data URI 提取。 */
    private fun buildDocument(json: JsonObject, bin: ByteArray?): GltfDocument {
        val binResolved = bin ?: embeddedBuffer(json)

        val materials = json.arr("materials")
            ?.map { m ->
                GltfMaterial(
                    name = m.obj()?.str("name"),
                    baseColorTexture = m.obj()?.obj("pbrMetallicRoughness")
                        ?.obj("baseColorTexture")?.get("index").uint(),
                )
            }
            ?: emptyList()

        val images = json.arr("images")
            ?.map { img ->
                val obj = img.obj()
                val view = obj?.get("bufferView").uint()
                if (view != null) {
                    ImageSource.Data(readBufferView(json, binResolved, view))
                } else {
                    val uri = obj?.get("uri").str()
                    if (uri != null) {
                        if (!uri.startsWith("data:")) {
                            // 外部图片不可自包含解析；玩家模型由皮肤/披风替换，
                            // 道具模型在加载入口按需拒绝。
                            ImageSource.External
                        } else {
                            val payload = uri.split(',').getOrNull(1)
                                ?: throw IllegalArgumentException("image data URI missing payload")
                            ImageSource.Data(base64Decode(payload))
                        }
                    } else {
                        throw IllegalArgumentException("image lacks bufferView or embedded URI")
                    }
                }
            }
            ?: emptyList()

        val textures = json.arr("textures")
            ?.map { t ->
                t.obj()?.get("source").uint()
                    ?: throw IllegalArgumentException("texture lacks source (image index)")
            }
            ?: emptyList()

        val meshes = json.arr("meshes")
            ?.map { m ->
                val primitives = m.obj()?.arr("primitives")
                    ?: throw IllegalArgumentException("mesh lacks primitives")
                GltfMesh(primitives.map { p -> buildPrimitive(json, binResolved, p.obj()) })
            }
            ?: emptyList()

        val nodes = json.arr("nodes")
            ?.map { buildNode(it.obj()) }
            ?: emptyList()

        val animations = json.arr("animations")
            ?.map { a -> buildClip(json, binResolved, a.obj()) }
            ?: emptyList()

        val roots = json.arr("scenes")?.getOrNull(0)?.obj()?.arr("nodes")
            ?.map { node ->
                node.uint() ?: throw IllegalArgumentException("invalid scene root node")
            }
            ?: emptyList()

        return GltfDocument(nodes, meshes, materials, textures, images, animations, roots)
    }

    /** 读取 bufferView 的原始字节（供内嵌图片使用）。 */
    private fun readBufferView(json: JsonObject, bin: ByteArray, index: Int): ByteArray {
        val view = json.arr("bufferViews")?.getOrNull(index)?.obj()
            ?: throw IllegalArgumentException("bufferView $index does not exist")
        val offset = view.e("byteOffset").uint() ?: 0
        val length = view.e("byteLength").uint() ?: 0
        if (offset + length > bin.size) {
            throw IllegalArgumentException("bufferView $index data out of bounds")
        }
        return bin.copyOfRange(offset, offset + length)
    }

    private fun buildNode(node: JsonObject?): GltfNode {
        if (node?.has("matrix") == true) {
            throw IllegalArgumentException(
                "node ${node.str("name") ?: "?"} uses matrix; the contract requires TRS"
            )
        }
        val translation = f32Vec3(node.e("translation")) ?: floatArrayOf(0f, 0f, 0f)
        val rotation = f32Vec4(node.e("rotation")) ?: floatArrayOf(0f, 0f, 0f, 1f)
        val scale = f32Vec3(node.e("scale")) ?: floatArrayOf(1f, 1f, 1f)
        return GltfNode(
            name = node.str("name"),
            children = node.arr("children")?.mapNotNull { it.uint() } ?: emptyList(),
            translation = translation,
            rotation = rotation,
            scale = scale,
            mesh = node.e("mesh").uint(),
        )
    }

    private fun f32Vec3(v: JsonElement?): FloatArray? {
        val a = v?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        if (a.size() != 3) return null
        return floatArrayOf(
            a[0].f32() ?: return null,
            a[1].f32() ?: return null,
            a[2].f32() ?: return null,
        )
    }

    private fun f32Vec4(v: JsonElement?): FloatArray? {
        val a = v?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        if (a.size() != 4) return null
        return floatArrayOf(
            a[0].f32() ?: return null,
            a[1].f32() ?: return null,
            a[2].f32() ?: return null,
            a[3].f32() ?: return null,
        )
    }

    private fun buildPrimitive(json: JsonObject, bin: ByteArray, primitive: JsonObject?): GltfPrimitive {
        val mode = primitive.e("mode").uint() ?: 4
        if (mode != 4) {
            throw IllegalArgumentException(
                "only triangle meshes (mode 4) are supported, got $mode"
            )
        }
        val attributes = primitive.obj("attributes")
            ?: throw IllegalArgumentException("primitive lacks attributes")

        val positions = wrap("POSITION") {
            readVec3Accessor(json, bin, attributes.get("POSITION"))
        }
        val normals = wrap("NORMAL") {
            readVec3Accessor(json, bin, attributes.get("NORMAL"))
        }
        val uvs = wrap("TEXCOORD_0") {
            readVec2Accessor(json, bin, attributes.get("TEXCOORD_0"))
        }
        // 扁平数组：位置/法线 x3，UV x2，按顶点数比较
        val vertexCount = positions.size / 3
        if (uvs.size / 2 != vertexCount || normals.size / 3 != vertexCount) {
            throw IllegalArgumentException("vertex attribute count mismatch")
        }
        val indices = wrap("indices") {
            readIndexAccessor(json, bin, primitive.e("indices"))
        }
        val material = primitive.e("material").uint() ?: 0
        return GltfPrimitive(positions, normals, uvs, indices, material)
    }

    private inline fun <T> wrap(label: String, block: () -> T): T =
        try {
            block()
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("$label: ${error.message}")
        }

    private fun buildClip(json: JsonObject, bin: ByteArray, anim: JsonObject?): GltfAnimClip {
        val name = anim.str("name") ?: ""
        val samplers = anim.arr("samplers")
            ?: throw IllegalArgumentException("animation lacks samplers")
        val channels = ArrayList<GltfAnimChannel>()
        val rawChannels = anim.arr("channels")
            ?: throw IllegalArgumentException("animation lacks channels")
        for (channelElement in rawChannels) {
            val target = channelElement.obj()?.obj("target") ?: continue
            // path 不在支持集合内（scale/weights 等）时忽略该通道
            val path = target.str("path") ?: ""
            if (path != "rotation" && path != "translation") {
                continue
            }
            val node = target.e("node").uint() ?: continue
            val sampler = samplers.getOrNull(channelElement.obj()?.get("sampler").uint() ?: Int.MAX_VALUE)?.obj()
                ?: throw IllegalArgumentException("animation channel sampler index out of bounds")
            val interp = sampler.str("interpolation")
            if (interp != null && interp != "LINEAR") {
                throw IllegalArgumentException(
                    "animation \"$name\": interpolation $interp unsupported; " +
                        "the contract requires LINEAR"
                )
            }
            val rawTimes = readScalarTimes(json, bin, sampler.e("input"))
            val values = wrap("animation \"$name\" sampler output") {
                readF32Accessor(json, bin, sampler.e("output"))
            }
            val (times, keyCount) = classifyTimes(rawTimes)
                ?: throw IllegalArgumentException("animation \"$name\" timeline is not monotonic")
            // 同一节点可能同时有旋转与平移通道：合并进同一条 channel
            val entry = channels.firstOrNull { it.node == node }
                ?: GltfAnimChannel(node).also { channels.add(it) }
            if (path == "rotation") {
                if (values.isEmpty() || values.size % 4 != 0) {
                    throw IllegalArgumentException("animation \"$name\" invalid rotation key count")
                }
                if (values.size / 4 != keyCount) {
                    throw IllegalArgumentException(
                        "animation \"$name\" rotation key count differs from the timeline"
                    )
                }
                entry.rotationKeys = values.copyOf()
                entry.rotationTimes = times
            } else {
                if (values.isEmpty() || values.size % 3 != 0) {
                    throw IllegalArgumentException(
                        "animation \"$name\" invalid translation key count"
                    )
                }
                if (values.size / 3 != keyCount) {
                    throw IllegalArgumentException(
                        "animation \"$name\" translation key count differs from the timeline"
                    )
                }
                entry.translationKeys = values.copyOf()
                entry.translationTimes = times
            }
        }
        return GltfAnimClip(name, channels)
    }

    /** 均匀网格判定：相邻时间差全部一致（1e-4 容差）→ Uniform(帧率)。返回 (时间轴, 键数量)。 */
    internal fun classifyTimes(times: FloatArray): Pair<Times, Int>? {
        for (i in 1 until times.size) {
            if (times[i] < times[i - 1]) return null
        }
        val count = times.size
        if (count < 2) {
            return Times.General(times.copyOf()) to count
        }
        val step = times[1] - times[0]
        var uniform = true
        for (i in 1 until count) {
            if (abs(times[i] - times[i - 1] - step) >= 1e-4f) {
                uniform = false
                break
            }
        }
        val axis = if (uniform && step > 1e-6f) {
            Times.Uniform(1f / step)
        } else {
            Times.General(times.copyOf())
        }
        return axis to count
    }

    /** 读取 accessor 的扁平 f32 数据（bufferView 字节序 + 可选 stride）。 */
    private fun readF32Data(json: JsonObject, bin: ByteArray, accessor: JsonElement?): Pair<FloatArray, Int> {
        val obj = accessor.obj() ?: throw IllegalArgumentException(
            "componentType 0 unsupported (float32 only)"
        )
        val component = obj.get("componentType").uint() ?: 0
        if (component != COMPONENT_F32) {
            throw IllegalArgumentException("componentType $component unsupported (float32 only)")
        }
        val type = obj.str("type") ?: ""
        val n = when (type) {
            "SCALAR" -> 1
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4" -> 4
            else -> throw IllegalArgumentException("type \"$type\" unsupported")
        }
        val count = obj.get("count").uint() ?: 0
        val viewIndex = obj.get("bufferView").uint()
            ?: throw IllegalArgumentException("accessor lacks bufferView")
        val view = json.arr("bufferViews")?.getOrNull(viewIndex)?.obj()
            ?: throw IllegalArgumentException("bufferView $viewIndex does not exist")
        val offset = (view.e("byteOffset").uint() ?: 0) + (obj.get("byteOffset").uint() ?: 0)
        val stride = view.e("byteStride").uint() ?: (4 * n)
        if (stride < 4 * n) {
            throw IllegalArgumentException(
                "byteStride $stride smaller than element size ${4 * n}"
            )
        }
        val end = offset + (maxOf(count, 1) - 1) * stride + 4 * n
        if (end > bin.size) {
            throw IllegalArgumentException(
                "accessor out of bounds: need $end bytes, buffer has ${bin.size} bytes"
            )
        }
        val out = FloatArray(count * n)
        for (i in 0 until count) {
            val base = offset + i * stride
            for (k in 0 until n) {
                out[i * n + k] = leF32(bin, base + k * 4)
            }
        }
        return out to n
    }

    private fun leF32(bytes: ByteArray, offset: Int): Float = Float.fromBits(
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    )

    private fun accessorAt(json: JsonObject, index: Int): JsonElement? =
        json.arr("accessors")?.getOrNull(index)

    /** 读取 accessor 的扁平 f32 数据（不分组）。 */
    private fun readF32Accessor(json: JsonObject, bin: ByteArray, index: JsonElement?): FloatArray {
        val i = index.uint() ?: throw IllegalArgumentException("missing accessor index")
        val (data, _) = try {
            readF32Data(json, bin, accessorAt(json, i))
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("accessor $i: ${error.message}")
        }
        return data
    }

    private fun readVec3Accessor(json: JsonObject, bin: ByteArray, index: JsonElement?): FloatArray {
        val i = index.uint() ?: throw IllegalArgumentException("missing accessor index")
        val (data, n) = try {
            readF32Data(json, bin, accessorAt(json, i))
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("accessor $i: ${error.message}")
        }
        if (n != 3) {
            throw IllegalArgumentException("expected VEC3, got $n components")
        }
        return data
    }

    private fun readVec2Accessor(json: JsonObject, bin: ByteArray, index: JsonElement?): FloatArray {
        val i = index.uint() ?: throw IllegalArgumentException("missing accessor index")
        val (data, n) = try {
            readF32Data(json, bin, accessorAt(json, i))
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("accessor $i: ${error.message}")
        }
        if (n != 2) {
            throw IllegalArgumentException("expected VEC2, got $n components")
        }
        return data
    }

    private fun readScalarTimes(json: JsonObject, bin: ByteArray, index: JsonElement?): FloatArray {
        val i = index.uint() ?: throw IllegalArgumentException("missing timeline accessor index")
        val (data, n) = try {
            readF32Data(json, bin, accessorAt(json, i))
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("accessor $i: ${error.message}")
        }
        if (n != 1) {
            throw IllegalArgumentException("timeline expects SCALAR, got $n components")
        }
        return data
    }

    private fun readIndexAccessor(json: JsonObject, bin: ByteArray, index: JsonElement?): IntArray {
        val i = index.uint() ?: throw IllegalArgumentException("missing index accessor")
        val accessor = accessorAt(json, i)?.obj()
            ?: throw IllegalArgumentException("index componentType 0 unsupported (u16/u32 only)")
        val component = accessor.e("componentType").uint() ?: 0
        val viewIndex = accessor.e("bufferView").uint()
            ?: throw IllegalArgumentException("index lacks bufferView")
        val view = json.arr("bufferViews")?.getOrNull(viewIndex)?.obj()
            ?: throw IllegalArgumentException("bufferView $viewIndex does not exist")
        val count = accessor.e("count").uint() ?: 0
        val width = when (component) {
            COMPONENT_U16 -> 2
            COMPONENT_U32 -> 4
            else -> throw IllegalArgumentException(
                "index componentType $component unsupported (u16/u32 only)"
            )
        }
        val offset = (view.e("byteOffset").uint() ?: 0) + (accessor.e("byteOffset").uint() ?: 0)
        if (offset + count * width > bin.size) {
            throw IllegalArgumentException("index data out of bounds")
        }
        val out = IntArray(count)
        for (k in 0 until count) {
            val base = offset + k * width
            out[k] = if (width == 2) {
                (bin[base].toInt() and 0xFF) or ((bin[base + 1].toInt() and 0xFF) shl 8)
            } else {
                (bin[base].toInt() and 0xFF) or
                    ((bin[base + 1].toInt() and 0xFF) shl 8) or
                    ((bin[base + 2].toInt() and 0xFF) shl 16) or
                    ((bin[base + 3].toInt() and 0xFF) shl 24)
            }
        }
        return out
    }
}
