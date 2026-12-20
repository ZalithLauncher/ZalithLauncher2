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

import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** 常驻并行池：跨帧复用线程，免去逐帧创建销毁的开销。
 * 提交一批互不依赖的任务并等待全部完成；调用线程同样领取任务执行。 */
internal object RasterPool {
    private var executor: ExecutorService? = null
    private var executorWorkers = 0

    /** 任务 panic 时重新抛出（对齐旧 join 语义）。 */
    fun runJobs(jobs: List<Runnable>, workers: Int) {
        if (jobs.isEmpty()) return
        if (workers <= 0 || jobs.size == 1) {
            for (job in jobs) job.run()
            return
        }
        var pool = executor
        if (pool == null || executorWorkers != workers) {
            executor?.shutdownNow()
            pool = Executors.newFixedThreadPool(workers) { runnable ->
                Thread(runnable, "PetLibRaster").apply { isDaemon = true }
            }
            executor = pool
            executorWorkers = workers
        }
        val futures = ArrayList<Future<*>>(jobs.size - 1)
        for (i in 1 until jobs.size) {
            futures.add(pool.submit(jobs[i]))
        }
        jobs[0].run()
        for (future in futures) {
            try {
                future.get()
            } catch (error: Exception) {
                val cause = error.cause ?: error
                throw cause as? RuntimeException ?: RuntimeException(cause)
            }
        }
    }
}

/** 测试覆盖：强制光栅线程数（0 = 自动）。 */
internal var rasterThreadOverride: Int = 0

/** 光栅线程数：小帧不值得分片开销；条带轮转下最慢的核心决定整帧
 * 尾延迟，大小核异构设备只用大核，避免小核拖尾。 */
internal fun rasterThreads(width: Int, height: Int): Int {
    rasterThreadOverride.takeIf { it != 0 }?.let { return it }
    if (width * height < 64 * 1024) {
        return 1
    }
    val available = minOf(Runtime.getRuntime().availableProcessors(), 8)
    return bigCores()?.takeIf { it >= 2 }?.coerceAtMost(available) ?: available
}

/** 大核探测：优先读内核归一化算力 cpu_capacity，缺失时按核心最高
 * 频率之比估计（≥ 最快核心 75% 视为大核）；都读不到返回 null，
 * 按全部核心处理。 */
private fun bigCores(): Int? {
    val capacities = ArrayList<Float>()
    val freqs = ArrayList<Int>()
    for (cpu in 0 until 16) {
        readFileOrNull("/sys/devices/system/cpu/cpu$cpu/cpu_capacity")?.let {
            it.toFloatOrNull()?.let(capacities::add)
        }
        readFileOrNull("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq")?.let {
            it.trim().toIntOrNull()?.let(freqs::add)
        }
    }
    if (capacities.size >= 4) {
        val max = capacities.max()
        return capacities.count { it >= max * 0.75f }
    }
    if (freqs.size >= 4) {
        val max = freqs.max()
        return freqs.count { it * 4L >= max * 3L }
    }
    return null
}

private fun readFileOrNull(path: String): String? =
    try {
        File(path).readText()
    } catch (_: Exception) {
        null
    }

/** 定点（256/像素）盒式滤波权重表：每个目标像素的源覆盖恰好铺满一次。 */
internal class Weights(val start: Int, val factors: IntArray)

internal class Resample(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val columns: List<Weights>,
    val rows: List<Weights>,
)

internal fun boxFilter(src: Int, dst: Int): List<Weights> {
    val out = ArrayList<Weights>(dst)
    for (i in 0 until dst) {
        val left = i.toLong() * src * 256 / dst
        val right = (i.toLong() + 1) * src * 256 / dst
        val start = (left / 256).toInt()
        val end = ((right + 255) / 256).toInt()
        val factors = IntArray(end - start) { k ->
            val j = start + k
            (minOf((j.toLong() + 1) * 256, right) - maxOf(j.toLong() * 256, left)).toInt()
        }
        out.add(Weights(start, factors))
    }
    return out
}

