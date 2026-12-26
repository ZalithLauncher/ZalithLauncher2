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

package com.movtery.zalithlauncher.game.version.multiplayer

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.game.text.TextColor
import com.movtery.zalithlauncher.game.text.parseColorFromIdentifier
import com.movtery.zalithlauncher.game.text.shadowColor
import com.movtery.zalithlauncher.game.version.multiplayer.description.ComponentDescription
import com.movtery.zalithlauncher.game.version.multiplayer.description.ComponentDescriptionRoot
import com.movtery.zalithlauncher.game.version.multiplayer.description.ServerDescription
import com.movtery.zalithlauncher.game.version.multiplayer.description.StringDescription
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.utils.logging.Logger
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.*
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class StatusResponse(
    val description: ServerDescription? = null,
    val players: Players?,
    val version: Version?,
    val favicon: Favicon? = null,
    val enforcesSecureChat: Boolean = false
) {
    companion object {
        fun parse(raw: String): StatusResponse {
            // 以宽松模式解析，容许未加引号的键等不严格的写法
            val gsonElement = try {
                JsonParser.parseString(raw)
            } catch (e: JsonParseException) {
                throw SerializationException("Failed to parse JSON", e)
            }
            return parseStatusResponse(
                Json.parseToJsonElement(
                    GSON.toJson(gsonElement)
                )
            )
        }
    }
}

/**
 * 服务器的玩家信息
 * @param max 最多可允许多少玩家加入
 * @param online 当前有多少玩家在线
 * @param sample 简要描述当前在线的玩家
 */
@Serializable
data class Players(
    val max: Int,
    val online: Int,
    val sample: List<PlayerSample> = emptyList()
)

@Serializable
data class PlayerSample(
    val name: String,
    val id: String
)

@Serializable
data class Version(
    val name: String,
    val protocol: Int
)

private const val TAG = "StatusResponse"

private val GSON = Gson()

private const val ICON_BYTE_PREFIX = "data:image/png;base64,"
/** 服务器图标允许的最大宽高 */
private const val MAX_ICON_SIZE = 1024
/** PNG 签名的 8 个字节按大端序读取的值 */
private val PNG_SIGNATURE = 0x89504E470D0A1A0AUL.toLong()
private const val IHDR_TYPE = 0x49484452
private val VALID_BIT_DEPTHS = setOf(1, 2, 4, 8, 16)
private val VALID_COLOR_TYPES = setOf(0, 2, 3, 4, 6)

@Serializable(with = Favicon.FaviconSerializer::class)
class Favicon(
    val icon: ByteArray
) {
    object FaviconSerializer : KSerializer<Favicon> {
        private val delegateSerializer = serializer()

        override val descriptor: SerialDescriptor = delegateSerializer.descriptor

        override fun serialize(encoder: Encoder, value: Favicon) {
            val base64 = Base64.getEncoder().encode(value.icon)
            val base64String = String(base64, StandardCharsets.UTF_8)
            encoder.encodeString(ICON_BYTE_PREFIX + base64String)
        }

        override fun deserialize(decoder: Decoder): Favicon {
            val string = decoder.decodeString()
            //Minecraft 要求必须以这个格式进行解析
            require(string.startsWith(ICON_BYTE_PREFIX)) { "Unknown format" }
            //只剔除换行，其余内容必须是严格的 base64
            val base64 = string.substring(ICON_BYTE_PREFIX.length).replace("\n", "")
            val icon = Base64.getDecoder().decode(base64)
            require(isValidIcon(icon)) { "Invalid server icon" }
            return Favicon(icon)
        }
    }
}

/** 校验服务器图标是否为可接受的 PNG：仅解析文件头，要求宽高均不超过 [MAX_ICON_SIZE] */
private fun isValidIcon(bytes: ByteArray): Boolean {
    //签名 + IHDR 块头 + 宽高 + 位深 + 颜色类型
    if (bytes.size < 26) return false
    val buffer = ByteBuffer.wrap(bytes)
    //ByteBuffer 默认即大端序
    if (buffer.long != PNG_SIGNATURE) return false
    val chunkLength = buffer.int
    val chunkType = buffer.int
    //首块必须是长度为 13 的 IHDR
    if (chunkLength != 13 || chunkType != IHDR_TYPE) return false
    val width = buffer.int
    val height = buffer.int
    val bitDepth = buffer.get().toInt()
    val colorType = buffer.get().toInt()
    if (bitDepth !in VALID_BIT_DEPTHS) return false
    if (colorType !in VALID_COLOR_TYPES) return false
    return width in 1..MAX_ICON_SIZE && height in 1..MAX_ICON_SIZE
}

object StatusResponseSerializer : KSerializer<StatusResponse> {
    private val delegateSerializer = StatusResponse.serializer()

    override val descriptor: SerialDescriptor = delegateSerializer.descriptor

    override fun deserialize(decoder: Decoder): StatusResponse {
        val jsonDecoder = decoder as? JsonDecoder ?: throw SerializationException("This serializer can only be used with Json")
        return parseStatusResponse(jsonDecoder.decodeJsonElement())
    }

