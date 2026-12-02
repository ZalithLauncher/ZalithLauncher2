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

package com.movtery.zalithlauncher.game.account

import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val loginErrorJson = Json

internal fun parseLoginApiError(body: String): LoginApiError {
    val json = runCatching {
        loginErrorJson.parseToJsonElement(body) as? JsonObject
    }.getOrNull() ?: return LoginApiError()

    return LoginApiError(
        code = json.text("XErr") ?: json.text("error"),
        message = json.text("errorMessage")
            ?: json.text("error_description")
            ?: json.text("Message")
            ?: json.text("message"),
        cause = json.text("cause"),
        path = json.text("path"),
        detailReason = (json["details"] as? JsonObject)?.text("reason"),
        redirect = json.text("Redirect"),
        identity = json.text("Identity"),
        suberror = json.text("suberror"),
        errorCodes = (json["error_codes"] as? JsonArray).orEmpty().mapNotNull { element ->
            (element as? JsonPrimitive)?.contentOrNull()
        },
        timestamp = json.text("timestamp"),
        traceId = json.text("trace_id"),
        correlationId = json.text("correlation_id"),
        errorUri = json.text("error_uri")
    )
}

suspend fun ResponseException.toAccountLoginException(stage: LoginStage): AccountLoginException {
    val body = runCatching {
        response.safeBodyAsText()
    }.onFailure {
        if (it is CancellationException) throw it
    }.getOrDefault("")

    return AccountLoginException(
        error = LoginError.Api(
            stage = stage,
            httpStatus = response.status.value,
            response = parseLoginApiError(body)
        ),
        cause = this
    )
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull()

private fun JsonPrimitive.contentOrNull(): String? = takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
