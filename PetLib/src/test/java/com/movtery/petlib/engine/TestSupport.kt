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

import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/** JVM 测试用 ImageIO 解码器。 */
class ImageIODecoder : ImageDecoder {
    override fun decode(bytes: ByteArray): RgbaImage? {
        val source = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        val argb = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = argb.graphics as Graphics2D
        graphics.drawImage(source, 0, 0, null)
        graphics.dispose()
        val width = argb.width
        val height = argb.height
        val pixels = ByteArray(width * height * 4)
        val buffer = IntArray(width)
        for (y in 0 until height) {
            argb.getRGB(0, y, width, 1, buffer, 0, width)
            for (x in 0 until width) {
                val argbPixel = buffer[x]
                val base = (y * width + x) * 4
                pixels[base] = ((argbPixel shr 16) and 0xFF).toByte()
                pixels[base + 1] = ((argbPixel shr 8) and 0xFF).toByte()
                pixels[base + 2] = (argbPixel and 0xFF).toByte()
                pixels[base + 3] = ((argbPixel shr 24) and 0xFF).toByte()
            }
        }
        return RgbaImage(width, height, pixels)
    }
}

/** 安装测试解码器（每个测试套件 @Before 调用）。 */
fun installTestDecoder() {
    PetEngine.decoder = ImageIODecoder()
}

/** 合成一张纯色 PNG。 */
fun solidPng(width: Int, height: Int, rgba: IntArray): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until height) {
        for (x in 0 until width) {
            image.setRGB(x, y, (rgba[3] shl 24) or (rgba[0] shl 16) or (rgba[1] shl 8) or rgba[2])
        }
    }
    val out = ByteArrayOutputStream()
    ImageIO.write(image, "png", out)
    return out.toByteArray()
}

/** 2×2 纯色 PNG（RGBA），供道具模型内嵌纹理测试。 */
fun tinyPng(r: Int, g: Int, b: Int): ByteArray = solidPng(2, 2, intArrayOf(r, g, b, 255))

/** 把 RGBA 图像编码为 PNG 字节，供测试构造带半透明区域的皮肤。 */
fun encodePng(image: RgbaImage): ByteArray {
    val buffered = java.awt.image.BufferedImage(
        image.width, image.height, java.awt.image.BufferedImage.TYPE_INT_ARGB,
    )
    for (y in 0 until image.height) {
        for (x in 0 until image.width) {
            val base = image.index(x, y)
            val r = image.pixels[base].toInt() and 0xFF
            val g = image.pixels[base + 1].toInt() and 0xFF
            val b = image.pixels[base + 2].toInt() and 0xFF
            val a = image.pixels[base + 3].toInt() and 0xFF
            buffered.setRGB(x, y, (a shl 24) or (r shl 16) or (g shl 8) or b)
        }
    }
    val out = java.io.ByteArrayOutputStream()
    ImageIO.write(buffered, "png", out)
    return out.toByteArray()
}

/** 测试用的标准皮肤 PNG。 */
fun skinPng(): ByteArray = solidPng(64, 64, intArrayOf(255, 0, 0, 255))

/** 从类路径读取内置 GLB。 */
fun builtinGlb(name: String): ByteArray {
    val stream = TestSupport::class.java.getResourceAsStream("/com/movtery/petlib/model/$name")
        ?: error("Builtin model asset is missing: $name")
    return stream.use { it.readBytes() }
}

