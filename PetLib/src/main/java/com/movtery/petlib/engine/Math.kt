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

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 二维向量（glam Vec2 的精简移植）。 */
data class Vec2(val x: Float, val y: Float) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    fun lerp(o: Vec2, t: Float) = Vec2(x + (o.x - x) * t, y + (o.y - y) * t)
    fun absDiffEq(o: Vec2, eps: Float) = abs(x - o.x) <= eps && abs(y - o.y) <= eps

    companion object {
        val ZERO = Vec2(0f, 0f)
        fun splat(v: Float) = Vec2(v, v)
    }
}

/** 三维向量（glam Vec3 的精简移植）。 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )
    fun length() = sqrt(dot(this))
    fun normalize(): Vec3 {
        val len = length()
        // glam 对零向量返回 NaN 分量；调用方已保证非零，此处保守归一
        return if (len > 0f) this * (1f / len) else Vec3(Float.NaN, Float.NaN, Float.NaN)
    }
    fun lerp(o: Vec3, t: Float) = this + (o - this) * t
    fun min(o: Vec3) = Vec3(minOf(x, o.x), minOf(y, o.y), minOf(z, o.z))
    fun max(o: Vec3) = Vec3(maxOf(x, o.x), maxOf(y, o.y), maxOf(z, o.z))
    fun absDiffEq(o: Vec3, eps: Float) =
        abs(x - o.x) <= eps && abs(y - o.y) <= eps && abs(z - o.z) <= eps

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val Y = Vec3(0f, 1f, 0f)
        fun splat(v: Float) = Vec3(v, v, v)
    }
}

/** 四维向量，仅用于 Mat4 的列构造。 */
data class Vec4(val x: Float, val y: Float, val z: Float, val w: Float)

/**
 * 四元数（x, y, z, w，glam Quat 的精简移植）。
 */
data class Quat(val x: Float, val y: Float, val z: Float, val w: Float) {
    operator fun times(o: Quat): Quat {
        // Hamilton 积，与 glam 一致
        val (ax, ay, az, aw) = this
        val (bx, by, bz, bw) = o
        return Quat(
            aw * bx + ax * bw + ay * bz - az * by,
            aw * by + ay * bw + az * bx - ax * bz,
            aw * bz + az * bw + ax * by - ay * bx,
            aw * bw - ax * bx - ay * by - az * bz,
        )
    }

    /** 旋转向量（glam Quat * Vec3）：v' = v + w·t + q轴 × t，t = 2·q轴 × v。 */
    fun mulVec3(v: Vec3): Vec3 {
        val tx = 2f * (y * v.z - z * v.y)
        val ty = 2f * (z * v.x - x * v.z)
        val tz = 2f * (x * v.y - y * v.x)
        return Vec3(
            v.x + w * tx + (y * tz - z * ty),
            v.y + w * ty + (z * tx - x * tz),
            v.z + w * tz + (x * ty - y * tx),
        )
    }

    fun dot(o: Quat) = x * o.x + y * o.y + z * o.z + w * o.w

    fun length() = sqrt(dot(this))

    /** glam Quat::inverse：共轭除以模平方。 */
    fun inverse(): Quat {
        val n = dot(this)
        return if (n > 0f) Quat(-x / n, -y / n, -z / n, w / n) else IDENTITY
    }

    fun normalize(): Quat {
        val len = sqrt(dot(this))
        return if (len > 0f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    /** glam Quat::slerp：负点积翻转，近平行走 lerp 回退。 */
    fun slerp(o: Quat, t: Float): Quat {
        val (s, e) = if (dot(o) < 0f) Quat(-x, -y, -z, -w) to o else this to o
        val d = s.dot(e)
        val (ws, we) = if (d > 0.9995f) {
            (1f - t) to t
        } else {
            val angle = acos(d.coerceIn(-1f, 1f))
            val theta = angle * t
            (sin(angle - theta) / sin(angle)) to (sin(theta) / sin(angle))
        }
        return Quat(
            s.x * ws + e.x * we,
            s.y * ws + e.y * we,
            s.z * ws + e.z * we,
            s.w * ws + e.w * we,
        ).normalize()
    }

    fun absDiffEq(o: Quat, eps: Float) =
        abs(x - o.x) <= eps && abs(y - o.y) <= eps && abs(z - o.z) <= eps && abs(w - o.w) <= eps

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)
        fun fromXYZW(x: Float, y: Float, z: Float, w: Float) = Quat(x, y, z, w)

        fun fromRotationX(angle: Float): Quat {
            val h = angle * 0.5f
            return Quat(sin(h), 0f, 0f, kotlin.math.cos(h))
        }

        fun fromRotationY(angle: Float): Quat {
            val h = angle * 0.5f
            return Quat(0f, sin(h), 0f, kotlin.math.cos(h))
        }

        fun fromRotationZ(angle: Float): Quat {
            val h = angle * 0.5f
            return Quat(0f, 0f, sin(h), kotlin.math.cos(h))
        }

        /** glam EulerRot::XYZ：内旋序，构造为 Rx·Ry·Rz。 */
        fun fromEulerXYZ(x: Float, y: Float, z: Float) =
            fromRotationX(x) * fromRotationY(y) * fromRotationZ(z)
    }
}

