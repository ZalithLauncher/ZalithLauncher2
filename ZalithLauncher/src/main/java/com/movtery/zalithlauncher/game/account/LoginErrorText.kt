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

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.auth_server.ResponseException
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.AndroidStringTextBuilder
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.buildAppendedText
import com.movtery.zalithlauncher.utils.logging.Logger
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import io.ktor.client.plugins.ResponseException as KtorResponseException

private const val TAG = "LoginErrorText"

fun Throwable.toLoginError(): LoginError = when (this) {
    is AccountLoginException -> error

    is HttpRequestTimeoutException,
    is SocketTimeoutException -> LoginError.Network(kind = LoginError.Network.Kind.TIMEOUT)

    is UnknownHostException,
    is UnresolvedAddressException -> LoginError.Network(kind = LoginError.Network.Kind.HOST_NOT_FOUND)
    is ConnectException -> LoginError.Network(kind = LoginError.Network.Kind.CONNECTION_FAILED)
    is KtorResponseException -> LoginError.Api(
        stage = LoginStage.UNKNOWN,
        httpStatus = response.status.value,
        response = LoginApiError()
    )
    is ResponseException -> LoginError.Local(message = responseMessage)
    else -> {
        Logger.error(TAG, "An unknown exception was caught!", this)
        LoginError.Unexpected()
    }
}

fun accountErrorText(th: Throwable): AndroidStringText = loginErrorText(th.toLoginError())

fun loginErrorText(error: LoginError): AndroidStringText = when (error) {
    is LoginError.Api -> apiErrorText(error)
    is LoginError.CredentialsExpired -> {
        buildAppendedText {
            append(R.string.account_relogin_microsoft_message)
            error.response?.let {
                appendApiResponse(it)
            }
        }
    }
    is LoginError.GameNotOwned -> androidText(R.string.account_logging_not_purchased_minecraft)
    is LoginError.Network -> androidText(
        when (error.kind) {
            LoginError.Network.Kind.TIMEOUT -> R.string.error_timeout
            LoginError.Network.Kind.HOST_NOT_FOUND -> R.string.error_network_unreachable
            LoginError.Network.Kind.CONNECTION_FAILED -> R.string.error_connection_failed
        }
    )
    is LoginError.Local -> androidText(error.message)
    is LoginError.Unexpected -> androidText(R.string.account_login_unexpected_error)
}

private fun apiErrorText(error: LoginError.Api): AndroidStringText = buildAppendedText {
    append(failureReasonText(error.reason))
    append("\n\n")
    append(R.string.account_login_error_stage, loginStageText(error.stage))
    appendApiResponse(error.response, error.httpStatus)
}

private fun AndroidStringTextBuilder.appendApiResponse(
    response: LoginApiError,
    httpStatus: Int? = null
) {
    response.message?.let {
        append("\n\n")
        append(R.string.account_login_error_server_message, it)
    }

    val diagnostics = buildList {
        httpStatus?.let { add("HTTP: $it") }
        response.code?.let { add("error: $it") }
        response.cause?.let { add("cause: $it") }
        response.path?.let { add("path: $it") }
        response.detailReason?.let { add("details.reason: $it") }
        response.suberror?.let { add("suberror: $it") }
        response.errorCodes.takeIf {
            it.isNotEmpty()
        }?.let {
            add("error_codes: ${it.joinToString()}")
        }
        response.identity?.let { add("Identity: $it") }
        response.timestamp?.let { add("timestamp: $it") }
        response.traceId?.let { add("trace_id: $it") }
        response.correlationId?.let { add("correlation_id: $it") }
        response.redirect?.let { add("Redirect: $it") }
        response.errorUri?.let { add("error_uri: $it") }
    }
    if (diagnostics.isNotEmpty()) {
        append("\n\n")
        append(diagnostics.joinToString("\n"))
    }
}

private fun failureReasonText(reason: LoginFailureReason): AndroidStringText = androidText(
    when (reason) {
        LoginFailureReason.XBOX_BANNED -> R.string.account_logging_xbox_banned
        LoginFailureReason.XBOX_RESTRICTED -> R.string.account_logging_xbox_restricted
        LoginFailureReason.XBOX_PROFILE_MISSING -> R.string.account_logging_xbox_unregistered
        LoginFailureReason.XBOX_TERMS_NOT_ACCEPTED -> R.string.account_logging_xbox_not_accepted_service
        LoginFailureReason.XBOX_REGION_UNAVAILABLE -> R.string.account_logging_xbox_blocked_region
        LoginFailureReason.XBOX_ADULT_VERIFICATION_REQUIRED -> R.string.account_logging_xbox_requires_proof_of_age
        LoginFailureReason.XBOX_CHILD_ACCOUNT -> R.string.account_logging_xbox_underage
        LoginFailureReason.MICROSOFT_AUTHORIZATION_DECLINED -> R.string.account_login_authorization_declined
        LoginFailureReason.MICROSOFT_DEVICE_CODE_INVALID -> R.string.account_login_device_code_invalid
        LoginFailureReason.MICROSOFT_DEVICE_CODE_EXPIRED -> R.string.account_login_device_code_expired
        LoginFailureReason.MICROSOFT_CREDENTIALS_EXPIRED -> R.string.account_relogin_microsoft_message
        LoginFailureReason.MINECRAFT_ACCOUNT_SUSPENDED -> R.string.account_login_minecraft_suspended
        LoginFailureReason.MINECRAFT_PROFILE_NOT_FOUND -> R.string.account_logging_profile_not_exists
        LoginFailureReason.YGGDRASIL_ACCOUNT_MIGRATED -> R.string.account_login_yggdrasil_migrated
        LoginFailureReason.YGGDRASIL_INVALID_CREDENTIALS -> R.string.account_login_yggdrasil_invalid_credentials
        LoginFailureReason.YGGDRASIL_INVALID_TOKEN -> R.string.account_login_yggdrasil_invalid_token
        LoginFailureReason.YGGDRASIL_LEGACY_ACCOUNT_WITHOUT_GAME -> R.string.account_login_yggdrasil_legacy_without_game
        LoginFailureReason.RATE_LIMITED -> R.string.account_logging_frequent
        LoginFailureReason.UNKNOWN -> R.string.account_login_service_rejected
    }
)

private fun loginStageText(stage: LoginStage): AndroidStringText = androidText(
    when (stage) {
        LoginStage.MICROSOFT_DEVICE_CODE -> R.string.account_login_stage_microsoft_device_code
        LoginStage.MICROSOFT_TOKEN -> R.string.account_login_stage_microsoft_token
        LoginStage.XBOX_LIVE -> R.string.account_login_stage_xbox_live
        LoginStage.XBOX_SECURITY_TOKEN -> R.string.account_login_stage_xsts
        LoginStage.MINECRAFT_LOGIN -> R.string.account_login_stage_minecraft_login
        LoginStage.MINECRAFT_ENTITLEMENTS -> R.string.account_login_stage_minecraft_entitlements
        LoginStage.MINECRAFT_PROFILE -> R.string.account_login_stage_minecraft_profile
        LoginStage.AUTH_SERVER_AUTHENTICATE -> R.string.account_login_stage_auth_server_authenticate
        LoginStage.AUTH_SERVER_REFRESH -> R.string.account_login_stage_auth_server_refresh
        LoginStage.AUTH_SERVER_VALIDATE -> R.string.account_login_stage_auth_server_validate
        LoginStage.UNKNOWN -> R.string.account_login_stage_unknown
    }
)
