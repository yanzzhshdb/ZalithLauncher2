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

package com.movtery.zalithlauncher.ui.screens.main.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ai.AiChatSession
import com.movtery.zalithlauncher.ai.AiContextBuilder
import com.movtery.zalithlauncher.ai.AiMessage
import com.movtery.zalithlauncher.ai.AiSettings
import com.movtery.zalithlauncher.ai.AxAiClient
import com.movtery.zalithlauncher.ui.theme.NorxAccentStripe
import com.movtery.zalithlauncher.ui.theme.NorxTokens
import com.movtery.zalithlauncher.ui.theme.norxCardBorder
import com.movtery.zalithlauncher.ui.theme.norxPanelColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * 内置 AI 聊天面板
 *
 * 可直接嵌入设置页，也可以由崩溃页跳转过来自动发起分析
 */
@Composable
fun AiChatPanel(
    modifier: Modifier = Modifier,
    versionName: String? = null,
    crashLogPath: String? = null,
    crashMessage: String? = null,
    initialPrompt: String? = null,
    autoAnalyze: Boolean = false,
    onBusyChanged: (Boolean) -> Unit = {}
) {
    val messages by AiChatSession.messages.collectAsState()
    val busy by AiChatSession.busy.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var includeContext by remember { mutableStateOf(AiSettings.includeMods.getValue()) }
    var autoStarted by remember { mutableStateOf(false) }

    val resolvedVersion = remember(versionName) { AiContextBuilder.resolveVersion(versionName) }
    val modsCount = remember(resolvedVersion) {
        resolvedVersion?.let { AiContextBuilder.listMods(it).size } ?: 0
    }
    val fpsPrompt = stringResource(R.string.ai_chip_fps)
    val modPrompt = stringResource(R.string.ai_chip_mods)
    val rendererPrompt = stringResource(R.string.ai_chip_renderer)

    LaunchedEffect(busy) { onBusyChanged(busy) }

    LaunchedEffect(Unit) {
        if (autoStarted) return@LaunchedEffect
        autoStarted = true
        when {
            autoAnalyze -> AiChatSession.analyzeCrash(
                versionName = versionName,
                logFile = crashLogPath?.let(::File)
                    ?: resolvedVersion?.getLatestLog(),
                crashMessage = crashMessage
            )
            !initialPrompt.isNullOrBlank() -> AiChatSession.send(
                userText = initialPrompt,
                versionName = versionName,
                includeContext = includeContext
            )
        }
    }

    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun analyzeCrash() {
        scope.launch {
            AiChatSession.analyzeCrash(
                versionName = versionName,
                logFile = resolvedVersion?.getLatestLog()
            )
        }
    }

    fun submit(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || busy) return
        input = ""
        scope.launch {
            AiChatSession.send(
                userText = trimmed,
                versionName = versionName,
                includeContext = includeContext
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(all = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    WelcomeCard(
                        versionName = resolvedVersion?.getVersionName(),
                        modsCount = modsCount
                    )
                }
                item {
                    SuggestionRow(
                        onPick = { suggestion ->
                            when (suggestion) {
                                Suggestion.Crash -> analyzeCrash()
                                Suggestion.Lag -> submit(fpsPrompt)
                                Suggestion.Mods -> submit(modPrompt)
                                Suggestion.Renderer -> submit(rendererPrompt)
                            }
                        }
                    )
                }
            }

            items(messages) { message ->
                MessageBubble(message)
            }

            if (busy) {
                item { ThinkingRow() }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = includeContext,
                    onClick = {
                        includeContext = !includeContext
                        AiSettings.includeMods.save(includeContext)
                    },
                    shape = RoundedCornerShape(NorxTokens.ChipCorner),
                    label = {
                        Text(
                            text = stringResource(R.string.ai_context_chip),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
                FilterChip(
                    selected = false,
                    onClick = { analyzeCrash() },
                    shape = RoundedCornerShape(NorxTokens.ChipCorner),
                    label = {
                        Text(
                            text = stringResource(R.string.ai_chip_crash),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
                FilterChip(
                    selected = false,
                    onClick = { submit(fpsPrompt) },
                    shape = RoundedCornerShape(NorxTokens.ChipCorner),
                    label = {
                        Text(
                            text = stringResource(R.string.ai_chip_fps_title),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    modifier = Modifier.weight(1f),
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ai_input_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(NorxTokens.FieldCorner)
                )
                IconButton(
                    onClick = { submit(input) },
                    enabled = !busy && input.isNotBlank()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_send_filled),
                        contentDescription = stringResource(R.string.ai_send)
                    )
                }
            }
        }
    }
}

/** 去掉 Markdown 记号，模型返回的星号与井号在纯文本气泡里只会碍眼 */
private fun String.toReadableText(): String = this
    .replace(Regex("\\*\\*(.+?)\\*\\*")) { it.groupValues[1] }
    .replace(Regex("__(.+?)__")) { it.groupValues[1] }
    .replace(Regex("`([^`]+)`")) { it.groupValues[1] }
    .replace(Regex("(?m)^#{1,6}\\s*"), "")
    .replace(Regex("(?m)^\\s*[-*]\\s+"), "\u2022 ")

/** 空会话时给出的快捷提问 */
private enum class Suggestion { Crash, Lag, Mods, Renderer }

@Composable
private fun SuggestionRow(onPick: (Suggestion) -> Unit) {
    val chips = listOf(
        Suggestion.Crash to stringResource(R.string.ai_chip_crash),
        Suggestion.Lag to stringResource(R.string.ai_chip_fps_title),
        Suggestion.Mods to stringResource(R.string.ai_chip_mods_title),
        Suggestion.Renderer to stringResource(R.string.ai_chip_renderer_title)
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.ai_suggestions_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { (suggestion, label) ->
                Surface(
                    onClick = { onPick(suggestion) },
                    shape = RoundedCornerShape(NorxTokens.ChipCorner),
                    color = norxPanelColor(elevated = true),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = norxCardBorder()
                ) {
                    Text(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ThinkingRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(
            text = stringResource(R.string.ai_thinking),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WelcomeCard(versionName: String?, modsCount: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NorxTokens.CardCorner),
        color = norxPanelColor(elevated = true),
        contentColor = onCardColor(),
        border = norxCardBorder()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            NorxAccentStripe(modifier = Modifier.fillMaxHeight())
            Column(
                modifier = Modifier.padding(all = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_welcome_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.ai_welcome_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.ai_model_chip, AxAiClient.MODEL_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (versionName != null) {
                    Text(
                        text = stringResource(R.string.ai_context_info, versionName, modsCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: AiMessage) {
    val isUser = message.role == AiMessage.Role.USER
    val isSystem = message.role == AiMessage.Role.SYSTEM
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.timestamp) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }

    val container = when {
        isSystem -> MaterialTheme.colorScheme.secondaryContainer
        message.isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primary
        else -> norxPanelColor(elevated = true)
    }
    val content = when {
        isSystem -> MaterialTheme.colorScheme.onSecondaryContainer
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        isUser -> MaterialTheme.colorScheme.onPrimary
        else -> onCardColor()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp),
            shape = RoundedCornerShape(
                topStart = NorxTokens.CardCorner,
                topEnd = NorxTokens.CardCorner,
                bottomStart = if (isUser) NorxTokens.CardCorner else 4.dp,
                bottomEnd = if (isUser) 4.dp else NorxTokens.CardCorner
            ),
            color = container,
            contentColor = content,
            border = if (isUser || isSystem || message.isError) null else norxCardBorder()
        ) {
            Text(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                text = if (message.role == AiMessage.Role.ASSISTANT && !message.isError) {
                    message.text.toReadableText()
                } else {
                    message.text
                },
                style = MaterialTheme.typography.bodySmall
            )
        }

        AnimatedVisibility(
            visible = message.role == AiMessage.Role.ASSISTANT && !message.isError,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    modifier = Modifier.size(30.dp),
                    onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        copied = true
                    }
                ) {
                    Icon(
                        modifier = Modifier.size(15.dp),
                        painter = painterResource(
                            if (copied) R.drawable.ic_check else R.drawable.ic_content_copy_filled
                        ),
                        contentDescription = stringResource(
                            if (copied) R.string.ai_copied else R.string.ai_copy
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (copied) {
                    Text(
                        text = stringResource(R.string.ai_copied),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
