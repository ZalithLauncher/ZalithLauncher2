/*
 * Plag Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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
 */

package com.movtery.zalithlauncher.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

private const val MAX_CRASH_ANALYSIS_BYTES = 1_500_000L

private data class CrashEvidence(
    val lineNumber: Int,
    val text: String
)

private data class CrashRule(
    val pattern: Regex,
    val title: String,
    val explanation: String
)

private data class CrashDiagnosis(
    val title: String,
    val explanation: String,
    val evidence: List<CrashEvidence>
)

private val crashRules = listOf(
    CrashRule(
        Regex("OutOfMemoryError|Could not reserve enough space|Requested array size exceeds VM limit", RegexOption.IGNORE_CASE),
        "Possível falta de memória",
        "O log registra uma falha de alocação de memória. Reduza a carga de mods, shaders ou texturas e confira a memória reservada para o Java."
    ),
    CrashRule(
        Regex("MixinApplyError|Mixin apply failed|InvalidInjectionException|InjectionError|MixinTransformerError", RegexOption.IGNORE_CASE),
        "Conflito ou incompatibilidade de Mixin",
        "Um Mixin não conseguiu modificar uma classe. Verifique a compatibilidade dos mods com a versão do Minecraft, o loader e entre si."
    ),
    CrashRule(
        Regex("NoClassDefFoundError|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError", RegexOption.IGNORE_CASE),
        "Classe, método ou dependência ausente",
        "O jogo tentou usar uma classe ou membro que não está disponível. Isso costuma indicar dependência ausente ou mods de versões diferentes."
    ),
    CrashRule(
        Regex("ModResolutionException|depends on .* which is missing|requires .* but .* is present|Incompatible mod set", RegexOption.IGNORE_CASE),
        "Dependência de mod incompatível",
        "O carregador encontrou uma dependência ausente ou uma combinação de versões incompatível. Confira as dependências e versões exigidas."
    ),
    CrashRule(
        Regex("ZipException|Invalid or corrupt jarfile|Zip END header not found|invalid LOC header", RegexOption.IGNORE_CASE),
        "Arquivo JAR ou ZIP inválido",
        "O log aponta um arquivo compactado ilegível. Reinstale o mod, biblioteca ou arquivo indicado e evite reutilizar um download incompleto."
    ),
    CrashRule(
        Regex("UnsupportedClassVersionError|class file version", RegexOption.IGNORE_CASE),
        "Versão do Java incompatível",
        "Uma biblioteca foi compilada para uma versão de Java diferente da que está executando o jogo. Ajuste o runtime Java da versão instalada."
    ),
    CrashRule(
        Regex("No space left on device|ENOSPC|not enough space", RegexOption.IGNORE_CASE),
        "Armazenamento insuficiente",
        "O sistema não conseguiu gravar um arquivo por falta de espaço. Libere armazenamento e tente novamente."
    ),
    CrashRule(
        Regex("GLFWError|OpenGL error|EGL_BAD|Failed to create .*context|Could not initialize.*(OpenGL|GL)", RegexOption.IGNORE_CASE),
        "Falha no ambiente gráfico",
        "O log contém uma falha relacionada ao OpenGL, EGL ou à criação do contexto gráfico. Verifique renderer, driver e compatibilidade do shader."
    )
)

private fun readCrashLogTail(file: File): String {
    if (!file.isFile) return ""
    RandomAccessFile(file, "r").use { raf ->
        val length = raf.length()
        val start = (length - MAX_CRASH_ANALYSIS_BYTES).coerceAtLeast(0L)
        raf.seek(start)
        val bytes = ByteArray((length - start).toInt())
        raf.readFully(bytes)
        val text = String(bytes, Charsets.UTF_8).trimStart('\uFFFD')
        if (start == 0L) return text
        val firstNewline = text.indexOf('\n')
        return if (firstNewline >= 0 && firstNewline < text.lastIndex) text.substring(firstNewline + 1) else text
    }
}

private fun analyzeCrashLog(file: File): CrashDiagnosis {
    val logText = runCatching { readCrashLogTail(file) }.getOrDefault("")
    if (logText.isBlank()) {
        return CrashDiagnosis(
            title = "Não foi possível ler o log do crash",
            explanation = "O arquivo de log não existe, está vazio ou não pôde ser lido. O código de saída, sozinho, não revela a causa.",
            evidence = emptyList()
        )
    }

    val lines = logText.lineSequence().toList()
    val matches = crashRules.mapNotNull { rule ->
        lines.withIndex().lastOrNull { (_, line) -> rule.pattern.containsMatchIn(line) }?.let { indexed ->
            rule to CrashEvidence(
                lineNumber = indexed.index + 1,
                text = indexed.value.trim().take(360)
            )
        }
    }

    if (matches.isNotEmpty()) {
        val primary = matches.first()
        val evidence = matches.map { it.second }.distinctBy { it.text }.take(4)
        return CrashDiagnosis(
            title = primary.first.title,
            explanation = primary.first.explanation,
            evidence = evidence
        )
    }

    val exitLine = lines.withIndex().lastOrNull { (_, line) ->
        line.contains("JVM exited with code", ignoreCase = true)
    }
    val genericEvidence = exitLine?.let {
        listOf(CrashEvidence(it.index + 1, it.value.trim().take(360)))
    }.orEmpty()

    return CrashDiagnosis(
        title = "Causa ainda inconclusiva",
        explanation = if (exitLine != null) {
            "O código de saída da JVM é apenas o resultado do encerramento, não a causa. Não encontrei neste trecho uma exceção ou erro específico que permita apontar um responsável com segurança. Veja as linhas anteriores do log completo."
        } else {
            "Não encontrei um padrão de erro conhecido no trecho analisado. Isso não prova que o jogo esteja sem problemas; a causa pode estar em outra parte do log ou em um arquivo separado."
        },
        evidence = genericEvidence
    )
}

/**
 * PlagAI reads the actual crash log locally and only reports causes supported by matching log lines.
 * It does not send the file to a server and does not guess from the JVM exit code alone.
 */
@Composable
fun PlagAiCrashAssistant(logFile: File) {
    var diagnosis by remember(logFile.absolutePath) { mutableStateOf<CrashDiagnosis?>(null) }

    LaunchedEffect(logFile.absolutePath) {
        diagnosis = withContext(Dispatchers.IO) { analyzeCrashLog(logFile) }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "PlagAI · Assistente de crash",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Análise local do arquivo de log",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val result = diagnosis
            if (result == null) {
                Text(
                    text = "Lendo o log e procurando evidências…",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Diagnóstico provável", style = MaterialTheme.typography.labelMedium)
                        Text(result.title, style = MaterialTheme.typography.titleSmall)
                        Text(result.explanation, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (result.evidence.isNotEmpty()) {
                    Text("Evidências encontradas", style = MaterialTheme.typography.labelMedium)
                    result.evidence.forEach { evidence ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                text = "Linha " + evidence.lineNumber + ": " + evidence.text,
                                modifier = Modifier.padding(9.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Text(
                    text = "A análise usa até 1,5 MB do final do arquivo. Um diagnóstico inconclusivo é preferível a inventar uma causa.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
