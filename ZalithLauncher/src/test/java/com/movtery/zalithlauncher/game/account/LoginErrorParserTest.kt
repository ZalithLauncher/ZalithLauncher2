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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginErrorParserTest {
    @Test
    fun `XSTS response keeps its service message and diagnostic fields`() {
        val response = parseLoginApiError(
            """{"Identity":"0","XErr":2148916238,"Message":"Family settings required","Redirect":"https://start.ui.xboxlive.com/AddChildToFamily"}"""
        )
        val error = LoginError.Api(LoginStage.XBOX_SECURITY_TOKEN, 401, response)

        assertEquals("2148916238", response.code)
        assertEquals("Family settings required", response.message)
        assertEquals("https://start.ui.xboxlive.com/AddChildToFamily", response.redirect)
        assertEquals("0", response.identity)
        assertEquals(LoginFailureReason.XBOX_CHILD_ACCOUNT, error.reason)
    }

    @Test
    fun `documented XSTS account codes have specific reasons`() {
        val expected = mapOf(
            "2148916227" to LoginFailureReason.XBOX_BANNED,
            "2148916229" to LoginFailureReason.XBOX_RESTRICTED,
            "2148916233" to LoginFailureReason.XBOX_PROFILE_MISSING,
            "2148916234" to LoginFailureReason.XBOX_TERMS_NOT_ACCEPTED,
            "2148916235" to LoginFailureReason.XBOX_REGION_UNAVAILABLE,
            "2148916236" to LoginFailureReason.XBOX_ADULT_VERIFICATION_REQUIRED,
            "2148916237" to LoginFailureReason.XBOX_ADULT_VERIFICATION_REQUIRED,
            "2148916238" to LoginFailureReason.XBOX_CHILD_ACCOUNT,
            "2148916262" to LoginFailureReason.UNKNOWN
        )

        expected.forEach { (code, reason) ->
            val error = LoginError.Api(
                LoginStage.XBOX_SECURITY_TOKEN,
                401,
                LoginApiError(code = code)
            )
            assertEquals(code, reason, error.reason)
        }
    }

    @Test
    fun `OAuth response keeps user description and support identifiers`() {
        val response = parseLoginApiError(
            """{"error":"authorization_declined","error_description":"The user denied access.","suberror":"cancelled","error_codes":[50000,50001],"timestamp":"2026-01-01 00:00:00Z","trace_id":"trace","correlation_id":"correlation","error_uri":"https://login.microsoftonline.com/error"}"""
        )
        val error = LoginError.Api(LoginStage.MICROSOFT_TOKEN, 400, response)

        assertEquals("The user denied access.", response.message)
        assertEquals(listOf("50000", "50001"), response.errorCodes)
        assertEquals("cancelled", response.suberror)
        assertEquals("trace", response.traceId)
        assertEquals("correlation", response.correlationId)
        assertEquals(LoginFailureReason.MICROSOFT_AUTHORIZATION_DECLINED, error.reason)
    }

    @Test
    fun `Minecraft account suspension is read from details`() {
        val response = parseLoginApiError(
            """{"path":"/authentication/login_with_xbox","details":{"reason":"ACCOUNT_SUSPENDED"},"errorMessage":"Your account has been suspended. Please contact customer service."}"""
        )
        val error = LoginError.Api(LoginStage.MINECRAFT_LOGIN, 403, response)

        assertEquals("ACCOUNT_SUSPENDED", response.detailReason)
        assertEquals("/authentication/login_with_xbox", response.path)
        assertEquals(LoginFailureReason.MINECRAFT_ACCOUNT_SUSPENDED, error.reason)
    }

    @Test
    fun `Yggdrasil response keeps error cause and user message`() {
        val response = parseLoginApiError(
            """{"error":"ForbiddenOperationException","cause":"UserMigratedException","errorMessage":"Invalid credentials. Account migrated, use email as username."}"""
        )
        val error = LoginError.Api(LoginStage.AUTH_SERVER_AUTHENTICATE, 403, response)

        assertEquals("ForbiddenOperationException", response.code)
        assertEquals("UserMigratedException", response.cause)
        assertEquals("Invalid credentials. Account migrated, use email as username.", response.message)
        assertEquals(LoginFailureReason.YGGDRASIL_ACCOUNT_MIGRATED, error.reason)
    }

    @Test
    fun `plain 403 is not guessed to be an IP ban`() {
        val response = parseLoginApiError(
            """{"path":"/authentication/login_with_xbox","error":"FORBIDDEN","errorMessage":"Request blocked by service policy."}"""
        )
        val error = LoginError.Api(LoginStage.MINECRAFT_LOGIN, 403, response)

        assertEquals("Request blocked by service policy.", response.message)
        assertEquals(LoginFailureReason.UNKNOWN, error.reason)
    }

    @Test
    fun `sensitive response fields are excluded from the display model`() {
        val response = parseLoginApiError(
            """{"error":"invalid_grant","error_description":"Credentials expired","access_token":"access-secret","refresh_token":"refresh-secret","device_code":"device-secret","user_code":"user-secret","username":"user@example.com","password":"password-secret"}"""
        )

        assertEquals(LoginApiError(code = "invalid_grant", message = "Credentials expired"), response)
    }

    @Test
    fun `non JSON response does not invent a server message`() {
        val response = parseLoginApiError("<html>Bad gateway</html>")

        assertNull(response.code)
        assertNull(response.message)
        assertEquals(LoginApiError(), response)
    }
}