/** 单材质单三角形的道具 GLB：材质绑定一张内嵌 PNG 纹理。节点名 prop_root / prop_mesh。 */
fun propGlb(): ByteArray {
    val png = tinyPng(200, 40, 90)
    val json = """
        {
            "asset": {"version": "2.0"},
            "scene": 0,
            "scenes": [{"nodes": [0]}],
            "nodes": [
                {"name": "blockbench_export", "children": [1]},
                {"name": "prop_root", "children": [2]},
                {"name": "prop_mesh", "mesh": 0}
            ],
            "meshes": [{"primitives": [{"attributes": {
                "POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2},
                "indices": 3, "material": 0}]}],
            "materials": [{"name": "prop_mat", "pbrMetallicRoughness":
                {"baseColorTexture": {"index": 0}}}],
            "textures": [{"source": 0}],
            "images": [{"bufferView": 0, "mimeType": "image/png"}],
            "bufferViews": [
                {"buffer": 0, "byteOffset": 0, "byteLength": ${png.size}},
                {"buffer": 0, "byteOffset": ${png.size}, "byteLength": 36, "target": 34962},
                {"buffer": 0, "byteOffset": ${png.size + 36}, "byteLength": 36, "target": 34962},
                {"buffer": 0, "byteOffset": ${png.size + 72}, "byteLength": 24, "target": 34962},
                {"buffer": 0, "byteOffset": ${png.size + 96}, "byteLength": 12, "target": 34963}
            ],
            "accessors": [
                {"bufferView": 1, "componentType": 5126, "count": 3, "type": "VEC3", "min": [0,0,0], "max": [1,1,1]},
                {"bufferView": 2, "componentType": 5126, "count": 3, "type": "VEC3"},
                {"bufferView": 3, "componentType": 5126, "count": 3, "type": "VEC2"},
                {"bufferView": 4, "componentType": 5125, "count": 3, "type": "SCALAR"}
            ],
            "buffers": [{"byteLength": ${png.size + 108}}]
        }
    """.trimIndent().toByteArray(Charsets.UTF_8)
    val bin = ByteBuffer.allocate(png.size + 108).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(png)
        // 三顶点位置（单位方块正面三角形）
        putFloat(0f); putFloat(0f); putFloat(0f)
        putFloat(1f); putFloat(0f); putFloat(0f)
        putFloat(1f); putFloat(1f); putFloat(0f)
        // 法线
        repeat(3) { putFloat(0f); putFloat(0f); putFloat(1f) }
        // UV
        putFloat(0f); putFloat(1f)
        putFloat(1f); putFloat(1f)
        putFloat(1f); putFloat(0f)
        // 索引
        putInt(0); putInt(1); putInt(2)
    }.array()
    check(bin.size == png.size + 108)
    return packGlb(json, bin)
}

/** 打包 GLB 容器：JSON chunk（空格补齐）+ BIN chunk（零补齐）。 */
fun packGlb(json: ByteArray, bin: ByteArray): ByteArray {
    val jsonPad = (4 - json.size % 4) % 4
    val binPad = (4 - bin.size % 4) % 4
    val jsonLen = json.size + jsonPad
    val binLen = bin.size + binPad
    val out = ByteBuffer.allocate(12 + 8 + jsonLen + 8 + binLen).order(ByteOrder.LITTLE_ENDIAN)
    out.put(byteArrayOf(0x67, 0x6C, 0x54, 0x46)) // glTF
    out.putInt(2)
    out.putInt(12 + 8 + jsonLen + 8 + binLen)
    out.putInt(jsonLen)
    out.put("JSON".toByteArray(Charsets.US_ASCII))
    out.put(json)
    out.put(ByteArray(jsonPad) { ' '.code.toByte() })
    out.putInt(binLen)
    out.put("BIN\u0000".toByteArray(Charsets.US_ASCII))
    out.put(bin)
    out.put(ByteArray(binPad))
    return out.array()
}

/** 读取仓库内的 vendored .gltf（相对 PetLib 模块目录）。 */
fun vendoredClassicGltf(): ByteArray =
    File("tools/models/classic-player.gltf").readBytes()

private object TestSupport

/** 容差断言辅助：四元数/向量分量差。 */
fun assertVec3Near(expected: Vec3, actual: Vec3, eps: Float, message: String = "") {
    org.junit.Assert.assertTrue(
        "$message expected=$expected actual=$actual",
        expected.absDiffEq(actual, eps),
    )
}
