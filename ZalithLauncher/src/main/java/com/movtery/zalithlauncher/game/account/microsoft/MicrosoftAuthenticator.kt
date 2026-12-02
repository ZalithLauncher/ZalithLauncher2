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

package com.movtery.zalithlauncher.game.account.microsoft

import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountLoginException
import com.movtery.zalithlauncher.game.account.AccountType
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.LoginError
import com.movtery.zalithlauncher.game.account.LoginStage
import com.movtery.zalithlauncher.game.account.microsoft.models.DeviceCodeResponse
import com.movtery.zalithlauncher.game.account.microsoft.models.MinecraftAuthResponse
import com.movtery.zalithlauncher.game.account.microsoft.models.TokenResponse
import com.movtery.zalithlauncher.game.account.microsoft.models.XBLProperties
import com.movtery.zalithlauncher.game.account.microsoft.models.XBLRequest
import com.movtery.zalithlauncher.game.account.microsoft.models.XSTSAuthResult
import com.movtery.zalithlauncher.game.account.microsoft.models.XSTSProperties
import com.movtery.zalithlauncher.game.account.microsoft.models.XSTSRequest
import com.movtery.zalithlauncher.game.account.parseLoginApiError
import com.movtery.zalithlauncher.game.account.toAccountLoginException
import com.movtery.zalithlauncher.game.account.wardrobe.SkinModelType
import com.movtery.zalithlauncher.game.account.yggdrasil.findUsing
import com.movtery.zalithlauncher.game.account.yggdrasil.getPlayerProfile
import com.movtery.zalithlauncher.game.account.yggdrasil.getSkinModel
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.httpPostJson
import com.movtery.zalithlauncher.utils.network.safeBodyAsJson
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import com.movtery.zalithlauncher.utils.network.submitForm
import com.movtery.zalithlauncher.utils.string.toUuidStr
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import com.movtery.zalithlauncher.utils.network.withRetry as withNetworkRetry
import io.ktor.client.request.forms.submitForm as submitFormRequest

private const val TAG = "MicrosoftAuth"

private val SCOPES = listOf("XboxLive.signin", "offline_access", "openid", "profile", "email")
private const val TENANT = "/consumers"

/**
 * 轮询令牌时允许的最大连续网络失败次数
 * 网络环境较差时，偶发的失败不应中断登录，但持续失败说明网络不可用，应提前放弃
 */
private const val MAX_CONSECUTIVE_POLL_FAILURES = 5

const val MICROSOFT_AUTH_URL = "https://login.microsoftonline.com"
const val LIVE_AUTH_URL = "https://login.live.com"
const val XBL_AUTH_URL = "https://user.auth.xboxlive.com"
const val XSTS_AUTH_URL = "https://xsts.auth.xboxlive.com"
const val MINECRAFT_SERVICES_URL = "https://api.minecraftservices.com"

/**
 * 从 Microsoft 身份验证终端节点获取设备代码响应
 * 设备代码用于在单独的设备或浏览器上授权用户
 */
suspend fun fetchDeviceCodeResponse(context: CoroutineContext): DeviceCodeResponse = coroutineScope {
    try {
        withRetry {
            submitForm(
                url = "$MICROSOFT_AUTH_URL$TENANT/oauth2/v2.0/devicecode",
                parameters = Parameters.build {
                    append("client_id", BuildKeys.OAUTH_CLIENT_ID)
                    append("scope", SCOPES.joinToString(" "))
                },
                context = context
            )
        }
    } catch (e: ResponseException) {
        throw e.toAccountLoginException(LoginStage.MICROSOFT_DEVICE_CODE)
    }
}

/**
 * 使用设备代码流从 Microsoft Azure Active Directory 检索访问令牌和刷新令牌
 * 此函数会定期轮询 Microsoft 令牌端点，直到获取访问令牌或超时
 */
