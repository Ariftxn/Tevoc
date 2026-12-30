# Tevoc

**Tevoc 0.1.0** is an Android-native Kotlin starter for organizing local MP3 files and sending them as Telegram voice messages.

## Current 0.1.0 scaffold status

Implemented in this source package:
- Native Android app shell using Jetpack Compose.
- Onboarding screens for API ID/API Hash and phone login flow.
- All Files Access permission request for the exact workspace `/storage/emulated/0/Tevoc/`.
- Workspace creation: `Music/` and `Output/`.
- MP3 import using Android's document picker and local file listing.
- Chat/voice-send UI placeholders and a typed `TelegramGateway` integration boundary.

Not yet implemented / not yet verified:
- Telegram MTProto authentication, OTP and 2FA network flow.
- Live chat, group and channel synchronization.
- MP3-to-OGG/Opus transcoding and actual voice-note upload.
- Release APK build and real-device Telegram integration tests.

These network features require an official TDLib Android/JNI build and a concrete `TelegramGateway` implementation. The UI deliberately does not fake a successful login or send operation.

## Build

Minimum Android 11 (API 30). The Gradle Wrapper is not included yet; generate it with `gradle wrapper --gradle-version 8.10.2`. A tagged release needs the repository secrets `TEVOC_KEYSTORE_BASE64`, `TEVOC_STORE_PASSWORD`, `TEVOC_KEY_ALIAS` and `TEVOC_KEY_PASSWORD`.


Requirements: Android Studio, JDK 17, Android SDK 35, Gradle 8.9+.

```bash
gradle assembleDebug
```

Output (after a successful build): `app/build/outputs/apk/debug/app-debug.apk`.

## Storage permission

Tevoc requests Android `MANAGE_EXTERNAL_STORAGE` because the selected design requires the exact shared-storage path `/storage/emulated/0/Tevoc/`. Android displays a special settings screen for this permission. Distribution through Google Play is subject to Play's restricted-permission policy; sideloading/testing is a separate distribution route.

## Credentials and safety

- Never commit API Hash, OTP, 2FA password, Telegram session/database files, signing keys, or local `local.properties`.
- The current scaffold keeps API fields in memory only; persistent secure credential/session storage is not implemented yet.
- Use only your own Telegram account and send voice messages only to recipients you are authorized to contact.

## Source lineage

The Termux/Python source `A.Vn_Telegram_Voice_Bot` was reviewed as behavioral reference. Its Telethon implementation used `send_file(..., voice_note=True)` and FFmpeg conversion. The Android app is a new Kotlin implementation, not a direct port of the Termux runtime.
