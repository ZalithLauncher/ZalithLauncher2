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

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.movtery.zalithlauncher.game.path.getAssetsHome
import com.movtery.zalithlauncher.game.versioninfo.models.AssetIndexJson
import com.movtery.zalithlauncher.note_weaver.format.NbsCustomInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsInstrument
import com.movtery.zalithlauncher.utils.logging.Logger
import org.jackhuang.hmcl.util.versioning.GameVersionNumber
import java.io.File

/** 带版本标记的 assets 索引 */
class TaggedAssetIndex(
    /** 索引文件名（去 .json 后缀） */
    val versionId: String,
    val file: File,
    /**
     * 是否为 pre-1.6 virtual 索引，
     * 资源以原路径存储而非 objects/hash 布局
     */
    val virtual: Boolean,
    /** 资源 key，对象信息 */
    val objects: Map<String, AssetIndexJson.ObjectInfo>
)

/** 单个乐器的音源定位结果 */
class InstrumentSound(
    /**
     * 乐器 ID
     * 0-15 为 NBS 已支持的原版的音符盒乐器，从 16 开始为谱面自定义乐器
     */
    val instrument: Int,
    /** 命中的索引键 */
    val assetKey: String,
    /** 提供该音源的索引版本标记（去 .json 后缀） */
    val versionId: String,
    /** 实际音频文件 */
    val file: File
)

/** 一份谱面所需音源的收集结果 */
class SoundResolution(
    /** 解析到的乐器列表 */
    val sounds: List<InstrumentSound>,
    /** 未解析到的乐器槽位，本地不存在或未找到对应音色 */
    val missing: Set<Int> = emptySet()
)

/**
 * 音源索引库
 */
object AssetIndexBank {
    private const val TAG = "NbsAssetIndex"

    private val gson = Gson()
    private val cache = HashMap<String, TaggedAssetIndex>()
    private val soundsJsonCache = HashMap<String, Map<String, List<String>>>()

    /** 列出游戏目录下全部带标记的索引，按版本从高到低排序 */
    @Synchronized
    fun listTaggedIndexes(gameHome: String): List<TaggedAssetIndex> {
        val indexesDir = File(getAssetsHome(gameHome), "indexes")

        val files = indexesDir.listFiles { f ->
            f.isFile && f.name.endsWith(".json")
        }
        if (files == null) {
            Logger.warning(TAG, "index dir missing or unreadable: ${indexesDir.absolutePath}")
            return emptyList()
        }

        return files.mapNotNull { file ->
            val cacheKey = "${file.absolutePath}:${file.lastModified()}"
            cache[cacheKey] ?: parseIndex(file)?.also { parsed ->
                // 未缓存到该索引，解析到目标索引并缓存
                cache[cacheKey] = parsed
            }
        }.sortedWith { a, b ->
            compareVersionIds(a.versionId, b.versionId)
        }
    }

    private fun parseIndex(file: File): TaggedAssetIndex? = try {
        val index = gson.fromJson(file.readText(), AssetIndexJson::class.java) ?: return null
        TaggedAssetIndex(
            versionId = file.nameWithoutExtension,
            file = file,
            virtual = index.isVirtual,
            objects = index.objects ?: emptyMap()
        )
    } catch (e: Exception) {
        Logger.warning(TAG, "failed to parse index ${file.name}: ${e.message}")
        null
    }

    /**
     * 索引版本排序
     */
    private fun compareVersionIds(a: String, b: String): Int {
        // 现代版本为纯数字 id
        val aNum = a.toIntOrNull()
        val bNum = b.toIntOrNull()
        if (aNum != null && bNum != null) return bNum.compareTo(aNum)

        // 如果为正式版本号，使用版本号进行排名
        val aFormal = aNum != null || isFormalVersion(a)
        val bFormal = bNum != null || isFormalVersion(b)

        if (aFormal != bFormal) return if (aFormal) -1 else 1
        if (aFormal && bFormal) return -GameVersionNumber.compare(a, b)

        // 最后剩下 legacy、pre-1.6 非正式别名
        // 都一样，音色很少，简单比较一下即可
        return a.compareTo(b)
    }

    /** @return 是否为正式 MC 版本号 */
    private fun isFormalVersion(versionId: String): Boolean {
        val version = GameVersionNumber.asGameVersion(versionId)
        return version is GameVersionNumber.Release ||
            version is GameVersionNumber.LegacySnapshot ||
            version is GameVersionNumber.Old
    }