suspend fun getTokenResponse(
    codeResponse: DeviceCodeResponse,
    context: CoroutineContext,
    tokenUrl: String = "$MICROSOFT_AUTH_URL$TENANT/oauth2/v2.0/token",
    checkCancelled: suspend (time: Int) -> Boolean
): TokenResponse = coroutineScope {
    var pollingInterval = codeResponse.interval * 1000L
    val expireTime = System.currentTimeMillis() + codeResponse.expiresIn * 1000L

    var cancelled = 0
    suspend fun checkIsReallyCancelled(): Boolean {
        if (checkCancelled(cancelled)) cancelled++
        return cancelled > 1
    }

    //连续的网络层失败次数，避免网络长期不可用时无意义地轮询到设备码过期
    var consecutiveFailures = 0

    Logger.debug(TAG, "Polling for token, interval = ${pollingInterval}ms, expires in ${codeResponse.expiresIn}s")

    while (System.currentTimeMillis() < expireTime) {
        context.ensureActive()

        try {
            val (httpResponse, responseBody) = withContext(context) {
                val response = GLOBAL_CLIENT.submitFormRequest(
                    url = tokenUrl,
                    formParameters = Parameters.build {
                        append("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                        append("device_code", codeResponse.deviceCode)
                        append("client_id", BuildKeys.OAUTH_CLIENT_ID)
                        append("tenant", TENANT)
                    }
                ) {
                    contentType(ContentType.Application.FormUrlEncoded)
                    expectSuccess = false
                }
                response to response.safeBodyAsText()
            }
            val response = GLOBAL_JSON.decodeFromString<JsonObject>(responseBody)
            consecutiveFailures = 0

            when (val error = response["error"].text()) {
                "authorization_pending" -> Unit
                "slow_down" -> {
                    pollingInterval += 1000L
                    Logger.debug(TAG, "Slowing down polling to ${pollingInterval}ms")
                }
                else -> {
                    if (response["token_type"]?.jsonPrimitive?.content == "Bearer") {
                        Logger.debug(TAG, "Access token successfully retrieved")
                        return@coroutineScope TokenResponse(
                            accessToken = response["access_token"].text(),
                            refreshToken = response["refresh_token"].text(),
                            expiresIn = response["expires_in"]?.jsonPrimitive?.int ?: 0
                        )
                    }
                    when (httpResponse.status.value) {
                        in 400..499 -> {
                            val exception = AccountLoginException(
                                LoginError.Api(
                                    stage = LoginStage.MICROSOFT_TOKEN,
                                    httpStatus = httpResponse.status.value,
                                    response = parseLoginApiError(responseBody)
                                )
                            )
                            Logger.error(TAG, "Token endpoint rejected the polling request: error = $error", exception)
                            throw exception
                        }
                        !in 200..299 -> throw ServerResponseException(httpResponse, responseBody)
                    }
                    Logger.warning(TAG, "Token endpoint responded without a Bearer token, continuing to poll")
                }
            }
        } catch (e: AccountLoginException) {
            throw e
        } catch (e: ClientRequestException) {
            throw e.toAccountLoginException(LoginStage.MICROSOFT_TOKEN)
        } catch (e: CancellationException) {
            Logger.debug(TAG, "Authentication cancelled")
            throw e
        } catch (e: Exception) {
            // 轮询期间的临时性错误（网络波动、DNS解析失败、服务器5xx、请求超时等）不应中断整个登录流程
            // 只要设备码尚未过期，就继续轮询；但网络持续不可用时应提前放弃
            consecutiveFailures++
            if (consecutiveFailures >= MAX_CONSECUTIVE_POLL_FAILURES ||
                System.currentTimeMillis() + pollingInterval >= expireTime
            ) {
                Logger.error(TAG, "Polling failed $consecutiveFailures time(s) in a row, giving up", e)
                if (e is ResponseException) {
                    throw e.toAccountLoginException(LoginStage.MICROSOFT_TOKEN)
                }
                throw e
            }
            Logger.warning(TAG, "Polling failed, will retry in ${pollingInterval}ms: ${e::class.simpleName}: ${e.message}")
        }

        if (checkIsReallyCancelled()) {
            Logger.debug(TAG, "The user left the web page, cancelling the authentication")
            throw CancellationException("Authentication cancelled")
        }

        delay(pollingInterval.milliseconds).also {
            context.ensureActive()
        }
    }
    Logger.warning(TAG, "Device code expired before the user completed authorization")
    throw HttpRequestTimeoutException("Authentication timed out!", expireTime)
}

/**
 * 使用不同的身份验证类型异步验证用户，并检索其 Minecraft 帐户信息
 * 函数通过执行一系列步骤来编排身份验证过程，具体取决于提供的 [authType]。
 *
 * 支持刷新现有访问令牌或使用提供的访问令牌。然后，继续使用 Xbox Live （XBL）、Xbox 安全令牌服务 （XSTS） 进行身份验证，最后访问 Minecraft。
 *
 * 支持验证用户是否拥有游戏，然后创建 [Account] 对象。
 *
 * @param statusUpdate 验证执行到哪个步骤，通过这个进行回调更新
 */
suspend fun microsoftAuthAsync(
    authType: AuthType,
    refreshToken: String,
    accessToken: String = "NULL",
    context: CoroutineContext,
    statusUpdate: (AsyncStatus) -> Unit,
): Account = coroutineScope {
    val (finalAccessToken, newRefreshToken) = when (authType) {
        AuthType.Refresh -> refreshAccessToken(refreshToken, statusUpdate, context)
        else -> Pair(accessToken, refreshToken)
    }

    Logger.debug(TAG, "Authenticating with Xbox Live (XBL)")
    val xblToken = authenticateXBL(finalAccessToken, statusUpdate)
    Logger.debug(TAG, "Authenticating with Xbox Secure Token Service (XSTS)")
    val xstsToken = authenticateXSTS(xblToken.first, xblToken.second, statusUpdate, context)
    Logger.debug(TAG, "Authenticating with Minecraft services")
    val authResponse = authenticateMinecraft(xstsToken, statusUpdate, context)
    Logger.debug(TAG, "Verifying Minecraft ownership")
    verifyGameOwnership(authResponse.accessToken, statusUpdate)

    return@coroutineScope createAccount(authResponse, newRefreshToken, xblToken.second, statusUpdate)
}

/**
 * 校验缓存的 accessToken 是否仍被服务端接受
 * @return false 表示服务端已拒绝该凭据
 */
suspend fun validateAccessToken(account: Account): Boolean = try {
    getPlayerProfile(MINECRAFT_SERVICES_URL, account.accessToken)
    true
} catch (e: AccountLoginException) {
    val apiError = e.error as? LoginError.Api
    if (apiError?.stage == LoginStage.MINECRAFT_PROFILE && apiError.httpStatus in listOf(401, 403, 404)) {
        false
    } else {
        throw e
    }
} catch (e: ResponseException) {
    when (e.response.status.value) {
        401, 403 -> false
        else -> throw e
    }
}

private suspend fun refreshAccessToken(
    refreshToken: String,
    update: (AsyncStatus) -> Unit,
    context: CoroutineContext
): Pair<String, String> {
    update(AsyncStatus.GETTING_ACCESS_TOKEN)

    return withRetry {
        try {
            val response = submitForm<JsonObject>(
                url = "$LIVE_AUTH_URL/oauth20_token.srf",
                parameters = Parameters.build {
                    append("client_id", BuildKeys.OAUTH_CLIENT_ID)
                    append("refresh_token", refreshToken)
                    append("grant_type", "refresh_token")
                },
                context = context
            )
            Pair(
                response["access_token"].text(),
                response["refresh_token"]?.jsonPrimitive?.content ?: refreshToken
            )
        } catch (e: ResponseException) {
            val apiError = e.toAccountLoginException(LoginStage.MICROSOFT_TOKEN).error as LoginError.Api
            if (apiError.response.code == "invalid_grant") {
                throw AccountLoginException(
                    LoginError.CredentialsExpired(
                        stage = LoginStage.MICROSOFT_TOKEN,
                        response = apiError.response
                    ),
                    e
                )
            }
            throw AccountLoginException(apiError, e)
        }
    }
}

private suspend fun authenticateXBL(accessToken: String, update: (AsyncStatus) -> Unit): Pair<String, String> {
    update(AsyncStatus.GETTING_XBL_TOKEN)

    suspend fun requestXblToken(rpsTicket: String): Pair<String, String> {
        val requestBody = XBLRequest(
            properties = XBLProperties(
                authMethod = "RPS",
                siteName = "user.auth.xboxlive.com",
                rpsTicket = rpsTicket
            ),
            relyingParty = "http://auth.xboxlive.com",
            tokenType = "JWT"
        )

        val response = GLOBAL_CLIENT.post("$XBL_AUTH_URL/user/authenticate") {
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }.safeBodyAsJson<JsonObject>()

        //提取uhs
        val uhs = response["DisplayClaims"]?.jsonObject
            ?.get("xui")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("uhs")?.jsonPrimitive
            ?.content ?: throw Exception("Missing uhs in XBL response")

        return Pair(response["Token"].text(), uhs)
    }

    return try {
        withRetry {
            try {
                requestXblToken("d=$accessToken")
            } catch (e: ClientRequestException) {
                // 参考 Wiki：RpsTicket 如遇 400 Bad Request，可尝试去掉 "d=" 前缀重新请求
                // https://zh.minecraft.wiki/w/Tutorial:%E7%BC%96%E5%86%99%E5%90%AF%E5%8A%A8%E5%99%A8#Xbox_Live%E8%BA%AB%E4%BB%BD%E9%AA%8C%E8%AF%81
                if (e.response.status.value == 400) {
                    Logger.warning(TAG, "XBL authentication rejected the d= prefixed RpsTicket, retrying without the prefix")
                    requestXblToken(accessToken)
                } else throw e
            }
        }
    } catch (e: ResponseException) {
        throw e.toAccountLoginException(LoginStage.XBOX_LIVE)
    }
}

private suspend fun authenticateXSTS(
    xblToken: String,
    uhs: String,
    update: (AsyncStatus) -> Unit,
    context: CoroutineContext
): XSTSAuthResult {
    update(AsyncStatus.GETTING_XSTS_TOKEN)

    return withRetry {
        try {
            val response = httpPostJson<JsonObject>(
                url = "$XSTS_AUTH_URL/xsts/authorize",
                body = XSTSRequest(
                    properties = XSTSProperties(
                        sandboxId = "RETAIL",
                        userTokens = listOf(xblToken)
                    ),
                    relyingParty = "rp://api.minecraftservices.com/",
                    tokenType = "JWT"
                ),
                context = context
            )

            XSTSAuthResult(token = response["Token"].text(), uhs = uhs)
        } catch (e: ResponseException) {
            val exception = e.toAccountLoginException(LoginStage.XBOX_SECURITY_TOKEN)
            val apiError = exception.error as LoginError.Api
            Logger.error(
                TAG,
                "XSTS authentication failed: status = ${apiError.httpStatus}, XErr = ${apiError.response.code}, message = ${apiError.response.message}"
            )
            throw exception
        }
    }
}

private suspend fun authenticateMinecraft(
    xstsResult: XSTSAuthResult,
    update: (AsyncStatus) -> Unit,
    context: CoroutineContext
): MinecraftAuthResponse {
    update(AsyncStatus.AUTHENTICATE_MINECRAFT)

    return withRetry {
        try {
            httpPostJson<MinecraftAuthResponse>(
                url = "$MINECRAFT_SERVICES_URL/authentication/login_with_xbox",
                body = mapOf("identityToken" to "XBL3.0 x=${xstsResult.uhs};${xstsResult.token}"),
                context = context
            )
        } catch (e: ResponseException) {
            throw e.toAccountLoginException(LoginStage.MINECRAFT_LOGIN)
        }
    }
}

private suspend fun verifyGameOwnership(accessToken: String, update: (AsyncStatus) -> Unit) {
    update(AsyncStatus.VERIFY_GAME_OWNERSHIP)
    try {
        withRetry {
            val response = GLOBAL_CLIENT.get("$MINECRAFT_SERVICES_URL/entitlements/mcstore") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
            }
            if (response.safeBodyAsJson<JsonObject>()["items"]?.jsonArray?.isEmpty() != false) {
                throw AccountLoginException(LoginError.GameNotOwned())
            }
        }
    } catch (e: ResponseException) {
        throw e.toAccountLoginException(LoginStage.MINECRAFT_ENTITLEMENTS)
    }
}

