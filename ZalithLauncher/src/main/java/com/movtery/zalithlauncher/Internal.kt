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

package com.movtery.zalithlauncher

import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.URL_PROJECT_INFO
import com.movtery.zalithlauncher.path.URL_PROJECT_INFO_GITEE
import com.movtery.zalithlauncher.path.URL_PROJECT_INFO_MIAWA
import com.movtery.zalithlauncher.upgrade.GithubContentApi
import com.movtery.zalithlauncher.utils.isChinaMainland
import com.movtery.zalithlauncher.utils.network.NamedTextSource
import com.movtery.zalithlauncher.utils.network.safeBodyAsJson
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import com.movtery.zalithlauncher.utils.network.withRetry
import com.movtery.zalithlauncher.utils.string.decodeBase64
import io.ktor.client.request.*

private val encoded = byteArrayOf(90, 97, 108, 105, 116, 104, 32, 76, 97, 117, 110, 99, 104, 101, 114)
fun launcherName(): String = String(encoded, Charsets.UTF_8)

/** Zalith-Info 仓库文件的数据源 */
fun projectInfoSources(
    path: String,
    mainland: Boolean = isChinaMainland()
): List<NamedTextSource> {
    // 镜像直接提供文件本体
    val mirrors = listOf(
        source("miawa") { GLOBAL_CLIENT.get("$URL_PROJECT_INFO_MIAWA/$path").safeBodyAsText() },
        source("gitee") { GLOBAL_CLIENT.get("$URL_PROJECT_INFO_GITEE/$path").safeBodyAsText() }
    )
    // GitHub 经 Contents API 取回，文件内容以 base64 包装
    val github = source("github") {
        val api = GLOBAL_CLIENT.get("$URL_PROJECT_INFO/$path").safeBodyAsJson<GithubContentApi>()
        decodeBase64(api.content)
    }
    return if (mainland) {
        mirrors + github
    } else {
        listOf(github) + mirrors.reversed()
    }
}

private fun source(name: String, fetch: suspend () -> String) = NamedTextSource(name) {
    withRetry(logTag = "ProjectInfo-$name", maxRetries = 2) { fetch() }
}
