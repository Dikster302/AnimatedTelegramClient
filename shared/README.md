# Specialgram shared core

This directory contains platform-independent Specialgram business rules shared by Android and the planned iOS client.

## Ownership boundary

- **TDLib remains the messaging engine.** Do not copy, fork, or reimplement TDLib inside this module.
- Android Java/Kotlin owns Android UI, lifecycle, permissions, files, media APIs, scheduling, and TDLib Java API calls.
- The shared C++ core owns only deterministic policies and codecs that can be expressed using plain values.
- Android calls the core through the narrow JNI adapter in `AnimatedTelegramClient/app/src/main/cpp/specialgram_jni.cpp`.
- Swift calls the same C ABI through the C-only public header at `shared/cpp/include/SpecialgramCore.h`.
- Do not expose TDLib-generated classes, Android classes, UIKit types, file handles, or platform schedulers through the shared API.

## Current shared contracts

- Diagnostic request-name sanitization.
- Stable Russian labels for TDLib presence categories.
- Parsing Telegram `retry after` and `FLOOD_WAIT_` values into milliseconds, with overflow protection and caller-supplied fallback.
- Video-note shape normalization and zero-width caption codec for legacy compatibility.
- MP4 trailing UUID metadata codec for Specialgram-only video-note shapes. A regular circle emits no extension box.
- Stable chronological message comparison: date first, then positive TDLib IDs; a positive server ID precedes a synthetic non-positive local ID on a same-second tie; two synthetic IDs compare equal so stable collection order is retained.
- Story ordering: stories within an owner are chronological; owner groups with unviewed stories come first, then newest active story, then chat ID for deterministic ties. Android's story state and strip both consume this shared ordering.

## C ABI lifetime

Functions returning `const char*` return a thread-local core-owned buffer. The pointer remains valid only until the next `sg_*` call on the same thread. Platform adapters must copy the string immediately before making another core call. Numeric functions do not use that buffer.

## Validation

From the repository root:

```sh
gcc -std=c11 -Wall -Wextra -Werror -I shared/cpp \
  -c shared/cpp-tests/SpecialgramCoreCAbiSmoke.c \
  -o /tmp/specialgram-c-abi-smoke.o
g++ -std=c++17 -Wall -Wextra -Werror \
  -I shared/cpp \
  shared/cpp/SpecialgramCore.cpp \
  shared/cpp/SpecialgramCoreC.cpp \
  shared/cpp-tests/SpecialgramCoreTests.cpp \
  -o /tmp/specialgram-core-tests
g++ -std=c++17 -Wall -Wextra -Werror \
  -I shared/cpp \
  shared/cpp/SpecialgramCore.cpp \
  shared/cpp/SpecialgramCoreC.cpp \
  /tmp/specialgram-c-abi-smoke.o \
  -o /tmp/specialgram-c-abi-smoke
/tmp/specialgram-core-tests
/tmp/specialgram-c-abi-smoke
mkdir -p /tmp/specialgram-java-tests
javac -d /tmp/specialgram-java-tests \
  AnimatedTelegramClient/app/src/main/java/com/dikster/specialgram/NativeCore.java \
  AnimatedTelegramClient/app/src/main/java/com/dikster/specialgram/TdStoryRateLimit.java \
  AnimatedTelegramClient/app/src/main/java/com/dikster/specialgram/TdStoryContentQueue.java \
  shared/java-tests/org/drinkless/tdlib/TdApi.java \
  shared/java-tests/NativeCoreFallbackSmoke.java \
  shared/java-tests/TdStoryContentQueueSmoke.java \\
  shared/java-tests/TdStoryRateLimitSmoke.java
java -cp /tmp/specialgram-java-tests com.dikster.specialgram.NativeCoreFallbackSmoke
java -cp /tmp/specialgram-java-tests com.dikster.specialgram.TdStoryContentQueueSmoke
java -cp /tmp/specialgram-java-tests com.dikster.specialgram.TdStoryRateLimitSmoke
mkdir -p /tmp/specialgram-jni
g++ -std=c++17 -Wall -Wextra -Werror -fPIC -shared \
  -I shared/cpp \
  -I "$JAVA_HOME/include" -I "$JAVA_HOME/include/linux" \
  shared/cpp/SpecialgramCore.cpp \
  shared/cpp/SpecialgramCoreC.cpp \
  AnimatedTelegramClient/app/src/main/cpp/specialgram_jni.cpp \
  -o /tmp/specialgram-jni/libspecialgram_core.so
java -Djava.library.path=/tmp/specialgram-jni \
  -cp /tmp/specialgram-java-tests \
  com.dikster.specialgram.NativeCoreFallbackSmoke
swift test
```

Android JNI and Java integration are checked by the `Compile Specialgram Java (no APK)` workflow. That workflow deliberately compiles native and Java sources without producing an APK.

## Adding a shared rule

1. Keep inputs and outputs platform-neutral (numbers, strings, byte buffers, and plain structs).
2. Add the C++ API and a C ABI wrapper with a safe fallback.
3. Add JNI and/or Swift wrappers only where a platform consumes the rule.
4. Add C++ contract tests and Swift bridge tests; keep Java fallback behavior equivalent.
5. Do not move TDLib requests, Android media/file operations, UI state, or timing schedulers into the core.
6. Verify Android and Swift workflows before considering the integration complete.