/** 与条带无关的三角形数据只准备一次；条带只重复与自身起点有关的初始化。 */
internal class PreparedTri private constructor(
    val p: Array<Vec3>,
    val shade: Float,
    val tex: Int,
    val instance: Int,
    val unlit: Boolean,
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int,
    val invArea: Float,
    val ax: Float,
    val ay: Float,
    val cx: Float,
    val cy: Float,
    val za: Float,
    val zc: Float,
    val iw1: Float,
    val iwa: Float,
    val iwc: Float,
    val uw1: Vec2,
    val tuwA: Vec2,
    val tuwC: Vec2,
    val edges: Array<LongArray>,
    val steps: LongArray,
) {
    companion object {
        fun create(tri: Tri, width: Int, height: Int): PreparedTri? {
            val p = tri.p
            val w = tri.w
            val uv = tri.uv
            val area = edge(p[0], p[1], p[2])
            if (abs(area) < 0.0001f) return null
            val minX = floor(minOf(minOf(p[0].x, p[1].x), p[2].x)).coerceAtLeast(0f).toInt()
            val maxX = floatToUInt(
                ceil(maxOf(maxOf(p[0].x, p[1].x), p[2].x)).coerceAtMost(width.toFloat())
            )
            val minY = floor(minOf(minOf(p[0].y, p[1].y), p[2].y)).coerceAtLeast(0f).toInt()
            val maxY = floatToUInt(
                ceil(maxOf(maxOf(p[0].y, p[1].y), p[2].y)).coerceAtMost(height.toFloat())
            )
            if (minX >= maxX || minY >= maxY) return null
            val invArea = 1f / area
            val ax = -(p[2].y - p[1].y) * invArea
            val ay = (p[2].x - p[1].x) * invArea
            val cx = -(p[1].y - p[0].y) * invArea
            val cy = (p[1].x - p[0].x) * invArea
            val za = p[0].z - p[1].z
            val zc = p[2].z - p[1].z
            // 透视校正插值 (u/w, v/w, 1/w)；仿射路径退化为直通。
            val persp = w[0] != 0f
            val (iw0, iw1, iw2) = if (persp) Triple(1f / w[0], 1f / w[1], 1f / w[2]) else Triple(1f, 1f, 1f)
            val iwa = iw0 - iw1
            val iwc = iw2 - iw1
            val uw1 = Vec2(uv[1].x * iw1, uv[1].y * iw1)
            val tuwA = Vec2(uv[0].x * iw0 - uw1.x, uv[0].y * iw0 - uw1.y)
            val tuwC = Vec2(uv[2].x * iw2 - uw1.x, uv[2].y * iw2 - uw1.y)
            // 定点、半开覆盖：共享边恰有一个归属者，外层斜边不重复混合。
            val points = Array(p.size) {
                roundHalfAway(p[it].x.toDouble() * 256.0) to
                    roundHalfAway(p[it].y.toDouble() * 256.0)
            }
            val edges = Array(3) { k ->
                val (i, j) = if (area > 0f) k to ((k + 1) % 3) else ((k + 1) % 3) to k
                val (sx, sy) = points[i]
                val (ex, ey) = points[j]
                val dx = ex - sx
                val dy = ey - sy
                val bias = if (dy < 0 || (dy == 0L && dx > 0)) 0L else -1L
                longArrayOf(
                    dx,
                    dy,
                    dx * (minY * 256L + 128 - sy) - dy * (minX * 256L + 128 - sx) + bias,
                )
            }
            val steps = LongArray(3) { k -> edges[k][1] * 256 }
            return PreparedTri(
                p, tri.shade, tri.tex, tri.instance, tri.unlit,
                minX, maxX, minY, maxY,
                invArea, ax, ay, cx, cy, za, zc,
                iw1, iwa, iwc, uw1, tuwA, tuwC,
                edges, steps,
            )
        }
    }
}

