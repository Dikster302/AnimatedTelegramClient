# Specialgram

Android Telegram client implemented with native Android Views and Java, using the official TDLib C++ library through its native integration. The project also contains a JNI bridge and a shared C++ core for Specialgram-specific, platform-independent logic.

**Architecture rule:** TDLib itself is not being ported or rewritten. TDLib is already C++; only Specialgram-owned logic that should be shared with the planned iOS client belongs in the portable C++ core. Android-specific UI, lifecycle, permissions, notifications and Firebase integration remain in Java. The future iOS client will use Swift for its UI/system layer and reuse the shared C++ core.

The Android app identifier remains `com.dikster.specialgram`. Preserve the existing Specialgram themes, custom chats header and unique interface features when changing architecture.

GitHub Actions provides compile-only validation and a separate APK workflow. A successful compile does not prove runtime correctness; authentication, chats, messages, profiles, stories, media and lifecycle must also be tested on a real device.
