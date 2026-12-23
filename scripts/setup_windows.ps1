$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
if(!$env:RECALL_PYTHON){ $env:RECALL_PYTHON='py' }
& $env:RECALL_PYTHON -c 'import sys; assert sys.version_info >= (3,11)'
if($LASTEXITCODE){throw 'Use Python 3.11 or later. Set RECALL_PYTHON to its executable.'}
New-Item -ItemType Directory -Force .tools |Out-Null
function Get-RecallPackage([string]$Name,[string]$Url,[string]$Hash,[string]$Target='',[string]$Subdir=''){
    $file=Join-Path .tools $Name
    $algo=if($Hash.Length -eq 40){'SHA1'}else{'SHA256'}
    if(!(Test-Path $file) -or ((Get-FileHash $file -Algorithm $algo).Hash -ne $Hash)){
        & curl.exe -fsSL --retry 3 --retry-all-errors -o "$file.partial" $Url
        if($LASTEXITCODE -or (Get-FileHash "$file.partial" -Algorithm $algo).Hash -ne $Hash){throw "Check failed for $Name"}
        Move-Item -LiteralPath "$file.partial" -Destination $file -Force
    }
    if($Target -and !(Test-Path ".tools/$Target")){
        $destination='.tools'
        if($Subdir){$destination=".tools/$Subdir";New-Item -ItemType Directory -Force $destination|Out-Null}
        & tar.exe -xf $file -C $destination
        if($LASTEXITCODE -or !(Test-Path ".tools/$Target")){throw "Extraction failed for $Name"}
    }
}
$google='https://dl.google.com/android/repository'
Get-RecallPackage jdk.zip 'https://corretto.aws/downloads/resources/17.0.21.1.2/amazon-corretto-17.0.21.1.2-windows-x64-jdk.zip' '2c8f079d861a42574718085186dccd0a15376dd6922f6abd395b4be436d780c2' 'jdk17.0.21_1/bin/javac.exe'
Get-RecallPackage adb.zip "$google/platform-tools-latest-windows.zip" '89d108360a3bf2924d3bea837239edaccc22fd6ff5befd3787c4348a9fe4f09d' 'platform-tools/adb.exe'
Get-RecallPackage platform.zip "$google/platform-35_r02.zip" '0bb560a90a7a2cbd0dd8348224d518b638fe7949' 'android-35/android.jar'
Get-RecallPackage build.zip "$google/build-tools_r35_windows.zip" 'af059bb67cf7786f45ee0db85e2d24985df1b4b6' 'android-15/aapt2.exe'
Get-RecallPackage cmake.zip "$google/cmake-3.22.1-windows.zip" '292778f32a7d5183e1c49c7897b870653f2d2c1b' 'cmake/bin/ninja.exe' 'cmake'
Get-RecallPackage ndk.zip "$google/android-ndk-r28c-windows.zip" '086bba43ff2f5eb0e387b15c8278bb4e0d89ba1d' 'android-ndk-r28c/build/cmake/android.toolchain.cmake'
Get-RecallPackage llama.zip 'https://codeload.github.com/ggml-org/llama.cpp/zip/refs/tags/b6500' '0ef1b128945db9e0efa587f4e4c2ae45fee09c47dc3c4be06469b5148ac43207' 'llama.cpp-b6500/include/llama.h'
Get-RecallPackage onnxruntime_c_api.h 'https://raw.githubusercontent.com/microsoft/onnxruntime/v1.17.3/include/onnxruntime/core/session/onnxruntime_c_api.h' '7e47eb78563da119f740dc0ddfda96800e779e0bcbd169a9a49e9c10746c4cd5'
Get-RecallPackage c-api.h 'https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v1.13.3/sherpa-onnx/c-api/c-api.h' '587e1039cc4ee242169494f3c0ba5baecc22482341168d88d57db965e1e77fa9'
Get-RecallPackage nemo-lib.tar.bz2 'https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.3/sherpa-onnx-v1.13.3-android.tar.bz2' '04acacdb5eaa41d814e7792e7906168d147af6023faa9e9caf38b2f321b4cf52' 'jniLibs/arm64-v8a/libsherpa-onnx-c-api.so'
New-Item -ItemType Directory -Force .tools/jni/arm64-v8a |Out-Null
Copy-Item .tools/jniLibs/arm64-v8a/libonnxruntime.so,.tools/jniLibs/arm64-v8a/libsherpa-onnx-c-api.so .tools/jni/arm64-v8a
