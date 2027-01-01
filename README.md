# TTS Reader

Android reader for EPUB books and web chapters, with an offline British voice (Kokoro via sherpa-onnx).

All three phases are in: EPUB and web reading, background playback with character voices and emotion,
tabs, the ⋮ Dark Mode menu, and a web-page view with ad, pop-up and image blockers.

The Android app has not yet been compiled. The first GitHub Actions run is that check.

## Set up signing once

1. Make the key (any computer with a JDK). Use a password you will keep, and use it for both prompts.

       keytool -genkeypair -v -keystore ttsreader.jks -alias ttsreader -keyalg RSA -keysize 4096 -validity 10000

2. Turn it into one line of base64.

       # Linux
       base64 -w 0 ttsreader.jks > ttsreader.jks.b64
       # macOS
       base64 -i ttsreader.jks | tr -d '\n' > ttsreader.jks.b64
       # Windows PowerShell
       [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\ttsreader.jks")) | Set-Content -NoNewline ttsreader.jks.b64

3. GitHub repository, then Settings, Secrets and variables, Actions, New repository secret. Add:

   | Secret              | Value                              |
   |---------------------|------------------------------------|
   | `KEYSTORE_BASE64`   | contents of `ttsreader.jks.b64`    |
   | `KEYSTORE_PASSWORD` | the password from step 1           |
   | `KEY_ALIAS`         | `ttsreader`                        |
   | `KEY_PASSWORD`      | the same password                  |

Back up `ttsreader.jks` somewhere private and never commit it. If it is lost, the next APK cannot
update the installed one.

## Build

GitHub Actions builds on every push; download the `tts-reader-apk` artifact.

Locally: save
[sherpa-onnx-1.12.29.aar](https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.29/sherpa-onnx-1.12.29.aar)
as `app/libs/sherpa-onnx.aar`, then run `./gradlew testDebugUnitTest assembleDebug`
(needs JDK 17 and the Android SDK).

A local build without the four variables is signed with your computer's debug key, so it cannot be
installed over a CI build, or the other way round.