/**
 * 列主序 4×4 矩阵（glam Mat4 的精简移植）。
 * 存储顺序与 glam to_cols_array 一致：前 4 个元素为第 0 列。
 */
data class Mat4(private val c: FloatArray) {
    val xAxis get() = Vec3(c[0], c[1], c[2])
    val yAxis get() = Vec3(c[4], c[5], c[6])
    val zAxis get() = Vec3(c[8], c[9], c[10])

    operator fun times(o: Mat4) = Mat4(FloatArray(16) { i ->
        val col = i / 4
        val row = i % 4
        c[row] * o.c[col * 4] + c[4 + row] * o.c[col * 4 + 1] +
            c[8 + row] * o.c[col * 4 + 2] + c[12 + row] * o.c[col * 4 + 3]
    })

    fun transformPoint3(v: Vec3): Vec3 = Vec3(
        c[0] * v.x + c[4] * v.y + c[8] * v.z + c[12],
        c[1] * v.x + c[5] * v.y + c[9] * v.z + c[13],
        c[2] * v.x + c[6] * v.y + c[10] * v.z + c[14],
    )

    fun transformVector3(v: Vec3): Vec3 = Vec3(
        c[0] * v.x + c[4] * v.y + c[8] * v.z,
        c[1] * v.x + c[5] * v.y + c[9] * v.z,
        c[2] * v.x + c[6] * v.y + c[10] * v.z,
    )

    fun toColsArray(): FloatArray = c.copyOf()

    fun inverse(): Mat4 {
        val (a00, a01, a02, a03) = floatArrayOf(c[0], c[1], c[2], c[3])
        val (a10, a11, a12, a13) = floatArrayOf(c[4], c[5], c[6], c[7])
        val (a20, a21, a22, a23) = floatArrayOf(c[8], c[9], c[10], c[11])
        val (a30, a31, a32, a33) = floatArrayOf(c[12], c[13], c[14], c[15])

        val b00 = a00 * a11 - a01 * a10
        val b01 = a00 * a12 - a02 * a10
        val b02 = a00 * a13 - a03 * a10
        val b03 = a01 * a12 - a02 * a11
        val b04 = a01 * a13 - a03 * a11
        val b05 = a02 * a13 - a03 * a12
        val b06 = a20 * a31 - a21 * a30
        val b07 = a20 * a32 - a22 * a30
        val b08 = a20 * a33 - a23 * a30
        val b09 = a21 * a32 - a22 * a31
        val b10 = a21 * a33 - a23 * a31
        val b11 = a22 * a33 - a23 * a32

        val inv = FloatArray(16)
        inv[0] = a11 * b11 - a12 * b10 + a13 * b09
        inv[1] = a02 * b10 - a01 * b11 - a03 * b09
        inv[2] = a31 * b05 - a32 * b04 + a33 * b03
        inv[3] = a22 * b04 - a21 * b05 - a23 * b03
        inv[4] = a12 * b08 - a10 * b11 - a13 * b07
        inv[5] = a00 * b11 - a02 * b08 + a03 * b07
        inv[6] = a32 * b02 - a30 * b05 - a33 * b01
        inv[7] = a20 * b05 - a22 * b02 + a23 * b01
        inv[8] = a10 * b10 - a11 * b08 + a13 * b06
        inv[9] = a01 * b08 - a00 * b10 - a03 * b06
        inv[10] = a30 * b04 - a31 * b02 + a33 * b00
        inv[11] = a21 * b02 - a20 * b04 - a23 * b00
        inv[12] = a11 * b07 - a10 * b09 - a12 * b06
        inv[13] = a00 * b09 - a01 * b07 + a02 * b06
        inv[14] = a31 * b01 - a30 * b03 - a32 * b00
        inv[15] = a20 * b03 - a21 * b01 + a22 * b00

        val det = a00 * inv[0] + a01 * inv[4] + a02 * inv[8] + a03 * inv[12]
        if (det == 0f) return Mat4(FloatArray(16))
        val r = 1f / det
        for (i in 0 until 16) inv[i] *= r
        return Mat4(inv)
    }

    override fun equals(other: Any?): Boolean =
        other is Mat4 && c.contentEquals(other.c)

    override fun hashCode(): Int = c.contentHashCode()

    companion object {
        val IDENTITY = Mat4(floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f,
        ))