    /**
     * 为谱面所需的音源槽位收集音源，每个槽位取首个命中且文件实际存在的音源
     * @param needed 谱面已记录的原版的音符盒乐器
     * @param customInstruments 谱面已记录的自定义的乐器
     * @param pinnedVersion 是否指定解析特定 assets 索引文件（去 .json 后缀），为 null 则视为自动降级查找
     */
    fun resolve(
        needed: Collection<NbsInstrument>,
        gameHome: String,
        pinnedVersion: String? = null,
        customInstruments: Collection<NbsCustomInstrument> = emptyList()
    ): SoundResolution {
        // 查找可用索引文件
        val indexes = listTaggedIndexes(gameHome).let { all ->
            if (pinnedVersion != null) all.filter { it.versionId == pinnedVersion } else all
        }
        val assetsDir = File(getAssetsHome(gameHome))

        val pendingVanilla = needed.toMutableSet()
        val pendingCustom = customInstruments.toList().toMutableList()

//        for (custom in pendingCustom) {
//            Logger.info(
//                TAG,
//                "custom[${custom.index}] '${custom.name}' events: name=${eventNameOf(custom.name)} " +
//                    "file=${eventNameOf(custom.file)}, path candidates: ${customCandidates(custom.file)}"
//            )
//        }

        // 在资源索引中查找所有需要的音色音频文件
        val sounds = ArrayList<InstrumentSound>(pendingVanilla.size + pendingCustom.size)
        for (tagged in indexes) {
            if (pendingVanilla.isEmpty() && pendingCustom.isEmpty()) {
                // 所有需要的音色都找齐了，或者说曲子里没记录音色（不能吧？）
                break
            }

            val vanillaIterator = pendingVanilla.iterator()
            while (vanillaIterator.hasNext()) {
                val instrument = vanillaIterator.next()
                // 尝试在该索引内找到需要的原版音色音频文件
                val found = locateVanillaInIndex(instrument, tagged, assetsDir)
                if (found != null) {
//                    Logger.info(TAG, "resolved ${instrument.soundName} <- ${found.versionId} (${found.assetKey}) -> ${found.file.absolutePath}")
                    sounds.add(found)
                    vanillaIterator.remove() // 已找到时，避免后续重复找该音色
                }
            }

            val soundsJson = if (pendingCustom.isNotEmpty()) {
                // 自定义音色基本来源于原版，准备 sounds.json 是方便处理事件名类音色命名
                // NBS 官方给的谱子就是这样的，不过社区似乎很少有这类谱子（？
                soundsJsonFor(tagged, assetsDir)
            } else emptyMap()

            val customIterator = pendingCustom.iterator()
            while (customIterator.hasNext()) {
                val custom = customIterator.next()
                // 尝试在该索引内找到需要的自定义的音色音频文件
                val found = locateCustomInIndex(custom, tagged, assetsDir, soundsJson)
                if (found != null) {
//                    Logger.info(TAG, "resolved custom[${custom.index}] '${custom.name}' (${custom.file}) <- ${found.versionId} (${found.assetKey}) -> ${found.file.absolutePath}")
                    sounds.add(found)
                    customIterator.remove() // 已找到时，避免后续重复找该音色
                }
            }
        }
        for (instrument in pendingVanilla) {
            Logger.warning(TAG, "missing sound for ${instrument.soundName}")
        }
        for (custom in pendingCustom) {
            if (custom.file.isBlank()) {
                // 未声明音源文件的自定义乐器（NBS 同样无法加载），按设计静音，不计入缺失
                Logger.info(TAG, "custom[${custom.index}] '${custom.name}' has no file declared, silent by design")
            } else {
                Logger.warning(TAG, "missing sound for custom[${custom.index}] '${custom.name}' (${custom.file})")
            }
        }
        val missing = pendingVanilla.mapTo(HashSet(), NbsInstrument::id) +
            pendingCustom.filter { it.file.isNotBlank() }.map { NbsInstrument.VANILLA_COUNT + it.index }
        return SoundResolution(sounds, missing)
    }

    private fun locateVanillaInIndex(
        instrument: NbsInstrument,
        tagged: TaggedAssetIndex,
        assetsDir: File
    ): InstrumentSound? {
        val candidateKeys = if (tagged.virtual) {
            // 超牢版本是这样做的，资源文件原路径存储的，很方便用了
            instrument.assetKeys + instrument.assetKeys.map { it.removePrefix("minecraft/") }
        } else {
            instrument.assetKeys
        }
        for (key in candidateKeys) {
            // 当前索引内若找不到对应的音色，直接跳过
            // 看后续的降级查找策略，或者干脆就无声
            val info = tagged.objects[key] ?: continue
            val file = locateObject(tagged, assetsDir, key, info) ?: continue
            return InstrumentSound(instrument.id, key, tagged.versionId, file)
        }
        return null
    }