/** 一段行区间的光栅化上下文：颜色/深度/拾取缓冲由提交方划分互不重叠。 */
internal class Band(
    val pixels: ByteArray,
    val depth: FloatArray,
    val instances: IntArray?,
    val width: Int,
    val startRow: Int,
    val endRow: Int,
    /** 区间内的写入包围盒 */
    val bounds: IntArray,
    /** 半透明片段不写深度 */
    val writeDepth: Boolean,
)

internal fun mergeBounds(a: IntArray, b: IntArray): IntArray = intArrayOf(
    minOf(a[0], b[0]),
    minOf(a[1], b[1]),
    maxOf(a[2], b[2]),
    maxOf(a[3], b[3]),
)

/** 光栅化一个已准备的三角形。 */
internal fun triangle(
    band: Band,
    prepared: PreparedTri,
    tex: Texture,
    lut: Array<ByteArray>,
) {
    val p = prepared.p
    val minx = prepared.minX
    val maxx = prepared.maxX
    val miny = maxOf(prepared.minY, band.startRow)
    val maxy = minOf(prepared.maxY, band.endRow)
    if (minx >= maxx || miny >= maxy) return
    // 保留原实现的条带起点浮点初始化，避免改变插值舍入。
    val origin = Vec3(minx + 0.5f, miny + 0.5f, 0f)
    val a0 = edge(p[1], p[2], origin) * prepared.invArea
    val c0 = edge(p[0], p[1], origin) * prepared.invArea
    val texW = tex.width
    val texH = tex.height
    val edges = prepared.edges
    val steps = prepared.steps
    val ax = prepared.ax
    val ay = prepared.ay
    val cx = prepared.cx
    val cy = prepared.cy
    val za = prepared.za
    val zc = prepared.zc
    val iw1 = prepared.iw1
    val iwa = prepared.iwa
    val iwc = prepared.iwc
    val uw1 = prepared.uw1
    val tuwA = prepared.tuwA
    val tuwC = prepared.tuwC
    val instance = prepared.instance
    val pixels = band.pixels
    val depth = band.depth
    val instances = band.instances
    for (y in miny until maxy) {
        val row = y * band.width
        val stepY = (y - prepared.minY).toLong() * 256
        var coverage0 = edges[0][2] + edges[0][0] * stepY
        var coverage1 = edges[1][2] + edges[1][0] * stepY
        var coverage2 = edges[2][2] + edges[2][0] * stepY
        val rowA = a0 + (y - miny) * ay
        val rowC = c0 + (y - miny) * cy
        // 行级写入区间，行末并回包围盒，免逐像素四次 min/max
        var wrote = false
        var rowLo = 0
        var rowHi = 0
        for (i in 0 until (maxx - minx)) {
            val covered = coverage0 >= 0 && coverage1 >= 0 && coverage2 >= 0
            coverage0 -= steps[0]
            coverage1 -= steps[1]
            coverage2 -= steps[2]
            if (!covered) continue
            val a = rowA + i * ax
            val c = rowC + i * cx
            val z = p[1].z + za * a + zc * c
            val depthIndex = row + minx + i
            if (z >= depth[depthIndex]) continue
            val invIw = 1f / (iw1 + iwa * a + iwc * c)
            val tx = (uw1.x + tuwA.x * a + tuwC.x * c) * invIw
            val ty = (uw1.y + tuwA.y * a + tuwC.y * c) * invIw
            // Rust 的 as u32 饱和语义：负数与 NaN 归 0
            val xx = floatToUInt(tx).coerceAtMost(texW - 1)
            val yy = floatToUInt(ty).coerceAtMost(texH - 1)
            val base = (yy * texW + xx) * 4
            val baseA = tex.pixels[base + 3].toInt() and 0xFF
            if (baseA < 16) continue
            val pixelIndex = (depthIndex) * 4
            if (prepared.unlit) {
                if (baseA == 255) {
                    pixels[pixelIndex] = tex.pixels[base]
                    pixels[pixelIndex + 1] = tex.pixels[base + 1]
                    pixels[pixelIndex + 2] = tex.pixels[base + 2]
                    pixels[pixelIndex + 3] = 255.toByte()
                } else {
                    blendPixel(pixels, pixelIndex, base, tex.pixels, baseA)
                }
            } else {
                val r = lut[0][tex.pixels[base].toInt() and 0xFF].toInt() and 0xFF
                val g = lut[1][tex.pixels[base + 1].toInt() and 0xFF].toInt() and 0xFF
                val b = lut[2][tex.pixels[base + 2].toInt() and 0xFF].toInt() and 0xFF
                if (baseA == 255) {
                    pixels[pixelIndex] = r.toByte()
                    pixels[pixelIndex + 1] = g.toByte()
                    pixels[pixelIndex + 2] = b.toByte()
                    pixels[pixelIndex + 3] = 255.toByte()
                } else {
                    blendPixelChannels(pixels, pixelIndex, r, g, b, baseA)
                }
            }
            if (band.writeDepth) {
                depth[depthIndex] = z
            }
            instances?.set(depthIndex, instance)
            if (!wrote) {
                rowLo = i
                wrote = true
            }
            rowHi = i
        }
        if (wrote) {
            band.bounds[0] = minOf(band.bounds[0], minx + rowLo)
            band.bounds[1] = minOf(band.bounds[1], y)
            band.bounds[2] = maxOf(band.bounds[2], minx + rowHi + 1)
            band.bounds[3] = maxOf(band.bounds[3], y + 1)
        }
    }
}

