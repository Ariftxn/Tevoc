# Tevoc 0.1.0 implementation roadmap

1. Replace TelegramGateway boundary with an official TDLib Android/JNI integration.
2. Implement TDLib authorization states: phone number, code, optional 2FA password, ready.
3. Persist TDLib database/session in app-private storage; protect app configuration with Android Keystore-backed encryption.
4. Synchronize private chats, groups and channels; expose recipient selection and chat details.
5. Add FFmpeg/MediaCodec-based MP3 -> OGG/Opus conversion with Telegram voice-note metadata.
6. Send via TDLib as voice-note input file; report progress and server result.
7. Add instrumentation tests and a real-device test matrix before declaring v0.1.0 release-ready.
