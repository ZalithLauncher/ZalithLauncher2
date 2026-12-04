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

/**
 * 账号登录失败的结构化报告。
 */
sealed interface LoginError {
    val stage: LoginStage

    /**
     * 认证服务明确返回的 HTTP 错误，包含失败阶段、状态码和服务端响应。
     *
     * 只有资料明确支持的错误码才会映射为特定原因，不能仅凭状态码推测账号或网络状态。
     * 参考：[Microsoft authentication](https://minecraft.wiki/w/Microsoft_authentication)、
     * [Mojang API](https://minecraft.wiki/w/Mojang_API)、
     * [Yggdrasil](https://minecraft.wiki/w/Yggdrasil)。
     */
    data class Api(
        override val stage: LoginStage,
        val httpStatus: Int,
        val response: LoginApiError
    ) : LoginError {
        val reason: LoginFailureReason
            get() = resolveLoginFailureReason(stage, httpStatus, response)
    }

    /**
     * 本地保存的登录凭据已被服务端拒绝，无法通过刷新恢复，必须重新登录。
     *
     * Microsoft OAuth 刷新流程中的 `invalid_grant` 属于此类。
     */
    data class CredentialsExpired(
        override val stage: LoginStage,
        val response: LoginApiError? = null
    ) : LoginError

    /**
     * Minecraft 所有权检查未发现游戏许可。
     *
     * 对应所有权接口返回空 `items` 的情况，不等同于令牌无效或档案尚未创建。
     * 参考：[Checking game ownership](https://minecraft.wiki/w/Microsoft_authentication#Checking_game_ownership)。
     */
    data class GameNotOwned(
        override val stage: LoginStage = LoginStage.MINECRAFT_ENTITLEMENTS
    ) : LoginError

    /**
     * 请求未能取得有效 HTTP 响应的本地网络错误，例如超时、域名解析失败或连接失败。
     *
     * 与 [Api] 分开建模，避免把服务端明确拒绝误报为网络故障。
     */
    data class Network(
        override val stage: LoginStage = LoginStage.UNKNOWN,
        val kind: Kind
    ) : LoginError {
        enum class Kind {
            TIMEOUT,
            HOST_NOT_FOUND,
            CONNECTION_FAILED
        }
    }

    /**
     * 启动器生成的安全本地提示，例如认证服务器未设置或找不到匹配角色。
     *
     * [message] 必须来自可信的本地资源，不能填入原始异常或凭据。
     */
    data class Local(
        override val stage: LoginStage = LoginStage.UNKNOWN,
        val message: String
    ) : LoginError

    /**
     * 未分类的本地异常。
     *
     * 原始异常只写入日志，UI 使用通用本地化提示，避免泄漏响应片段或敏感参数。
     */
    data class Unexpected(
        override val stage: LoginStage = LoginStage.UNKNOWN
    ) : LoginError
}

enum class LoginStage {
    MICROSOFT_DEVICE_CODE,
    MICROSOFT_TOKEN,
    XBOX_LIVE,
    XBOX_SECURITY_TOKEN,
    MINECRAFT_LOGIN,
    MINECRAFT_ENTITLEMENTS,
    MINECRAFT_PROFILE,
    AUTH_SERVER_AUTHENTICATE,
    AUTH_SERVER_REFRESH,
    AUTH_SERVER_VALIDATE,
    UNKNOWN
}

/**
 * 从认证服务响应中按白名单提取的可展示信息，不包含完整响应体或登录凭据。
 *
 * `code` 对应 `error` 或 XSTS `XErr`，`message` 对应 `errorMessage`、
 * `error_description` 或 `Message`；其余字段用于说明原因和辅助官方支持诊断。
 * 字段定义参考：[Mojang API](https://minecraft.wiki/w/Mojang_API)、
 * [Yggdrasil](https://minecraft.wiki/w/Yggdrasil)、
 * [Microsoft 设备码流程](https://learn.microsoft.com/en-us/entra/identity-platform/v2-oauth2-device-code)。
 */
data class LoginApiError(
    val code: String? = null,
    val message: String? = null,
    val cause: String? = null,
    val path: String? = null,
    val detailReason: String? = null,
    val redirect: String? = null,
    val identity: String? = null,
    val suberror: String? = null,
    val errorCodes: List<String> = emptyList(),
    val timestamp: String? = null,
    val traceId: String? = null,
    val correlationId: String? = null,
    val errorUri: String? = null
)