/** 预乘 alpha 混合：颜色直接取自纹理像素。 */
private fun blendPixel(pixels: ByteArray, out: Int, src: Int, tex: ByteArray, alpha: Int) {
    val inv = 255 - alpha
    for (ch in 0 until 3) {
        val color = tex[src + ch].toInt() and 0xFF
        val dst = pixels[out + ch].toInt() and 0xFF
        pixels[out + ch] = ((color * alpha + dst * inv + 127) / 255).toByte()
    }
    val dstA = pixels[out + 3].toInt() and 0xFF
    pixels[out + 3] = ((alpha + (dstA * inv + 127) / 255)).toByte()
}

/** 预乘 alpha 混合：颜色为 LUT 调制后的分量。 */
private fun blendPixelChannels(pixels: ByteArray, out: Int, r: Int, g: Int, b: Int, alpha: Int) {
    val inv = 255 - alpha
    val dstR = pixels[out].toInt() and 0xFF
    val dstG = pixels[out + 1].toInt() and 0xFF
    val dstB = pixels[out + 2].toInt() and 0xFF
    pixels[out] = ((r * alpha + dstR * inv + 127) / 255).toByte()
    pixels[out + 1] = ((g * alpha + dstG * inv + 127) / 255).toByte()
    pixels[out + 2] = ((b * alpha + dstB * inv + 127) / 255).toByte()
    val dstA = pixels[out + 3].toInt() and 0xFF
    pixels[out + 3] = ((alpha + (dstA * inv + 127) / 255)).toByte()
}

