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
import androidx.compose.ui.unit.dp
import com.tevoc.app.storage.TevocStorage
import kotlinx.coroutines.delay

private val Blue = Color(0xFF229ED9)

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                        Action("Lanjut", apiId.isNotEmpty() && apiHash.isNotEmpty()) { go("phone") }
                        Note("Belum disimpan. Test Connection aktif setelah TDLib terpasang.")
                    }
                    "phone" -> {
                        Field("Nomor dengan kode negara (+62…)", phone, KeyboardType.Phone) { phone = it }
                        Action("Minta kode OTP", false) {}
                        Note("Login belum aktif (TDLib belum terpasang).")
                        TextButton({ go("storage") }) { Text("Lanjut ke setup folder tanpa login") }
                    }
                    "otp" -> {
                        Field("Kode dari Telegram", code, KeyboardType.Number) { code = it }
                        Action("Verifikasi", false) {}
                        Note("Pratinjau: aktif pada Phase 6.")
                    }
                    "2fa" -> {
                        Field("Password 2FA", password, KeyboardType.Password) { password = it }
                        Action("Masuk", false) {}
                        Note("Pratinjau: aktif pada Phase 6.")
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
                        Field("Cari chat", search) { search = it }
                        Text("Belum ada chat", style = MaterialTheme.typography.titleMedium)
                        Note("Daftar personal, grup, dan channel muncul setelah login Telegram tersedia.")
                        Action("Voice Sender") { go("voice") }
                    }
                    "chat" -> {
                        Text("Belum ada chat dipilih.")
                        Action("Kirim voice") { go("voice") }
                    }
                    "voice" -> {
                        Text("Penerima: belum tersedia (perlu login).")
                        Box {
                            OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) { Text(selected.ifEmpty { "Pilih MP3" }) }
                            DropdownMenu(menu, { menu = false }) {
                                files.forEach { file -> DropdownMenuItem({ Text(file.name) }, { selected = file.name; menu = false }) }
                                if (files.isEmpty()) DropdownMenuItem({ Text("Belum ada MP3") }, { menu = false })
                            }
                        }
                        OutlinedButton({ picker.launch(arrayOf("audio/mpeg")) }, Modifier.fillMaxWidth()) { Text("Impor MP3") }
                        Action("Send Voice", false) {}
                    }
                    "settings" -> {
                        TextButton({ go("storage") }) { Text("Penyimpanan") }
                        TextButton({ go("api") }) { Text("Konfigurasi API") }
                        TextButton({ go("about") }) { Text("Tentang Tevoc") }
                        HorizontalDivider()
                        Note("Pratinjau halaman yang belum aktif")
                        listOf("otp", "2fa", "chat").forEach { name -> TextButton({ go(name) }) { Text(titles.getValue(name)) } }
                    }
                    "about" -> {
                        Text("Tevoc 0.1.0", style = MaterialTheme.typography.headlineSmall)
                        Text("Klien tidak resmi yang memakai API Telegram. Lisensi MIT.")
                    }
                }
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