        fun fromTranslation(v: Vec3) = Mat4(floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            v.x, v.y, v.z, 1f,
        ))

        fun fromScale(v: Vec3) = Mat4(floatArrayOf(
            v.x, 0f, 0f, 0f,
            0f, v.y, 0f, 0f,
            0f, 0f, v.z, 0f,
            0f, 0f, 0f, 1f,
        ))

        fun fromRotationY(angle: Float) = Mat4.fromQuat(Quat.fromRotationY(angle))
        fun fromRotationZ(angle: Float) = Mat4.fromQuat(Quat.fromRotationZ(angle))

        fun fromQuat(q: Quat): Mat4 {
            val (x, y, z, w) = listOf(q.x, q.y, q.z, q.w)
            val x2 = x + x
            val y2 = y + y
            val z2 = z + z
            val xx = x * x2
            val xy = x * y2
            val xz = x * z2
            val yy = y * y2
            val yz = y * z2
            val zz = z * z2
            val wx = w * x2
            val wy = w * y2
            val wz = w * z2
            return Mat4(floatArrayOf(
                1f - (yy + zz), xy + wz, xz - wy, 0f,
                xy - wz, 1f - (xx + zz), yz + wx, 0f,
                xz + wy, yz - wx, 1f - (xx + yy), 0f,
                0f, 0f, 0f, 1f,
            ))
        }

        /** 按列构造（glam Mat4::from_cols）。 */
        fun fromCols(x: Vec4, y: Vec4, z: Vec4, w: Vec4) = Mat4(floatArrayOf(
            x.x, x.y, x.z, x.w,
            y.x, y.y, y.z, y.w,
            z.x, z.y, z.z, z.w,
            w.x, w.y, w.z, w.w,
        ))
    }
}

/**
 * Rust `f32 % f32`（fmod）与 Kotlin 浮点 `%` 语义一致（JVM `frem`：商向零截断，余数同被除数符号），
 * 直接使用 `%` 即可，无需辅助函数。
 */

/** Rust `f64::round`：0.5 远离零取整。Kotlin `round` 是向 +∞，负数半点行为不同。 */
fun roundHalfAway(v: Float): Float = roundHalfAway(v.toDouble()).toFloat()

/** Rust `f64::round`（远离零）的 Double 版。 */
fun roundHalfAway(v: Double): Long {
    val f = kotlin.math.floor(v)
    val diff = v - f
    return when {
        diff < 0.5 -> f.toLong()
        diff > 0.5 -> f.toLong() + 1L
        // 恰为半点：按符号远离零
        f >= 0.0 -> f.toLong() + 1L
        else -> f.toLong()
    }
}

/** Rust `as u32`：负数与 NaN 饱和为 0，超上限取 Int.MAX。 */
fun floatToUInt(v: Float): Int = when {
    v.isNaN() || v < 0f -> 0
    else -> v.toInt()
}

/** 四元数 slerp 直写到数组槽：与 [Quat.slerp] 同规则（负点积翻转、
 * 近平行回退），两个数组槽之间零分配。 */
fun slerpInto(out: FloatArray, outOffset: Int, incoming: FloatArray, inOffset: Int, t: Float) {
    var ax = out[outOffset]
    var ay = out[outOffset + 1]
    var az = out[outOffset + 2]
    var aw = out[outOffset + 3]
    val bx = incoming[inOffset]
    val by = incoming[inOffset + 1]
    val bz = incoming[inOffset + 2]
    val bw = incoming[inOffset + 3]
    var dot = ax * bx + ay * by + az * bz + aw * bw
    if (dot < 0f) {
        ax = -ax
        ay = -ay
        az = -az
        aw = -aw
        dot = -dot
    }
    val (wa, wb) = if (dot > 0.9995f) (1f - t) to t else {
        val angle = acos(dot.coerceIn(-1f, 1f))
        val theta = angle * t
        (sin(angle - theta) / sin(angle)) to (sin(theta) / sin(angle))
    }
    val x = ax * wa + bx * wb
    val y = ay * wa + by * wb
    val z = az * wa + bz * wb
    val w = aw * wa + bw * wb
    val len = sqrt(x * x + y * y + z * z + w * w)
    out[outOffset] = x / len
    out[outOffset + 1] = y / len
    out[outOffset + 2] = z / len
    out[outOffset + 3] = w / len
}

/** 欧拉角（弧度，XYZ 序）转四元数直写到数组槽，零分配。
 * 与 [Quat.fromEulerXYZ] 数值一致。 */
fun rotationInto(x: Float, y: Float, z: Float, out: FloatArray, offset: Int) {
    val sx = sin(x * 0.5f)
    val cx = cos(x * 0.5f)
    val sy = sin(y * 0.5f)
    val cy = cos(y * 0.5f)
    val sz = sin(z * 0.5f)
    val cz = cos(z * 0.5f)
    // (Rx · Ry) · Rz
    val ax2 = sx * cy
    val ay2 = cx * sy
    val az2 = sx * sy
    val aw2 = cx * cy
    out[offset] = ax2 * cz + ay2 * sz
    out[offset + 1] = ay2 * cz - ax2 * sz
    out[offset + 2] = aw2 * sz + az2 * cz
    out[offset + 3] = aw2 * cz - az2 * sz
}

private const val PI_F32 = kotlin.math.PI.toFloat()

/** Rust `f32::to_radians`：self * (π/180)，f32 常量域。 */
fun Float.toRadiansF(): Float = this * (PI_F32 / 180f)

/** Rust `f32::to_degrees`：self * (180/π)，f32 常量域。 */
fun Float.toDegreesF(): Float = this * (180f / PI_F32)

/** Rust `f32::exp` 对齐：双精度 exp 后舍入到 f32（测试断言均为容差制）。 */
fun expf(x: Float): Float = Math.exp(x.toDouble()).toFloat()
