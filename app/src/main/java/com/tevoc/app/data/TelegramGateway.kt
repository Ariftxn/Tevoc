package com.tevoc.app.data

/**
 * Integration boundary for Telegram TDLib.
 * A real implementation must be supplied with the official TDLib Android/JNI build.
 * No fake network success is returned by this interface.
 */
interface TelegramGateway {
    suspend fun requestLoginCode(phoneNumber: String): Result<Unit>
    suspend fun submitCode(code: String): Result<Unit>
    suspend fun submitPassword(password: String): Result<Unit>
    suspend fun loadChats(): Result<List<TelegramChat>>
    suspend fun sendVoice(chatId: Long, localMp3Path: String): Result<Unit>
}

data class TelegramChat(
    val id: Long,
    val title: String,
    val subtitle: String = "",
    val kind: ChatKind
)

enum class ChatKind { PRIVATE, GROUP, CHANNEL }
