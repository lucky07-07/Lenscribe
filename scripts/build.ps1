param([string]$Stage="$env:TEMP/Lenscribe40/stage",[switch]$UseCompiled,[switch]$LocalOutput,[switch]$PreparedLibraries)
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
if(!$env:RECALL_PYTHON){$env:RECALL_PYTHON='py'}
$bin=(Get-ChildItem '.tools/jdk17*/bin' -Directory|Select-Object -First 1).FullName
$bt=(Resolve-Path .tools/android-15).Path
$llvm='.tools/android-ndk-r28c/toolchains/llvm/prebuilt/windows-x86_64/bin'
if(!$UseCompiled){
    if(!$env:RECALL_GRADLE){$env:RECALL_GRADLE='gradle'}
    & $env:RECALL_GRADLE -p mobile assembleRelease
    if($LASTEXITCODE){throw 'Compose compilation failed'}
    & ./scripts/native.ps1
}
New-Item -ItemType Directory -Force $Stage,build/libs | Out-Null
if($PreparedLibraries -and !$UseCompiled){throw "Prepared libraries require a compiled APK"}
if(!$PreparedLibraries){
foreach($n in 'speech','reason'){
    $dir=if($n -eq 'speech'){'routed'}else{'reason'}
    & "$llvm/llvm-strip.exe" --strip-unneeded -o "build/libs/lib$n.so" "build/$dir/lib$n.so"
    if($LASTEXITCODE){throw "Failed to prepare $n"}
}
Copy-Item '.tools/jni/arm64-v8a/libonnxruntime.so','.tools/jni/arm64-v8a/libsherpa-onnx-c-api.so' build/libs
}
& $env:RECALL_PYTHON scripts/check_native.py --routed
if($LASTEXITCODE){throw 'Native validation failed'}
& $env:RECALL_PYTHON scripts/package_apk.py "$Stage/unsigned.apk"
if($LASTEXITCODE){throw 'Packing failed'}
& "$bt/zipalign.exe" -c -P 16 4 "$Stage/unsigned.apk"
if($LASTEXITCODE){throw 'Alignment failed'}
$apk="$Stage/Lenscribe-5.1.2-Offline.apk"
if(!(Test-Path .tools/local.jks)){
    if(Test-Path .tools/local.pass){throw 'Missing key. Restore the original signing key before building an update.'}
    [guid]::NewGuid().ToString('N') | Set-Content -Encoding ascii .tools/local.pass
    & "$bin/keytool.exe" -genkeypair -keystore .tools/local.jks '-storepass:file' .tools/local.pass -alias recall -keyalg RSA -keysize 3072 -validity 9000 -dname 'CN=Lenscribe, O=Private Android Build'
    if($LASTEXITCODE){throw 'Key creation failed'}
}
& "$bin/java.exe" -Xmx2048m -jar "$bt/lib/apksigner.jar" sign --alignment-preserved true --ks .tools/local.jks --ks-pass file:.tools/local.pass --v4-signing-enabled false --out $apk "$Stage/unsigned.apk"
if($LASTEXITCODE){throw 'Signing failed'}
& "$PSScriptRoot/verify_offline.ps1" -Apk $apk
& $env:RECALL_PYTHON scripts/verify_assets.py $apk
if($LASTEXITCODE){throw 'Payload check failed'}
if(!$LocalOutput){
    Copy-Item -LiteralPath $apk,"$apk.manifest.txt" -Destination build
    if((Get-FileHash $apk).Hash -ne (Get-FileHash build/Lenscribe-5.1.2-Offline.apk).Hash){throw 'Copy failed'}
}
