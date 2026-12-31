package com.tevoc.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tevoc.app.storage.TevocStorage
import org.drinkless.tdlib.TdApi
import kotlinx.coroutines.delay

private val Blue = Color(0xFF229ED9)

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Td.start(this)
        val storage = TevocStorage(this)
        val prefs = getSharedPreferences("tevoc", Context.MODE_PRIVATE)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Blue)
                else lightColorScheme(primary = Blue)
            MaterialTheme(colorScheme = colors) {
                TevocApp(
                    storage, resumes,
                    setupDone = prefs.getBoolean("setup_done", false),
                    onSetupDone = { prefs.edit().putBoolean("setup_done", true).apply() },
                    onRequestStorage = {
                        startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName")))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
        Td.foreground(true)
    }

    override fun onPause() {
        Td.foreground(false)
        super.onPause()
    }
}

private val titles = mapOf(
    "welcome" to "Tevoc", "api" to "API Telegram", "phone" to "Login Telegram",
    "otp" to "Verifikasi OTP", "2fa" to "Password 2FA", "storage" to "Penyimpanan",
    "done" to "Setup selesai", "home" to "Chats", "chat" to "Detail chat",
    "voice" to "Kirim voice", "settings" to "Pengaturan", "about" to "Tentang Tevoc",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TevocApp(
    storage: TevocStorage, resumes: Int, setupDone: Boolean,
    onSetupDone: () -> Unit, onRequestStorage: () -> Unit,
) {
    var path by rememberSaveable { mutableStateOf("splash") }
    val page = path.substringAfterLast('/')
    fun go(next: String) { path = "$path/$next" }
    fun back() { path = path.substringBeforeLast('/') }
    BackHandler(enabled = '/' in path) { back() }
    LaunchedEffect(Unit) {
        if (path == "splash") { delay(900); path = if (setupDone) "home" else "welcome" }
    }

    var apiId by rememberSaveable { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var chatId by rememberSaveable { mutableLongStateOf(0L) }
    val context = LocalContext.current
    LaunchedEffect(Td.auth, page) {
        if (Td.auth == "otp" && page == "phone") go("otp")
        if (Td.auth == "2fa" && (page == "phone" || page == "otp")) go("2fa")
        if (Td.auth == "ready" && page in listOf("phone", "otp", "2fa")) {
            code = ""; password = ""
            path = if (setupDone) "home" else "home/storage"
        }
    }
    var selected by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var status by remember(page) { mutableStateOf("") }
    var changes by remember { mutableIntStateOf(0) }
    val access = remember(resumes) { storage.hasAllFilesAccess() }
    val files = remember(resumes, changes) { storage.listMp3() }
    val ready = remember(resumes, changes) { access && storage.music.isDirectory }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            status = storage.importAudio(uri).fold({ "Diimpor: ${it.name}" }, { "Gagal: ${it.message}" })
            changes++
        }
    }

    if (page == "splash") {
        Surface(Modifier.fillMaxSize(), color = Blue) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.GraphicEq, "Tevoc", Modifier.size(96.dp), tint = Color.White)
            }
        }
        return
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(titles[page] ?: "Tevoc") },
            navigationIcon = {
                if ('/' in path) IconButton({ back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
            },
            actions = {
                if (page == "home") IconButton({ go("settings") }) { Icon(Icons.Default.SettingsIcon, "Pengaturan") }
            },
        )
    }) { padding ->
        Crossfade(page, Modifier.padding(padding), label = "page") { current ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (current) {
                    "welcome" -> {
                        Icon(Icons.Default.GraphicEq, null, Modifier.size(96.dp), tint = Blue)
                        Text("Kirim MP3 sebagai voice message.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Action("Mulai") { go("api") }
                    }
                    "api" -> {
                        Text("Ambil API ID dan API Hash di my.telegram.org.")
                        Field("API ID", apiId, KeyboardType.Number) { apiId = it.filter(Char::isDigit) }
                        Field("API Hash", apiHash, KeyboardType.Password) { apiHash = it.trim() }
                        Action("Lanjut", apiId.isNotEmpty() && apiHash.isNotEmpty()) { Td.saveApi(context, apiId, apiHash); go("phone") }
                        Note("Disimpan terenkripsi di HP ini.")
                    }
                    "phone" -> {
                        Field("Nomor dengan kode negara (+62…)", phone, KeyboardType.Phone) { phone = it }
                        Action("Minta kode OTP", Td.auth == "phone" && phone.length > 7) { Td.send(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null)) }
                        if (Td.auth == "init" || Td.auth == "params") Note("Menghubungkan… Jika tidak berubah, periksa API ID/Hash.")
                        TextButton({ go("api") }) { Text("Ubah API ID/Hash") }
                    }
                    "otp" -> {
                        Field("Kode dari Telegram", code, KeyboardType.Number) { code = it }
                        Action("Verifikasi", Td.auth == "otp" && code.isNotEmpty()) { Td.send(TdApi.CheckAuthenticationCode(code.trim())) }
                    }
                    "2fa" -> {
                        Field("Password 2FA", password, KeyboardType.Password) { password = it }
                        Action("Masuk", Td.auth == "2fa" && password.isNotEmpty()) { Td.send(TdApi.CheckAuthenticationPassword(password)) }
                    }
                    "storage" -> {
                        Text("/storage/emulated/0/Tevoc/", fontWeight = FontWeight.SemiBold)
                        Text(if (!access) "Izin All Files Access belum diberikan." else if (ready) "Folder siap." else "Izin diberikan, folder belum dibuat.")
                        if (!access) Action("Beri izin", onClick = onRequestStorage)
                        OutlinedButton({ status = storage.useWorkspace().fold({ "Memakai folder Tevoc." }, { it.message ?: "Gagal" }); changes++ }, Modifier.fillMaxWidth(), enabled = access) { Text("Use This Folder") }
                        OutlinedButton({ status = storage.createWorkspace().fold({ "Folder dibuat." }, { it.message ?: "Gagal" }); changes++ }, Modifier.fillMaxWidth(), enabled = access) { Text("Make New Folder") }
                        OutlinedButton({ picker.launch(arrayOf("audio/mpeg")) }, Modifier.fillMaxWidth(), enabled = ready) { Text("Upload MP3 (${files.size} file)") }
                        Action("Finish", ready) { onSetupDone(); go("done") }
                    }
                    "done" -> {
                        Text("Folder Tevoc siap dipakai.", style = MaterialTheme.typography.headlineSmall)
                        Action("Buka beranda") { path = "home" }
                    }
                    "home" -> {
                        if (Td.auth != "ready") {
                            Text("Belum login.")
                            Action("Login Telegram") { go("api"); if (Td.auth == "phone") go("phone") }
                        } else {
                            Field("Cari chat", search) { search = it }
                            Text(if (Td.connected) Td.chatStatus else "Menghubungkan…", style = MaterialTheme.typography.bodySmall)
                            val main = Td.order.entries.filter { it.value != 0L }.sortedByDescending { it.value }
                            val archived = Td.archive.entries.filter { it.value != 0L }.sortedByDescending { it.value }
                            (main + archived)
                                .map { it.key to (Td.titles[it.key] ?: "") }
                                .filter { it.second.contains(search, ignoreCase = true) }
                                .forEach { (id, title) ->
                                    TextButton({ chatId = id; Td.sendStatus = ""; go("voice") }, Modifier.fillMaxWidth()) {
                                        Column(Modifier.fillMaxWidth()) {
                                            val count = Td.unread[id] ?: 0
                                            Text(if (count > 0) "$title  ($count)" else title, fontWeight = FontWeight.Bold)
                                            Note((if (Td.archive[id]?.let { it != 0L } == true) "[Arsip] " else "") + (Td.previews[id] ?: ""))
                                        }
                                    }
                                }
                            OutlinedButton({ Td.loadChats() }, Modifier.fillMaxWidth()) { Text("Muat ulang chat") }
                        }
                    }
                    "voice" -> {
                        Text("Penerima: ${Td.titles[chatId] ?: "-"}", fontWeight = FontWeight.Bold)
                        Box {
                            OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) { Text(selected.ifEmpty { "Pilih MP3" }) }
                            DropdownMenu(menu, { menu = false }) {
                                files.forEach { file -> DropdownMenuItem({ Text(file.name) }, { selected = file.name; menu = false; Td.prepare(file) }) }
                                if (files.isEmpty()) DropdownMenuItem({ Text("Belum ada MP3") }, { menu = false })
                            }
                        }
                        OutlinedButton({ picker.launch(arrayOf("audio/mpeg")) }, Modifier.fillMaxWidth()) { Text("Impor MP3") }
                        Action("Send Voice", Td.auth == "ready" && !Td.sending && files.any { it.name == selected }) {
                            files.firstOrNull { it.name == selected }?.let { Td.sendVoice(chatId, it) }
                        }
                        Text(Td.sendStatus)
                    }
                    "settings" -> {
                        TextButton({ go("storage") }) { Text("Penyimpanan") }
                        TextButton({ go("api") }) { Text("Konfigurasi API") }
                        TextButton({ go("about") }) { Text("Tentang Tevoc") }
                        if (Td.auth == "ready") TextButton({ Td.send(TdApi.LogOut()); path = "welcome" }) { Text("Logout") }
                    }
                    "about" -> {
                        Text("Tevoc 0.1.0", style = MaterialTheme.typography.headlineSmall)
                        Text("Klien tidak resmi yang memakai API Telegram. Lisensi MIT.")
                    }
                }
                if (Td.error.isNotEmpty()) Text(Td.error, color = MaterialTheme.colorScheme.error)
                if (status.isNotEmpty()) Text(status, color = Blue)
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (type == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(52.dp), enabled = enabled) { Text(label) }
}

@Composable
private fun Note(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