/** 帧缓冲：预乘 RGBA 像素、深度、逐像素实例 id 与跨帧复用的三角形缓冲。 */
internal class Frame internal constructor(
    val width: Int,
    val height: Int,
    withInstances: Boolean,
) {
    /** 预乘 RGBA。 */
    val pixels: ByteArray = ByteArray(width * height * 4)
    internal val depth: FloatArray = FloatArray(width * height) { Float.POSITIVE_INFINITY }
    /** 每像素实例 id（拾取用；0 = 空） */
    internal val instances: IntArray = if (withInstances) IntArray(width * height) else IntArray(0)
    internal var bounds: IntArray = intArrayOf(0, 0, 0, 0)
    private var resample: Resample? = null

    /** 跨帧复用的组装缓冲与纹理表。 */
    private val tris = ArrayList<Tri>()
    private val scratch = CollectScratch()
    private val table = ArrayList<Texture>()
    private val prepared = ArrayList<PreparedTri>()
    private val bandTris = ArrayList<ArrayList<Int>>()

    /** 测试探针：当前缓冲内的三角形数量（累积检测）。 */
    internal fun triCount(): Int = tris.size

    /** 组装场景并绘制一帧。 */
    internal fun drawScene(
        skeleton: Skeleton,
        scene: SceneParams,
        light: Lighting,
        cameraDistance: Float,
        cameraTargetYOffset: Float,
    ) {
        tris.clear()
        table.clear()
        collectTris(
            skeleton, scene, light, width, height,
            cameraDistance, cameraTargetYOffset, scratch, table, tris,
        )
        draw(tris, table, light, pick = false, clear = true)
    }

    /** 在已绘制的人物上叠加 NameTag，不清空颜色、深度或上一帧清理范围。 */
    internal fun drawNameTag(
        skeleton: Skeleton,
        texture: Texture,
        outerLayer: Boolean,
        light: Lighting,
        cameraDistance: Float,
        cameraTargetYOffset: Float,
    ) {
        val view = legacyBasisWithCamera(
            Vec2(width.toFloat(), height.toFloat()),
            cameraDistance, cameraTargetYOffset,
        )
        val localTable = ArrayList<Texture>(1)
        val localTris = ArrayList<Tri>(2)
        nameTagCollect(skeleton, texture, outerLayer, view, localTable, localTris)
        draw(localTris, localTable, light, pick = false, clear = false)
    }

    /** 多模型共用入口（场景路径）：tris 已含全部实例、table 为共享纹理表，
     * `pick` 时把胜利像素的实例 id 写入拾取缓冲。 */
    internal fun drawCollected(
        tris: List<Tri>,
        table: List<Texture>,
        light: Lighting,
        pick: Boolean,
    ) {
        draw(tris, table, light, pick, true)
    }

    private fun draw(
        tris: List<Tri>,
        textures: List<Texture>,
        light: Lighting,
        pick: Boolean,
        clear: Boolean,
    ) {
        val empty = intArrayOf(width, height, 0, 0)
        if (clear) {
            // 只清上一帧写入过的矩形：每帧写入都落在当帧 bounds 内，
            // 逐帧接力清除即覆盖全部历史写入，区域外像素从未被触碰、保持为零。
            val left = bounds[0].coerceIn(0, width)
            val right = bounds[2].coerceIn(0, width)
            val top = bounds[1].coerceIn(0, height)
            val bottom = bounds[3].coerceIn(0, height)
            if (left < right && top < bottom) {
                for (y in top until bottom) {
                    val row = y * width
                    pixels.fill(0, (row + left) * 4, (row + right) * 4)
                    depth.fill(Float.POSITIVE_INFINITY, row + left, row + right)
                    if (instances.isNotEmpty()) {
                        instances.fill(0, row + left, row + right)
                    }
                }
            }
            this.bounds = empty
        }

        prepared.clear()
        for (tri in tris) {
            PreparedTri.create(tri, width, height)?.let { prepared.add(it) }
        }
        val opaque = ArrayList<PreparedTri>(prepared.size)
        val translucent = ArrayList<PreparedTri>()
        for (tri in prepared) {
            if (textures[tri.tex].hasTranslucency) translucent.add(tri) else opaque.add(tri)
        }
        translucent.sortWith { a, b ->
            val za = (a.p[0].z + a.p[1].z + a.p[2].z) / 3f
            val zb = (b.p[0].z + b.p[1].z + b.p[2].z) / 3f
            zb.compareTo(za)
        }
        rasterPass(opaque, textures, light, pick, writeDepth = true)
        rasterPass(translucent, textures, light, pick, writeDepth = false)
    }

    private fun rasterPass(
        pass: List<PreparedTri>,
        textures: List<Texture>,
        light: Lighting,
        pick: Boolean,
        writeDepth: Boolean,
    ) {
        if (pass.isEmpty()) return
        val empty = intArrayOf(width, height, 0, 0)
        val threads = rasterThreads(width, height)
        if (threads <= 1) {
            val band = Band(pixels, depth, if (pick) instances else null, width, 0, height, empty, writeDepth)
            for (tri in pass) {
                triangle(band, tri, textures[tri.tex], light.lut(tri.shade))
            }
            bounds = mergeBounds(bounds, band.bounds)
            return
        }

        val rowsPerBand = divCeil(height, threads * 4)
        val bandCount = divCeil(height, rowsPerBand)
        while (bandTris.size < bandCount) {
            bandTris.add(ArrayList())
        }
        for (indices in bandTris) {
            indices.clear()
        }
        // 按趟序向相交条带写入索引，保持同一像素上的三角形绘制顺序。
        for ((index, tri) in pass.withIndex()) {
            val firstBand = tri.minY / rowsPerBand
            val lastBand = (tri.maxY - 1) / rowsPerBand
            for (band in firstBand..lastBand) {
                bandTris[band].add(index)
            }
        }
        val jobs = ArrayList<Runnable>()
        val jobBounds = ArrayList<IntArray>()
        for (bandIndex in 0 until bandCount) {
            val indices = bandTris[bandIndex]
            if (indices.isEmpty()) {
                continue
            }
            val startRow = bandIndex * rowsPerBand
            val endRow = minOf(startRow + rowsPerBand, height)
            val jobBound = intArrayOf(width, height, 0, 0)
            jobBounds.add(jobBound)
            jobs.add {
                runRasterJob(
                    prepared = pass,
                    indices = indices,
                    textures = textures,
                    light = light,
                    pixels = pixels,
                    depth = depth,
                    instances = if (pick) instances else null,
                    width = width,
                    height = height,
                    startRow = startRow,
                    endRow = endRow,
                    bounds = jobBound,
                    writeDepth = writeDepth
                )
            }
        }
        RasterPool.runJobs(jobs, threads - 1)
        var drawn = empty
        for (bound in jobBounds) {
            drawn = mergeBounds(drawn, bound)
        }
        bounds = mergeBounds(bounds, drawn)
    }

    /** 降采样/缩放并输出预乘 RGBA 到调用方缓冲。
     * 帧大于目标时盒式平均（预乘空间直接平均即抗锯齿），
     * 帧小于目标时最近邻放大。 */
    fun presentInto(out: ByteArray, w: Int, h: Int) {
        if (width == w && height == h) {
            // 内部即 RGBA，同尺寸直出为整幅拷贝
            pixels.copyInto(out)
        } else if (width > w && height > h) {
            val threads = rasterThreads(w, h)
            if (width == w * 2 && height == h * 2) {
                // 精确 2×2 降采样：每个源像素权重恰为 256/256，与通用权重路径
                // 等价，直接四像素求和免去逐权重乘加。
                parallelDownsample(out, w, h, threads) { y0, rows ->
                    downsampleExact2(pixels, width, out, w, y0, rows)
                }
            } else {
                if (resample?.sourceWidth != width || resample?.sourceHeight != height) {
                    resample = Resample(width, height, boxFilter(width, w), boxFilter(height, h))
                }
                val current = resample!!
                parallelDownsample(out, w, h, threads) { y0, rows ->
                    downsampleWeighted(pixels, width, current, out, w, y0, rows)
                }
            }
        } else {
            var lastSy = -1
            for (y in 0 until h) {
                val sy = y * height / h
                val dstOff = y * w * 4
                if (sy == lastSy) {
                    System.arraycopy(out, dstOff - w * 4, out, dstOff, w * 4)
                } else {
                    lastSy = sy
                    for (x in 0 until w) {
                        val sx = x * width / w
                        val src = (sy * width + sx) * 4
                        System.arraycopy(pixels, src, out, dstOff + x * 4, 4)
                    }
                }
            }
        }
    }

    /** 按行区间把降采样任务交常驻线程池并行执行；行区间互不重叠，
     * 各行结果只依赖自身行号，直接写入目标缓冲对应行段。 */
    private fun parallelDownsample(
        out: ByteArray,
        w: Int,
        h: Int,
        threads: Int,
        draw: (y0: Int, rows: Int) -> Unit,
    ) {
        if (threads <= 1) {
            draw(0, h)
            return
        }
        val rowsPerBand = divCeil(h, threads)
        val jobs = ArrayList<Runnable>()
        var start = 0
        while (start < h) {
            val y0 = start
            val rows = minOf(start + rowsPerBand, h) - start
            jobs.add { draw(y0, rows) }
            start += rows
        }
        RasterPool.runJobs(jobs, threads - 1)
    }
}