private suspend fun createAccount(
    authResponse: MinecraftAuthResponse,
    refreshToken: String,
    uhs: String,
    statusUpdate: (AsyncStatus) -> Unit
): Account {
    statusUpdate(AsyncStatus.GETTING_PLAYER_PROFILE)

    val profile = getPlayerProfile(
        apiUrl = MINECRAFT_SERVICES_URL,
        accessToken = authResponse.accessToken
    )

    val profileId = profile.id
    //避免同一个账号反复添加
    val account = AccountsManager.loadFromProfileID(profileId, AccountType.MICROSOFT.tag) ?: Account()

    return account.apply {
        this.username = profile.name
        this.accessToken = authResponse.accessToken
        this.expiresAt = System.currentTimeMillis() + authResponse.expiresIn * 1000
        this.accountType = AccountType.MICROSOFT.tag
        this.clientToken = BuildKeys.LAUNCHER_NAME.toUuidStr().replace("-", "")
        this.profileId = profileId
        this.refreshToken = refreshToken.ifEmpty { "None" }
        this.xUid = uhs
        this.skinModelType = profile.skins.findUsing()?.getSkinModel() ?: SkinModelType.NONE
    }
}

private fun JsonElement?.text() = this?.jsonPrimitive?.content.orEmpty()

private suspend fun <T> withRetry(
    maxRetries: Int = 3,
    initialDelay: Long = 1000,
    maxDelay: Long = 10_000,
    block: suspend () -> T
): T = withNetworkRetry(
    "MicrosoftAuthenticator", maxRetries, initialDelay, maxDelay, block
)