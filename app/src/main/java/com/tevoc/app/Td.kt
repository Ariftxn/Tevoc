package com.tevoc.app

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.thread

object Td {
    var auth by mutableStateOf("init")
    var error by mutableStateOf("")
    var sendStatus by mutableStateOf("")
    var sending by mutableStateOf(false)
    val titles = mutableStateMapOf<Long, String>()
    val order = mutableStateMapOf<Long, Long>()
    val archive = mutableStateMapOf<Long, Long>()
    val previews = mutableStateMapOf<Long, String>()
    val unread = mutableStateMapOf<Long, Int>()
    var chatStatus by mutableStateOf("")
    var connected by mutableStateOf(false)
    private var client: Client? = null
    private val converter = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val ready = HashMap<String, Int>()  // converted file -> duration; converter thread only
    private var pending = 0L
    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("tevoc", null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder("tevoc", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    private fun prefs() = app.getSharedPreferences("api", Context.MODE_PRIVATE)

    fun saveApi(context: Context, id: String, hash: String) {
        app = context.applicationContext
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = c.iv + c.doFinal("$id:$hash".toByteArray())
        prefs().edit().putString("data", Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        start(app)
    }

    private fun loadApi(): Pair<Int, String>? = runCatching {
        val data = Base64.decode(prefs().getString("data", null)!!, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        val (id, hash) = String(c.doFinal(data, 12, data.size - 12)).split(":", limit = 2)
        id.toInt() to hash
    }.getOrNull()

    fun start(context: Context) {
        app = context.applicationContext
        if (client != null) { if (auth == "params") parameters(); return }
        if (loadApi() == null) return
        Client.execute(TdApi.SetLogVerbosityLevel(0))
        client = Client.create({ update -> main.post { handle(update) } }, null, null)
    }

    fun send(query: TdApi.Function<*>, done: (TdApi.Object) -> Unit = {}) {
        error = ""
        client?.send(query) { result ->
            main.post {
                if (result is TdApi.Error) error = result.message
                done(result)
            }
        }
    }

    private fun parameters() {
        val (id, hash) = loadApi() ?: return
        send(TdApi.SetTdlibParameters(false, app.filesDir.resolve("tdlib").path,
            app.filesDir.resolve("tdfiles").path, ByteArray(0), true, true, true, false,
            id, hash, "id", Build.MODEL, Build.VERSION.RELEASE, "0.1.0"))
    }

    /** Loads every page of the main and archived lists; TDLib answers 404 when a list is complete. */
    fun loadChats() {
        chatStatus = "Memuat chat…"
        load(TdApi.ChatListMain()) { load(TdApi.ChatListArchive()) { chatStatus = "Semua chat sudah dimuat" } }
    }

    private fun load(list: TdApi.ChatList, done: () -> Unit) {
        send(TdApi.LoadChats(list, 100)) {
            if (it !is TdApi.Error) load(list, done)
            else if (it.code == 404) { error = ""; done() }
            else chatStatus = "Gagal memuat chat"
        }
    }

    fun foreground(active: Boolean) {
        val c = client ?: return
        c.send(TdApi.SetOption("online", TdApi.OptionValueBoolean(active))) {}
        // Makes TDLib reopen connections that died while the app was in the background
        if (active) c.send(TdApi.SetNetworkType(TdApi.NetworkTypeWiFi())) {}
    }

    private fun last(id: Long, m: TdApi.Message?) {
        if (m == null) { previews.remove(id); return }
        previews[id] = when (val content = m.content) {
            is TdApi.MessageText -> content.text.text.take(80)
            is TdApi.MessagePhoto -> "📷 Foto"
            is TdApi.MessageVoiceNote -> "🎤 Voice"
            is TdApi.MessageVideo -> "Video"
            is TdApi.MessageSticker -> "Stiker"
            is TdApi.MessageDocument -> "Dokumen"
            else -> "Pesan"
        }
    }

    private fun position(id: Long, p: TdApi.ChatPosition) {
        if (p.list is TdApi.ChatListMain) order[id] = p.order
        if (p.list is TdApi.ChatListArchive) archive[id] = p.order
    }

    private fun handle(u: TdApi.Object) {
        when (u) {
            is TdApi.UpdateAuthorizationState -> when (u.authorizationState) {
                is TdApi.AuthorizationStateWaitTdlibParameters -> { auth = "params"; parameters() }
                is TdApi.AuthorizationStateWaitPhoneNumber -> auth = "phone"
                is TdApi.AuthorizationStateWaitCode -> auth = "otp"
                is TdApi.AuthorizationStateWaitPassword -> auth = "2fa"
                is TdApi.AuthorizationStateReady -> { auth = "ready"; foreground(true); loadChats() }
                is TdApi.AuthorizationStateClosed -> {
                    client = null; auth = "init"; titles.clear(); order.clear(); archive.clear(); previews.clear(); unread.clear(); start(app)
                }
                else -> error = "Akun meminta langkah login yang belum didukung Tevoc."
            }
            is TdApi.UpdateNewChat -> {
                titles[u.chat.id] = u.chat.title
                u.chat.positions.forEach { position(u.chat.id, it) }
                last(u.chat.id, u.chat.lastMessage)
                unread[u.chat.id] = u.chat.unreadCount
            }
            is TdApi.UpdateChatTitle -> titles[u.chatId] = u.title
            is TdApi.UpdateChatPosition -> position(u.chatId, u.position)
            is TdApi.UpdateChatLastMessage -> {
                last(u.chatId, u.lastMessage)
                u.positions.forEach { position(u.chatId, it) }
            }
            is TdApi.UpdateChatReadInbox -> unread[u.chatId] = u.unreadCount
            is TdApi.UpdateConnectionState -> connected = u.state is TdApi.ConnectionStateReady
            is TdApi.UpdateMessageSendSucceeded -> if (u.oldMessageId == pending) finish("Terkirim ✓")
            is TdApi.UpdateMessageSendFailed -> if (u.oldMessageId == pending) finish("Gagal: ${u.error.message}")
        }
    }

    private fun finish(text: String) { sendStatus = text; sending = false; pending = 0 }

    private fun convert(mp3: java.io.File): Pair<java.io.File, Int> {
        val out = app.cacheDir.resolve("voice-${mp3.name.hashCode()}-${mp3.length()}-${mp3.lastModified()}.ogg")
        ready[out.path]?.let { if (out.exists()) return out to it }
        val seconds = encodeVoice(mp3, out)
        ready[out.path] = seconds
        return out to seconds
    }

    /** Converts as soon as an MP3 is picked, so Send only has to upload. */
    fun prepare(mp3: java.io.File) {
        converter.execute { runCatching { convert(mp3) } }
    }

    fun sendVoice(chatId: Long, mp3: java.io.File) {
        if (sending || auth != "ready") return
        sending = true
        sendStatus = "Mengonversi…"
        val started = System.currentTimeMillis()
        converter.execute {
            val result = runCatching { convert(mp3) }
            main.post {
                result.fold({ (out, seconds) ->
                    val wait = (System.currentTimeMillis() - started) / 1000.0
                    sendStatus = "Mengunggah… (konversi $wait dtk)"
                    val note = TdApi.InputVoiceNote(TdApi.InputFileLocal(out.path), seconds, ByteArray(0))
                    val content = TdApi.InputMessageVoiceNote(note, null, null)
                    send(TdApi.SendMessage(chatId, null, null, null, null, content)) {
                        if (it is TdApi.Message) pending = it.id
                        else finish("Gagal: $error")
                    }
                }, { finish("Konversi gagal: ${it.message}") })
            }
        }
    }
}
