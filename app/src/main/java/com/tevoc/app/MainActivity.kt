package com.tevoc.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tevoc.app.storage.TevocStorage
import java.io.File

private val Blue = Color(0xFF229ED9)
private val Ink = Color(0xFF17212B)
private val Muted = Color(0xFF71808F)

class MainActivity : ComponentActivity() {
    private lateinit var storage: TevocStorage
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = TevocStorage(this)
        setContent { TevocApp(storage, onRequestStorage = {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
        }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TevocApp(storage: TevocStorage, onRequestStorage: () -> Unit) {
    var page by remember { mutableStateOf("welcome") }
    var apiId by remember { mutableStateOf("") }
    var apiHash by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var twoFa by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var mp3Files by remember { mutableStateOf(storage.listMp3()) }
    var selectedMp3 by remember { mutableStateOf<File?>(null) }
    var selectedChat by remember { mutableStateOf("Select a Telegram chat") }
    var showFileMenu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val result = storage.importAudio(uri)
            status = result.fold({ "Imported: ${it.name}" }, { "Import failed: ${it.message}" })
            mp3Files = storage.listMp3()
        }
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Color(0xFFF4F7FB), surface = Color.White)) {
        Scaffold(containerColor = Color(0xFFF4F7FB), topBar = {
            TopAppBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(Blue, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.GraphicEq, null, tint = Color.White)
                    }
                    Spacer(Modifier.width(10.dp)); Text("Tevoc", fontWeight = FontWeight.Bold, color = Ink)
                }
            }, actions = { Text("0.1.0", color = Muted, modifier = Modifier.padding(end = 16.dp)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFF4F7FB)))
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                when (page) {
                    "welcome" -> {
                        Spacer(Modifier.height(48.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(104.dp).background(Blue, RoundedCornerShape(30.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(58.dp))
                            }
                        }
                        Spacer(Modifier.height(24.dp)); Text("Send music as voice.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
                        Text("Kirim file MP3 sebagai Telegram voice message dari penyimpanan lokal.", color = Muted)
                        Spacer(Modifier.height(28.dp)); PrimaryButton("Get started") { page = "api" }
                        Text("Telegram account login is handled inside Tevoc.", color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
                    }
                    "api" -> {
                        Header("Telegram API", "Masukkan API ID dan API Hash dari my.telegram.org.")
                        OutlinedTextField(apiId, { apiId = it.filter(Char::isDigit) }, label = { Text("API ID") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(apiHash, { apiHash = it }, label = { Text("API Hash") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(20.dp)); PrimaryButton("Continue") {
                            if (apiId.isNotBlank() && apiHash.isNotBlank()) page = "phone" else status = "API ID dan API Hash wajib diisi."
                        }
                        StatusText(status)
                    }
                    "phone" -> {
                        Header("Your phone number", "Gunakan nomor yang terhubung ke akun Telegram.")
                        OutlinedTextField(phone, { phone = it }, label = { Text("+62 8xx xxxx xxxx") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(20.dp)); PrimaryButton("Send login code") { status = "TDLib belum dikonfigurasi. Login OTP belum dapat dijalankan pada build scaffold ini." }
                        TextButton(onClick = { page = "storage" }) { Text("Preview local folder setup (offline only)") }
                        StatusText(status)
                    }
                    "otp" -> {
                        Header("Verification code", "Masukkan kode yang dikirim Telegram.")
                        OutlinedTextField(otp, { otp = it }, label = { Text("Telegram code") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(twoFa, { twoFa = it }, label = { Text("2FA password (if enabled)") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(20.dp)); PrimaryButton("Verify") { status = "Menunggu integrasi TDLib." }; StatusText(status)
                    }
                    "storage" -> {
                        Header("Music folder", "Tevoc menyimpan musik di /storage/emulated/0/Tevoc/Music.")
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("/storage/emulated/0/Tevoc/", fontWeight = FontWeight.SemiBold, color = Ink)
                                Text("Music/  •  Output/", color = Muted)
                            }
                        }
                        Spacer(Modifier.height(16.dp)); PrimaryButton("Grant All Files Access") { onRequestStorage() }
                        OutlinedButton(onClick = {
                            val result = storage.useWorkspace(); status = result.fold({ "Using folder: ${it.absolutePath}" }, { it.message ?: "Failed" })
                        }, modifier = Modifier.fillMaxWidth()) { Text("Use This Folder") }
                        OutlinedButton(onClick = {
                            val result = storage.createWorkspace(); status = result.fold({ "Folder created: ${it.absolutePath}" }, { it.message ?: "Failed" })
                        }, modifier = Modifier.fillMaxWidth()) { Text("Make New Folder") }
                        StatusText(status)
                        Spacer(Modifier.weight(1f)); PrimaryButton("Finish setup") { if (storage.hasAllFilesAccess()) { storage.createWorkspace(); page = "home" } else status = "Berikan All Files Access terlebih dahulu." }
                    }
                    "home" -> {
                        Text("Chats", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
                        Text("Private chats, groups and channels", color = Muted)
                        Spacer(Modifier.height(14.dp))
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Telegram connection", fontWeight = FontWeight.SemiBold)
                                Text("TDLib integration pending — chat list is not connected yet.", color = Muted)
                            }
                        }
                        Spacer(Modifier.height(18.dp)); Text("Send a voice message", fontWeight = FontWeight.Bold, color = Ink)
                        Box {
                            OutlinedButton(onClick = { showFileMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedMp3?.name ?: "Choose MP3 file", modifier = Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = showFileMenu, onDismissRequest = { showFileMenu = false }) {
                                mp3Files.forEach { file -> DropdownMenuItem(text = { Text(file.name) }, onClick = { selectedMp3 = file; showFileMenu = false }) }
                                if (mp3Files.isEmpty()) DropdownMenuItem(text = { Text("No MP3 files yet") }, onClick = { showFileMenu = false })
                            }
                        }
                        OutlinedButton(onClick = { picker.launch(arrayOf("audio/mpeg", "audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(8.dp)); Text("Upload MP3 to Tevoc folder")
                        }
                        OutlinedTextField(selectedChat, { selectedChat = it }, label = { Text("Recipient (available after Telegram login integration)") }, modifier = Modifier.fillMaxWidth(), readOnly = true)
                        Spacer(Modifier.height(12.dp)); PrimaryButton("Send Voice") { status = "Pengiriman dinonaktifkan sampai autentikasi dan TDLib terintegrasi." }
                        StatusText(status)
                        TextButton(onClick = { page = "storage" }) { Text("Storage settings") }
                    }
                }
            }
        }
    }
}

@Composable private fun Header(title: String, subtitle: String) {
    Spacer(Modifier.height(24.dp)); Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
    Spacer(Modifier.height(6.dp)); Text(subtitle, color = Muted); Spacer(Modifier.height(22.dp))
}
@Composable private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(label, fontWeight = FontWeight.SemiBold) }
}
@Composable private fun StatusText(value: String) { if (value.isNotBlank()) Text(value, color = Blue, modifier = Modifier.padding(top = 12.dp)) }
