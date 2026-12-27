# Build and install Lenscribe 5.1.2

[Home](../README.md) · [Architecture](architecture.md) · [Privacy](privacy.md) · [Testing](testing.md)

The repository contains source code and model checksums. Build a signed APK on Windows x64, then install it on a compatible Android phone over USB. The computer needs internet access during setup and packaging. The installed app runs offline.

To explore the core logic without an Android SDK or model files, start with the [host tests](testing.md#host-tests).

## Requirements

| Component | Version or setting |
| --- | --- |
| Windows tools | Git, PowerShell, `curl.exe` and `tar.exe` |
| JDK | 17, with `java` and `javac` on PATH |
| Python | 3.11 or newer, with the Windows `py` launcher |
| Gradle | 8.10.2 on PATH |
| Android SDK | Platform 35 and Build Tools 35.0.0, with `ANDROID_HOME` pointing to the SDK |
| Phone | Android 10 or later, ARM64 with FP16 and dot-product instructions, and a microphone |

The 14 model assets occupy about 1.59 GB. Allow extra space on the computer for downloads, the SDK, the native toolchain and multiple APK copies. On Android 10 and 11 the app also needs space for private copies of the models.

## Prepare the toolchain

Open PowerShell in a short, writable path. Clone the project and run the remaining commands from the repository root.

```powershell
git clone https://github.com/lucky07-07/Lenscribe.git
Set-Location Lenscribe
java -version
javac -version
py -3 --version
gradle --version
$env:ANDROID_HOME
```

Check these versions against the table. If you installed the SDK in the default Android Studio location, you can set its path for this PowerShell session with `$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`. Confirm both SDK checks return `True` before setup.

```powershell
Test-Path "$env:ANDROID_HOME\platforms\android-35\android.jar"
Test-Path "$env:ANDROID_HOME\build-tools\35.0.0\aapt2.exe"
./scripts/setup_windows.ps1
```

[Setup](../scripts/setup_windows.ps1) downloads and checks a local JDK, Android tools, NDK r28c, CMake, llama.cpp and speech dependencies in `.tools/`. Gradle still uses the SDK in `ANDROID_HOME`. Set `RECALL_PYTHON` or `RECALL_GRADLE` to an executable path if the build scripts need a different interpreter or Gradle installation.

## Fetch and verify the models

Review the [model inventory](../models/manifest.json), [runtime notices](../licenses/) and [Gemma terms](../licenses/Gemma-terms.txt) before downloading. Each manifest entry lists the asset, source, size and checksum.

```powershell
py -3 scripts/download_models.py
py -3 scripts/download_models.py --check
```

Expect a `Verified` line for each asset in the second command. The downloader stores the files in `models/weights/`. Keep this directory and `.tools/` outside version control.

## Test and package

If you are updating an existing installation, [check the signing identity](#signing-and-upgrades) before building.

```powershell
py -3 scripts/test.py
gradle -p mobile testDebugUnitTest
./scripts/build.ps1
py -3 scripts/verify_assets.py build/Lenscribe-5.1.2-Offline.apk
```

The [build script](../scripts/build.ps1) compiles the Compose app and native libraries, adds the models, prompts and notices, then signs the APK. It verifies the ARM64 objects, alignment, signature, permissions and model hashes.

Install **`build/Lenscribe-5.1.2-Offline.apk`**. The intermediate APK under `mobile/build/` lacks the model files and native inference libraries.

## Install on Android

1. [Enable USB debugging](https://developer.android.com/studio/run/device) on a compatible phone. Connect it to a trusted computer, unlock it and approve the debugging prompt.
2. Run the following commands. Confirm that exactly one target appears with the status `device`. If it says `unauthorized`, approve the prompt on the phone and repeat the check.

```powershell
$adb = ".\.tools\platform-tools\adb.exe"
& $adb devices
```

3. For a first installation, run the command below and wait for `Success`. For an existing installation, see [Signing and upgrades](#signing-and-upgrades).

```powershell
& $adb install ".\build\Lenscribe-5.1.2-Offline.apk"
```

4. Open **Lenscribe** on the phone. Wait for **Loading** to change to **Start meeting** or **Start voice note**. Model initialization can take a while. You can now disconnect the phone and turn USB debugging off.

## Try a first voice note

Use a short, non-sensitive example in a quiet room. The app keeps recordings by default. Review [audio retention](privacy.md#audio-retention) and get consent from anyone who might be recorded.

1. Choose [**Solo**](images/solo.png) and tap **Start voice note**. Review the microphone prompt and, on Android 13 or later, the notification prompt.
2. Tap **Start microphone**. Say “I’ll send the slides on Friday.” Then tap **Finish** and wait for the note to open.
3. Open **Transcript** and compare **Exact** with **Cleaned**. Check **Actions** for a suggested task. The wording and date can vary with recognition.
4. Return to the library and reopen the note to check that it was saved. Use the note menu to delete the test note when finished.

## Signing and upgrades

The first build generates a local identity in `.tools/local.jks` with a password in `.tools/local.pass`. Protect both files and keep a secure backup outside Git. Restore them before building an update in a new clone.

To update the existing `in.brecall` package with the same signing identity, use [ADB’s reinstall option](https://developer.android.com/tools/adb#pm) in the same PowerShell session.

```powershell
& $adb install -r ".\build\Lenscribe-5.1.2-Offline.apk"
```

If Android rejects the signature, check the signing key and package name. **Uninstalling clears private app data**, including notes and retained audio.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Setup reports a checksum mismatch | Verify the upstream release before retrying. The platform-tools URL tracks the latest archive while setup pins a specific hash. Keep verification enabled. |
| Gradle cannot find the SDK | Check `ANDROID_HOME` and both SDK paths above in the same shell that runs Gradle. |
| No device in the ADB list | Check the USB data cable, Windows device driver and debugging authorization. See [Android’s device guide](https://developer.android.com/studio/run/device). |
| The app shows **Retry** | Confirm you installed the signed offline APK, then check storage and available memory. Close other apps and retry model setup. |