/**
 * 有明确协议依据、可以本地化展示的错误原因；[UNKNOWN] 表示不作额外推测。
 */
enum class LoginFailureReason {
    XBOX_BANNED,
    XBOX_RESTRICTED,
    XBOX_PROFILE_MISSING,
    XBOX_TERMS_NOT_ACCEPTED,
    XBOX_REGION_UNAVAILABLE,
    XBOX_ADULT_VERIFICATION_REQUIRED,
    XBOX_CHILD_ACCOUNT,
    MICROSOFT_AUTHORIZATION_DECLINED,
    MICROSOFT_DEVICE_CODE_INVALID,
    MICROSOFT_DEVICE_CODE_EXPIRED,
    MICROSOFT_CREDENTIALS_EXPIRED,
    MINECRAFT_ACCOUNT_SUSPENDED,
    MINECRAFT_PROFILE_NOT_FOUND,
    YGGDRASIL_ACCOUNT_MIGRATED,
    YGGDRASIL_INVALID_CREDENTIALS,
    YGGDRASIL_INVALID_TOKEN,
    YGGDRASIL_LEGACY_ACCOUNT_WITHOUT_GAME,
    RATE_LIMITED,
    UNKNOWN
}

/**
 * 在请求层与 UI 之间传递 [LoginError] 的异常载体，调用方应读取 [error] 而不是展示异常消息。
 */
class AccountLoginException(
    val error: LoginError,
    cause: Throwable? = null
) : RuntimeException(error.toString(), cause)

internal fun resolveLoginFailureReason(
    stage: LoginStage,
    httpStatus: Int,
    response: LoginApiError
): LoginFailureReason {
    if (stage == LoginStage.XBOX_SECURITY_TOKEN) {
        when (response.code) {
            "2148916227" -> return LoginFailureReason.XBOX_BANNED
            "2148916229" -> return LoginFailureReason.XBOX_RESTRICTED
            "2148916233" -> return LoginFailureReason.XBOX_PROFILE_MISSING
            "2148916234" -> return LoginFailureReason.XBOX_TERMS_NOT_ACCEPTED
            "2148916235" -> return LoginFailureReason.XBOX_REGION_UNAVAILABLE
            "2148916236", "2148916237" -> return LoginFailureReason.XBOX_ADULT_VERIFICATION_REQUIRED
            "2148916238" -> return LoginFailureReason.XBOX_CHILD_ACCOUNT
        }
    }

    if (response.detailReason == "ACCOUNT_SUSPENDED") {
        return LoginFailureReason.MINECRAFT_ACCOUNT_SUSPENDED
    }

    if (stage == LoginStage.MICROSOFT_TOKEN) {
        when (response.code) {
            "authorization_declined" -> return LoginFailureReason.MICROSOFT_AUTHORIZATION_DECLINED
            "bad_verification_code" -> return LoginFailureReason.MICROSOFT_DEVICE_CODE_INVALID
            "expired_token" -> return LoginFailureReason.MICROSOFT_DEVICE_CODE_EXPIRED
            "invalid_grant" -> return LoginFailureReason.MICROSOFT_CREDENTIALS_EXPIRED
        }
    }

    if (stage.isYggdrasil()) {
        val message = response.message.orEmpty()
        when {
            response.code == "GoneException" ||
                    response.cause == "UserMigratedException" ||
                    message == "Migrated" -> return LoginFailureReason.YGGDRASIL_ACCOUNT_MIGRATED
            response.cause == "TooManyRequestsException" ||
                    message.startsWith("Invalid token") -> return LoginFailureReason.YGGDRASIL_INVALID_TOKEN
            message == "Invalid credentials. Invalid username or password." ->
                return LoginFailureReason.YGGDRASIL_INVALID_CREDENTIALS
            message.contains("Legacy account is non-premium account") ->
                return LoginFailureReason.YGGDRASIL_LEGACY_ACCOUNT_WITHOUT_GAME
        }
    }

    if (stage == LoginStage.MINECRAFT_PROFILE && httpStatus == 404) {
        return LoginFailureReason.MINECRAFT_PROFILE_NOT_FOUND
    }
    if (httpStatus == 429) return LoginFailureReason.RATE_LIMITED
    return LoginFailureReason.UNKNOWN
}

private fun LoginStage.isYggdrasil(): Boolean = this == LoginStage.AUTH_SERVER_AUTHENTICATE ||
        this == LoginStage.AUTH_SERVER_REFRESH ||
        this == LoginStage.AUTH_SERVER_VALIDATE
