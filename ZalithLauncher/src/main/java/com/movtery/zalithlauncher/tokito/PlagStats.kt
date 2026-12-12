/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.tokito

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.File
import kotlin.math.roundToInt

/**
 * Plag Launcher: the numbers of the side panel over the game (RAM, battery, CPU, GPU and temperature).
 *
 * What an app is allowed to read changes from phone to phone, so every number can be "unknown" and the panel then shows a dash:
 * - RAM and battery come from the system and always work.
 * - CPU is the use of the game itself (the time that its process spent on the processor, over all the cores). The use
 *   of the whole phone is not readable by apps since Android 8.
 * - GPU is read from the files of the driver (Adreno, Mali and others). Many phones do not let apps read them; then the
 *   clock of the GPU is shown when it can be read, and a dash when it cannot.
 * - Temperature is the one of the processor when the phone lets the app read it, and the one of the battery otherwise.
 */
object PlagStats {
    /** An unknown number */
    const val UNKNOWN = -1

    class Sample(
        val ramUsedMb: Int,
        val ramTotalMb: Int,
        val batteryPercent: Int,
        val charging: Boolean,
        /** Use of the game on the processor, 0 to 100 ([UNKNOWN] when it is not known yet) */
        val cpuPercent: Int,
        /** Use of the GPU, 0 to 100 ([UNKNOWN] when the phone does not tell it) */
        val gpuPercent: Int,
        /** Clock of the GPU in MHz ([UNKNOWN] when the phone does not tell it) */
        val gpuMhz: Int,
        /** Temperature in Celsius (NaN when it is not known) */
        val tempC: Float,
        /** The temperature is the one of the processor (false: the one of the battery) */
        val tempIsProcessor: Boolean
    ) {
        val ramPercent: Int
            get() = if (ramTotalMb > 0) (ramUsedMb * 100L / ramTotalMb).toInt() else UNKNOWN
    }

