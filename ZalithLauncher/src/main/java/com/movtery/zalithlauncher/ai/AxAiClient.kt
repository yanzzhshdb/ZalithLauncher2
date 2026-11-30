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

package com.movtery.zalithlauncher.ai

import com.google.gson.Gson
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.utils.logging.Logger
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * AI 客户端
 *
 * 请求发往 Norx AI 网关，密钥在构建时注入（`AX_AI_KEY`），不在运行时读取，
 * 也不会写进日志：出错时只记录异常类型。
 */
object AxAiClient {
    private const val TAG = "AxAiClient"
    private const val ENDPOINT = "https://api.dinonic.web.id/ai/gpt"

    /** 网关当前使用的模型，仅用于界面展示 */
    const val MODEL_NAME = "Nemotron 3 Ultra"

    /**
     * 提示词上限。接口走 URL 查询参数，网关对超长请求会直接拒绝
     */
    const val MAX_PROMPT_CHARS = 1600

    private val gson = Gson()

    sealed interface AiResult {
        data class Success(val text: String, val model: String) : AiResult
        data class Failure(val message: String) : AiResult
        data object Maintenance : AiResult
    }

    private data class ApiResponse(
        val status: Boolean?,
        val result: String?,
        val error: String?,
        val msg: String?
    )

    suspend fun ask(prompt: String): AiResult = withContext(Dispatchers.IO) {
        if (!AiAssistant.isAvailable()) return@withContext AiResult.Maintenance

        val key = BuildKeys.AX_AI_KEY
        if (key.isBlank()) return@withContext AiResult.Failure("Kunci API belum dipasang di build ini")

        val trimmed = prompt.trim().take(MAX_PROMPT_CHARS)
        if (trimmed.isBlank()) return@withContext AiResult.Failure("Pertanyaan masih kosong")

        runCatching {
            val body = GLOBAL_CLIENT.get(ENDPOINT) {
                parameter("prompt", trimmed)
                parameter("apikey", key)
                timeout { requestTimeoutMillis = 120_000 }
            }.bodyAsText()
            parse(body)
        }.getOrElse { throwable ->
            //只记录异常类型，避免把提示词或地址写进日志
            Logger.error(TAG, "Failed to ask AI: ${throwable.javaClass.simpleName}")
            AiResult.Failure(describeFailure(throwable))
        }
    }

    private fun parse(body: String): AiResult {
        val parsed = runCatching { gson.fromJson(body, ApiResponse::class.java) }.getOrNull()
            ?: return AiResult.Failure("Jawaban AI tidak bisa dibaca")
        if (parsed.status == false) {
            val reason = parsed.error ?: parsed.msg
            return AiResult.Failure(
                when {
                    reason.isNullOrBlank() -> "AI gagal menjawab"
                    reason.contains("API key", ignoreCase = true) ->
                        "Kunci API AI ditolak, hubungi pembuat build"
                    else -> reason
                }
            )
        }
        val text = parsed.result?.trim().orEmpty()
        return if (text.isBlank()) {
            AiResult.Failure(parsed.error ?: parsed.msg ?: "AI mengembalikan jawaban kosong")
        } else {
            AiResult.Success(text, MODEL_NAME)
        }
    }

    private suspend fun describeFailure(throwable: Throwable): String = when {
        throwable is ResponseException -> {
            val status = throwable.response.status.value
            // 网关会把上游模型的失败原因放在 error 字段里
            val gatewayError = runCatching {
                gson.fromJson(throwable.response.bodyAsText(), ApiResponse::class.java)
                    ?.let { it.error ?: it.msg }
            }.getOrNull()
            val keyRejected = status == 401 || (
                status == 403 && gatewayError?.contains("api key", ignoreCase = true) == true
            )
            when {
                keyRejected -> "Kunci API AI ditolak, hubungi pembuat build"
                status == 429 -> "Terlalu banyak permintaan, tunggu sebentar lalu coba lagi"
                status == 404 -> "Endpoint AI tidak ditemukan"
                status == 414 -> "Pertanyaan terlalu panjang, coba lebih singkat"
                status in 500..599 -> gatewayError ?: "Server AI sedang bermasalah, coba lagi nanti"
                else -> gatewayError ?: "Permintaan ditolak server AI (HTTP $status)"
            }
        }
        throwable is SocketTimeoutException -> "AI terlalu lama menjawab, coba lagi"
        throwable is UnknownHostException -> "Tidak ada koneksi internet"
        else -> throwable.message ?: "Gagal menghubungi AI"
    }
}