/** 并行光栅：光栅化一个条带内的全部三角形。行区间互不重叠。 */
private fun runRasterJob(
    prepared: List<PreparedTri>,
    indices: List<Int>,
    textures: List<Texture>,
    light: Lighting,
    pixels: ByteArray,
    depth: FloatArray,
    instances: IntArray?,
    width: Int,
    height: Int,
    startRow: Int,
    endRow: Int,
    bounds: IntArray,
    writeDepth: Boolean,
) {
    val band = Band(pixels, depth, instances, width, startRow, endRow, bounds, writeDepth)
    for (index in indices) {
        val tri = prepared[index]
        triangle(band, tri, textures[tri.tex], light.lut(tri.shade))
    }
}

/** 目标第 [y0, y0 + rows) 行的精确 2×2 盒式平均（直接写入目标缓冲）。 */
private fun downsampleExact2(
    pixels: ByteArray,
    srcWidth: Int,
    out: ByteArray,
    w: Int,
    y0: Int,
    rows: Int,
) {
    for (row in 0 until rows) {
        val y = y0 + row
        val srcRow = (y * 2 * srcWidth) * 4
        for (x in 0 until w) {
            val l = x * 8
            val outOff = ((y0 + row) * w + x) * 4
            for (ch in 0 until 4) {
                val sum = (pixels[srcRow + l + ch].toInt() and 0xFF) +
                    (pixels[srcRow + l + 4 + ch].toInt() and 0xFF) +
                    (pixels[srcRow + srcWidth * 4 + l + ch].toInt() and 0xFF) +
                    (pixels[srcRow + srcWidth * 4 + l + 4 + ch].toInt() and 0xFF)
                out[outOff + ch] = ((sum + 2) shr 2).toByte()
            }
        }
    }
}