    /** Files where the load of the GPU is written, as a number from 0 to 100 (the first number of the text) */
    private val GPU_PERCENT_FILES = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d1/gpu_busy_percentage",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/misc/mali0/device/utilisation",
        "/sys/class/misc/mali0/device/utilization",
        "/sys/kernel/ged/hal/gpu_utilization",
        "/sys/module/ged/parameters/gpu_loading",
        "/proc/mali/utilization",
        "/sys/devices/platform/mali/utilization"
    )

    /** Files where the clock of the GPU is written (the number can be in Hz, kHz or MHz, see [toMhz]) */
    private val GPU_CLOCK_FILES = listOf(
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/kgsl/kgsl-3d0/clock_mhz",
        "/sys/kernel/gpu/gpu_clock",
        "/sys/class/misc/mali0/device/clock",
        "/sys/class/misc/mali0/device/cur_freq"
    )

    /** What the type of a thermal zone says, from the best to the worst for "the temperature of the processor" */
    private val THERMAL_TYPES = listOf("cpu", "soc", "tsens", "mtktsap", "ap", "gpu")

    private val firstNumber = Regex("-?\\d+")

    private fun File.firstIntOrNull(): Int? = runCatching {
        firstNumber.find(readText())?.value?.toInt()
    }.getOrNull()

    private fun File.firstLongOrNull(): Long? = runCatching {
        firstNumber.find(readText())?.value?.toLong()
    }.getOrNull()

    /** The clock of a driver can come in Hz, in kHz or in MHz */
    private fun toMhz(value: Long): Int = when {
        value > 10_000_000L -> (value / 1_000_000L).toInt()
        value > 10_000L -> (value / 1_000L).toInt()
        else -> value.toInt()
    }

    /**
     * Reads the numbers. It keeps what it learned between reads (the files that worked, the last time of the processor),
     * so make one per panel and call [read] from the same place every time. The reading is blocking: never call it from the main thread.
     */
    class Sampler(context: Context) {
        private val appContext = context.applicationContext
        private val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        private val ticksPerSecond = runCatching { Os.sysconf(OsConstants._SC_CLK_TCK) }.getOrDefault(100L).coerceAtLeast(1L)

        private var lastTicks = -1L
        private var lastNanos = 0L

        private var gpuPercentFile: File? = null
        private var gpuClockFile: File? = null
        private var gpuProbed = false

        private var thermalFile: File? = null
        private var thermalProbed = false

        init {
            //the first number needs two readings, so the first one is taken right now
            lastTicks = processTicks()
            lastNanos = SystemClock.elapsedRealtimeNanos()
        }

        fun read(): Sample {
            val memory = ActivityManager.MemoryInfo()
            runCatching { appContext.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory) }
            val totalMb = (memory.totalMem / (1024L * 1024L)).toInt()
            val usedMb = ((memory.totalMem - memory.availMem) / (1024L * 1024L)).toInt()

            val battery = runCatching {
                appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val percent = if (level >= 0 && scale > 0) level * 100 / scale else UNKNOWN
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val batteryTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE

            val cpu = readCpu()
            if (!gpuProbed) probeGpu()
            val gpuPercent = gpuPercentFile?.let { readGpuPercent(it) } ?: UNKNOWN
            val gpuMhz = gpuClockFile?.firstLongOrNull()?.let { toMhz(it) } ?: UNKNOWN

            if (!thermalProbed) probeThermal()
            val processorTemp = thermalFile?.firstIntOrNull()?.let { normalizeTemp(it) }
            val temp = processorTemp ?: if (batteryTenths != Int.MIN_VALUE) batteryTenths / 10f else Float.NaN

            return Sample(
                ramUsedMb = usedMb,
                ramTotalMb = totalMb,
                batteryPercent = percent,
                charging = charging,
                cpuPercent = cpu,
                gpuPercent = gpuPercent,
                gpuMhz = gpuMhz,
                tempC = temp,
                tempIsProcessor = processorTemp != null
            )
        }

        // ---------------------------------------------------------------------------------- the processor

        /** The time that the process of the game spent on the processor, in ticks (user + system) */
        private fun processTicks(): Long = runCatching {
            val text = File("/proc/self/stat").readText()
            //the name of the process is between parentheses and can have spaces: the numbers come after the last ")"
            val fields = text.substring(text.lastIndexOf(')') + 2).split(' ')
            //fields[0] is the state (field 3 of the file), so the user time (14) is fields[11] and the system time (15) is fields[12]
            fields[11].toLong() + fields[12].toLong()
        }.getOrDefault(-1L)

        private fun readCpu(): Int {
            val ticks = processTicks()
            val now = SystemClock.elapsedRealtimeNanos()
            val wallSeconds = (now - lastNanos) / 1_000_000_000.0
            //less than half a second is too short to say anything: the reading is kept for the next time
            if (ticks < 0 || lastTicks < 0 || wallSeconds < 0.4) return UNKNOWN
            val usedSeconds = (ticks - lastTicks).toDouble() / ticksPerSecond
            lastTicks = ticks
            lastNanos = now
            return (usedSeconds / wallSeconds / cores * 100.0).roundToInt().coerceIn(0, 100)
        }

        // --------------------------------------------------------------------------------------- the GPU

        /** Looks for a file of the GPU that this phone lets the app read (it only looks once) */
        private fun probeGpu() {
            gpuProbed = true
            val percentFiles = GPU_PERCENT_FILES.map { File(it) }.toMutableList()
            percentFiles += discover("/sys/devices/platform", listOf("mali"), listOf("utilization", "utilisation", "gpu_utilization"))
            gpuPercentFile = percentFiles.firstOrNull { it.isFile && it.firstIntOrNull() != null }
                ?: File("/sys/class/kgsl/kgsl-3d0/gpubusy").takeIf { it.isFile && busyOverTotal(it) != null }

            val clockFiles = GPU_CLOCK_FILES.map { File(it) }.toMutableList()
            clockFiles += discover("/sys/class/devfreq", listOf("gpu", "mali", "kgsl", "g3d"), listOf("cur_freq"))
            gpuClockFile = clockFiles.firstOrNull { it.isFile && it.firstLongOrNull() != null }
        }

        /** The files called [fileNames] inside the folders of [root] whose name has one of the [words] */
        private fun discover(root: String, words: List<String>, fileNames: List<String>): List<File> {
            val folders = runCatching { File(root).listFiles() }.getOrNull() ?: return emptyList()
            return folders
                .filter { folder -> words.any { folder.name.contains(it, ignoreCase = true) } }
                .flatMap { folder -> fileNames.map { File(folder, it) } }
        }

        /** The file "gpubusy" of Adreno has two numbers: the time that the GPU was busy and the time that passed */
        private fun busyOverTotal(file: File): Int? = runCatching {
            val numbers = firstNumber.findAll(file.readText()).map { it.value.toLong() }.toList()
            if (numbers.size >= 2 && numbers[1] > 0L) (numbers[0] * 100L / numbers[1]).toInt().coerceIn(0, 100) else null
        }.getOrNull()

        private fun readGpuPercent(file: File): Int? =
            if (file.name == "gpubusy") busyOverTotal(file) else file.firstIntOrNull()?.coerceIn(0, 100)

        // ------------------------------------------------------------------------------- the temperature

        /** Looks for the thermal zone of the processor (it only looks once; some phones do not let the app read any) */
        private fun probeThermal() {
            thermalProbed = true
            val zones = runCatching { File("/sys/class/thermal").listFiles() }.getOrNull() ?: return
            val readable = zones
                .filter { it.name.startsWith("thermal_zone") }
                .mapNotNull { zone ->
                    val type = runCatching { File(zone, "type").readText().trim().lowercase() }.getOrNull()
                    val temp = File(zone, "temp")
                    if (type != null && temp.firstIntOrNull()?.let { normalizeTemp(it) } != null) type to temp else null
                }
            for (word in THERMAL_TYPES) {
                val found = readable.firstOrNull { it.first.contains(word) }
                if (found != null) {
                    thermalFile = found.second
                    return
                }
            }
        }

        /** A thermal zone says milli-degrees (41200) or degrees (41); what is out of a believable range is ignored */
        private fun normalizeTemp(raw: Int): Float? {
            val celsius = if (raw > 1000) raw / 1000f else raw.toFloat()
            return celsius.takeIf { it in 15f..120f }
        }
    }
}
