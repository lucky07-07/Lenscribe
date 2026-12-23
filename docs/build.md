# Build Lenscribe 5.1.2

[Home](../README.md) · [Architecture](architecture.md) · [Testing](testing.md)

Run the commands in PowerShell from the repository root on Windows x64. Preparing a build downloads public dependencies and model files. The packaged app can run offline.

## Requirements

| Tool | Version or setting |
| --- | --- |
| JDK | 17, with `java` and `javac` on PATH |
| Python | 3.11 or newer, with the Windows `py` launcher |
| Gradle | 8.10.2 on PATH |
| Android SDK | Platform 35 and Build Tools 35.0.0, with `ANDROID_HOME` pointing to the SDK |
| Windows tools | PowerShell, `curl.exe` and `tar.exe` |
| Target phone | Android 10 or later, ARM64 with FP16 and dot-product instructions |

Reserve space for the SDK, native toolchain, model files and both unsigned and signed APKs. The 14 model assets alone occupy approximately 1.59 GB. Older Android versions can also need private copies of models on the phone.

## 1. Prepare the toolchain

```powershell
git clone https://github.com/lucky07-07/Lenscribe.git
cd Lenscribe
java -version
py -3 --version
gradle --version
./scripts/setup_windows.ps1
```

[Setup](../scripts/setup_windows.ps1) downloads and checks a local JDK, Android command-line tools, NDK r28c, CMake, llama.cpp and speech dependencies in `.tools/`. Gradle still uses the SDK configured in `ANDROID_HOME`. Set `RECALL_PYTHON` or `RECALL_GRADLE` to an executable path to override the defaults used by PowerShell.

If a tool archive fails its digest check, stop and verify the upstream version. The Android platform-tools download uses a rolling URL with a pinned hash.

## 2. Fetch and verify the models

Read the [model inventory](../models/manifest.json), [runtime notices](../licenses/) and [Gemma terms](../licenses/Gemma-terms.txt) before downloading the weights. Each manifest row names the asset, source, size and checksum.

```powershell
py scripts/download_models.py
py scripts/download_models.py --check
```

The downloader stores files under `models/weights/`. Keep that directory and `.tools/` outside version control.

## 3. Test and package

```powershell
py scripts/test.py
gradle -p mobile testDebugUnitTest
./scripts/build.ps1
py scripts/verify_assets.py build/Lenscribe-5.1.2-Offline.apk
```

The [build script](../scripts/build.ps1) compiles the Compose app and native libraries. It checks the ARM64 objects, adds models, prompts and notices, then signs the APK. It verifies alignment, signature, permissions and model hashes. The Gradle intermediate alone lacks the inference payload.

The result is `build/Lenscribe-5.1.2-Offline.apk`. The script does not install it on a device.

## Signing and upgrades

The first build generates a local identity in `.tools/local.jks` with a password in `.tools/local.pass`. Protect both files and keep a secure backup outside Git. A new clone generates a different signing identity unless you restore your own original files.

An in-place update requires the same signing identity as the installed app. If Android rejects the signature, check the key and package before continuing. Uninstalling deletes private app data.