/** 目标第 [y0, y0 + rows) 行的权重盒式平均（直接写入目标缓冲）。 */
private fun downsampleWeighted(
    pixels: ByteArray,
    srcWidth: Int,
    resample: Resample,
    out: ByteArray,
    w: Int,
    y0: Int,
    rows: Int,
) {
    for (row in 0 until rows) {
        val weights = resample.rows[y0 + row]
        for ((x, col) in resample.columns.withIndex()) {
            var acc0 = 0L
            var acc1 = 0L
            var acc2 = 0L
            var acc3 = 0L
            var total = 0L
            for ((dy, wy) in weights.factors.withIndex()) {
                val srcRowBase = (weights.start + dy) * srcWidth * 4 + col.start * 4
                for ((dx, wx) in col.factors.withIndex()) {
                    val weight = wx.toLong() * wy
                    total += weight
                    val src = srcRowBase + dx * 4
                    acc0 += (pixels[src].toInt() and 0xFF) * weight
                    acc1 += (pixels[src + 1].toInt() and 0xFF) * weight
                    acc2 += (pixels[src + 2].toInt() and 0xFF) * weight
                    acc3 += (pixels[src + 3].toInt() and 0xFF) * weight
                }
            }
            val outOff = ((y0 + row) * w + x) * 4
            val half = total / 2
            out[outOff] = ((acc0 + half) / total).toByte()
            out[outOff + 1] = ((acc1 + half) / total).toByte()
            out[outOff + 2] = ((acc2 + half) / total).toByte()
            out[outOff + 3] = ((acc3 + half) / total).toByte()
        }
    }
}

/** Rust `usize::div_ceil`：正整数除法向上取整。 */
internal fun divCeil(a: Int, b: Int): Int = (a + b - 1) / b