    private fun locateCustomInIndex(
        custom: NbsCustomInstrument,
        tagged: TaggedAssetIndex,
        assetsDir: File,
        soundsJson: Map<String, List<String>>
    ): InstrumentSound? {
        val candidates = ArrayList<String>()

        // 是否为事件名？
        // 官方给的谱子里面用的就是原版的事件名称，这里尝试解析一下
        listOfNotNull(
            eventNameOf(custom.name),
            eventNameOf(custom.file)
        ).distinct().takeIf { it.isNotEmpty() }?.forEach { event ->
            for (name in soundsJson[event].orEmpty()) {
                // sounds.json 内已找到匹配的事件，规范化为可用的资源文件路径
                val normalized = name.removePrefix("?").removePrefix("minecraft:")
                val keyName = if (normalized.endsWith(".ogg") || normalized.endsWith(".wav")) {
                    normalized
                } else {
                    "$normalized.ogg"
                }
                candidates.add("minecraft/sounds/$keyName")
            }
        }

        candidates.addAll(customCandidates(custom.file))

        if (tagged.virtual) {
            // 超牢版本是这样做的，资源文件原路径存储的，很方便用了
            candidates.addAll(candidates.map { it.removePrefix("minecraft/") })
        }

        for (key in candidates.distinct()) {
            val info = tagged.objects[key] ?: continue
            val file = locateObject(tagged, assetsDir, key, info) ?: continue
            return InstrumentSound(NbsInstrument.VANILLA_COUNT + custom.index, key, tagged.versionId, file)
        }
        return null
    }

    /** 从名称/文件声明中提取声音事件名 */
    private fun eventNameOf(declaration: String): String? {
        val normalized = declaration.lowercase().replace('\\', '/')
            .substringAfterLast('/') // 去路径
            .removeSuffix(".ogg").removeSuffix(".wav") // 去扩展名
            .substringAfter(':') // 命名空间前缀
        return normalized.takeIf { it.isNotEmpty() }
    }

    /** 自定义乐器声明的文件按 Minecraft 路径规范化出候选键位 */
    private fun customCandidates(file: String): List<String> {
        var path = file.lowercase().replace('\\', '/')
        for (prefix in listOf("minecraft:", "minecraft/", "sounds/", "sound/", "./")) {
            if (path.startsWith(prefix)) {
                path = path.removePrefix(prefix)
                break
            }
        }
        val noExt = path.removeSuffix(".ogg").removeSuffix(".wav")
        if (noExt.isEmpty()) return emptyList()
        val base = noExt.substringAfterLast('/')
        return listOf(
            "minecraft/sounds/$noExt.ogg",
            "minecraft/sounds/note/$base.ogg",
            "minecraft/sounds/block/note_block/$base.ogg"
        ).distinct()
    }

    /** 解析索引自带的 sounds.json */
    @Synchronized
    private fun soundsJsonFor(tagged: TaggedAssetIndex, assetsDir: File): Map<String, List<String>> {
        val info = tagged.objects["minecraft/sounds.json"] ?: return emptyMap()
        val cacheKey = "${tagged.file.absolutePath}:${tagged.file.lastModified()}"
        soundsJsonCache[cacheKey]?.let { return it }
        val result = try {
            val file = locateObject(tagged, assetsDir, "minecraft/sounds.json", info)
            val type = TypeToken.getParameterized(
                Map::class.java, String::class.java, Any::class.java
            ).type
            val root: Map<String, Any>? = file?.let { gson.fromJson(it.readText(), type) }
            val events = HashMap<String, List<String>>()
            root?.forEach { (event, definition) ->
                if (definition !is Map<*, *>) return@forEach
                val soundEntries = when (val sounds = definition["sounds"]) {
                    is List<*> -> sounds
                    is String -> listOf(sounds) // 单声音可省略数组
                    else -> return@forEach
                }
                val names = soundEntries.mapNotNull { entry ->
                    when (entry) {
                        is String -> entry
                        is Map<*, *> -> entry["name"] as? String
                        else -> null
                    }?.removePrefix("?")
                }
                if (names.isNotEmpty()) events[event] = names
            }
            events
        } catch (e: Exception) {
            Logger.warning(TAG, "failed to parse sounds.json of ${tagged.versionId}: ${e.message}")
            emptyMap()
        }
        if (result.isNotEmpty()) soundsJsonCache[cacheKey] = result
        return result
    }

    private fun locateObject(
        tagged: TaggedAssetIndex,
        assetsDir: File,
        key: String,
        info: AssetIndexJson.ObjectInfo
    ): File? {
        val files = if (tagged.virtual) {
            val strippedKey = key.removePrefix("minecraft/")
            // 本启动器把 virtual 资源直接展开在 assets/ 下
            // 兼容原版启动器的布局：virtual/<version name>/...
            sequenceOf(
                File(assetsDir, strippedKey),
                File(assetsDir, key),
                File(File(assetsDir, "virtual"), "${tagged.versionId}/$strippedKey")
            )
        } else {
            // 手动计算 hash 拿到具体的路径
            val hashedPath = "${info.hash.substring(0, 2)}/${info.hash}"
            sequenceOf(
                File(File(assetsDir, "objects"), hashedPath)
            )
        }
        return files.firstOrNull { it.isFile }
    }
}