    override fun serialize(encoder: Encoder, value: StatusResponse) {
        delegateSerializer.serialize(encoder, value)
    }
}

private fun parseStatusResponse(jsonElement: JsonElement): StatusResponse {
    val jsonObject = jsonElement as? JsonObject
        ?: throw SerializationException("Failed to decode: expected a JSON object at the root of the status response")

    val description = jsonObject["description"]?.let { parseDescriptionFromJson(it) }
    val players = decodeOptional(jsonObject, "players", Players.serializer())
    val version = decodeOptional(jsonObject, "version", Version.serializer())
    val favicon = decodeOptional(jsonObject, "favicon", Favicon.serializer())
    val enforcesSecureChat = jsonObject["enforcesSecureChat"]?.jsonPrimitive?.booleanOrNull ?: false

    return StatusResponse(
        description = description,
        players = players,
        version = version,
        favicon = favicon,
        enforcesSecureChat = enforcesSecureChat
    )
}

/** 解析可选字段：字段缺失或内容无法解析时均按缺失处理 */
private fun <T> decodeOptional(jsonObject: JsonObject, key: String, serializer: DeserializationStrategy<T>): T? {
    val element = jsonObject[key] ?: return null
    return runCatching { GLOBAL_JSON.decodeFromJsonElement(serializer, element) }
        .onFailure { e ->
            Logger.warning(TAG, "Unable to recognize \"$key\" in the server's status, ignored.", e)
        }
        .getOrNull()
}

/** 描述组件允许的最大嵌套深度 */
private const val MAX_DESCRIPTION_DEPTH = 16

fun parseDescriptionFromJson(element: JsonElement): ServerDescription? {
    return when (element) {
        is JsonArray -> {
            var root: ComponentDescription? = null

            //数组元素是根组件的直接子组件
            val values = element.mapIndexedNotNull { index, element0 ->
                val data = parseComponentRecursive(element0, root, depth = 1)
                if (index == 0) {
                    root = data
                }
                data
            }

            ComponentDescriptionRoot(values)
        }
        is JsonObject -> {
            parseComponentRecursive(element, null, depth = 0)
        }
        is JsonPrimitive -> {
            StringDescription(value = element.contentOrNull ?: "")
        }
    }
}

private fun parseComponentRecursive(
    element: JsonElement,
    parent: ComponentDescription?,
    depth: Int
): ComponentDescription? {
    //嵌套过深的组件以省略号代替，其子组件不再解析
    if (depth > MAX_DESCRIPTION_DEPTH) return ComponentDescription(text = "...")
    return when (element) {
        is JsonObject -> {
            val currentComponent = element.tryParseText(parent)

            val extra = mutableListOf<ComponentDescription>()
            val extraElement = element["extra"]

            if (extraElement is JsonArray) {
                extraElement.forEach { childElement ->
                    parseComponentRecursive(
                        element = childElement,
                        parent = currentComponent,
                        depth = depth + 1
                    )?.let { child ->
                        extra.add(child)
                    }
                }
            }

            currentComponent?.copy(
                extra = extra
            ) ?: ComponentDescription(
                text = "",
                extra = extra
            )
        }
        is JsonPrimitive -> {
            ComponentDescription(
                text = element.contentOrNull ?: "",
                color = parent?.color,
                bold = parent?.bold,
                italic = parent?.italic,
                underlined = parent?.underlined,
                strikethrough = parent?.strikethrough,
                obfuscated = parent?.obfuscated
            )
        }
        else -> null
    }
}

private fun JsonObject.tryParseText(
    parent: ComponentDescription?
): ComponentDescription? {
    //判断类型，如果类型不是text，则忽略
    //如果未填类型，则默认为text
    val type = get("type")?.jsonPrimitive?.contentOrNull ?: "text"
    val isText = type == "text"
    if (isText) {
        val text = get("text")?.jsonPrimitive?.contentOrNull ?: ""

        val color = get("color")?.jsonPrimitive?.contentOrNull?.let { content ->
            if (content.startsWith('#')) {
                runCatching {
                    val color = Color(content.toColorInt())
                    //动态生成阴影色
                    val background = shadowColor(color)
                    TextColor(color, background)
                }.getOrNull()
            } else {
                //用颜色代码表示的颜色
                parseColorFromIdentifier(content)
            }
        } ?: parent?.color

        val bold = get("bold")?.jsonPrimitive?.booleanOrNull ?: parent?.bold
        val italic = get("italic")?.jsonPrimitive?.booleanOrNull ?: parent?.italic
        val underlined = get("underlined")?.jsonPrimitive?.booleanOrNull ?: parent?.underlined
        val strikethrough = get("strikethrough")?.jsonPrimitive?.booleanOrNull ?: parent?.strikethrough
        val obfuscated = get("obfuscated")?.jsonPrimitive?.booleanOrNull ?: parent?.obfuscated

        return ComponentDescription(
            text = text,
            color = color,
            bold = bold,
            italic = italic,
            underlined = underlined,
            strikethrough = strikethrough,
            obfuscated = obfuscated
        )
    } else {
        return null
    }
}