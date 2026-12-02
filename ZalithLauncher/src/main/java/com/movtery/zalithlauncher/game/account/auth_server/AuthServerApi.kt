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

package com.movtery.zalithlauncher.game.account.auth_server

import android.content.Context
import com.google.gson.Gson
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountLoginException
import com.movtery.zalithlauncher.game.account.LoginError
import com.movtery.zalithlauncher.game.account.LoginStage
import com.movtery.zalithlauncher.game.account.auth_server.models.AuthRequest
import com.movtery.zalithlauncher.game.account.auth_server.models.AuthResult
import com.movtery.zalithlauncher.game.account.auth_server.models.Refresh
import com.movtery.zalithlauncher.game.account.parseLoginApiError
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.utils.network.safeBodyAsJson
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import com.movtery.zalithlauncher.utils.string.toUuidStr
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.*

class AuthServerApi(private var baseUrl: String) {
    fun formatUrl(baseUrl: String): String {
        var url = baseUrl
        if (baseUrl.endsWith("/")) {
            url = baseUrl.dropLast(1)
        }
        return url
    }

    init {
        baseUrl = formatUrl(baseUrl)
    }

    @Throws(IOException::class)
    suspend fun authenticate(context: Context, userName: String, password: String): AuthResult {
        requireBaseUrl(context)

        val authRequest = AuthRequest(
            username = userName,
            password = password,
            agent = AuthRequest.Agent(
                name = "Minecraft",
                version = 1
            ),
            requestUser = true,
            clientToken = BuildKeys.LAUNCHER_NAME.toUuidStr().replace("-", "")
        )

        return requestAuth(
            data = Gson().toJson(authRequest),
            url = "/authserver/authenticate",
            stage = LoginStage.AUTH_SERVER_AUTHENTICATE
        )
    }

    @Throws(IOException::class)
    suspend fun login(
        context: Context,
        userName: String,
        password: String,
        onSuccess: suspend (AuthResult) -> Unit = {},
        onFailed: suspend (th: Throwable) -> Unit = {}
    ) {
        try {
            onSuccess(authenticate(context, userName, password))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailed(e)
        }
    }

    @Throws(IOException::class)
    suspend fun refreshToken(context: Context, account: Account, select: Boolean): AuthResult {
        requireBaseUrl(context)

        val refresh = Refresh(
            clientToken = account.clientToken,
            accessToken = account.accessToken
        )

        if (select) {
            refresh.selectedProfile = Refresh.SelectedProfile(
                name = account.username,
                id = account.profileId
            )
        }

        return requestAuth(
            data = Gson().toJson(refresh),
            url = "/authserver/refresh",
            stage = LoginStage.AUTH_SERVER_REFRESH
        )
    }

    @Throws(IOException::class)
    suspend fun refresh(
        context: Context,
        account: Account,
        select: Boolean,
        onSuccess: suspend (AuthResult) -> Unit = {},
        onFailed: suspend (th: Throwable) -> Unit = {}
    ) {
        try {
            onSuccess(refreshToken(context, account, select))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailed(e)
        }
    }

    /**
     * 校验缓存的 accessToken 是否仍被服务端接受
     * @returm false 表示服务端已拒绝该凭据
     */
    @Throws(IOException::class)
    suspend fun validate(context: Context, account: Account): Boolean {
        requireBaseUrl(context)

        return withContext(Dispatchers.IO) {
            val response = GLOBAL_CLIENT.post("$baseUrl/authserver/validate") {
                contentType(ContentType.Application.Json)
                expectSuccess = false
                setBody(
                    Gson().toJson(
                        Refresh(
                            clientToken = account.clientToken,
                            accessToken = account.accessToken
                        )
                    )
                )
            }
            when {
                response.status.isSuccess() -> true
                response.status.value == 403 -> false
                else -> throw AccountLoginException(
                    LoginError.Api(
                        stage = LoginStage.AUTH_SERVER_VALIDATE,
                        httpStatus = response.status.value,
                        response = parseLoginApiError(response.safeBodyAsText())
                    )
                )
            }
        }
    }

    private fun requireBaseUrl(context: Context) {
        if (Objects.isNull(baseUrl)) {
            throw ResponseException(context.getString(R.string.account_other_login_baseurl_not_set))
        }
    }

    private suspend fun requestAuth(
        data: String,
        url: String,
        stage: LoginStage
    ): AuthResult = withContext(Dispatchers.IO) {
        val response = GLOBAL_CLIENT.post(baseUrl + url) {
            contentType(ContentType.Application.Json)
            expectSuccess = false
            setBody(data)
        }
        if (response.status.isSuccess()) {
            response.safeBodyAsJson()
        } else {
            throw AccountLoginException(
                LoginError.Api(
                    stage = stage,
                    httpStatus = response.status.value,
                    response = parseLoginApiError(response.safeBodyAsText())
                )
            )
        }
    }
}

suspend fun getAuthServeInfo(url: String): String? = withContext(Dispatchers.IO) {
    val response = GLOBAL_CLIENT.get(url)
    if (response.status == HttpStatusCode.OK) {
        response.safeBodyAsText()
    } else {
        null
    }
}