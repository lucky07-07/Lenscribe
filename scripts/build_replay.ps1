$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$bin=(Get-ChildItem .tools/jdk17*/bin -Directory |Select-Object -First 1).FullName
New-Item -ItemType Directory -Force build/v40|Out-Null
$jar='.tools/android-35/android.jar'
$dir="build/bench-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory $dir|Out-Null
& "$bin/javac.exe" -encoding UTF-8 --release 11 -cp $jar -d $dir core/*.java android/src/Engine.java android/src/Session.java android/src/Journal.java android/src/AudioFile.java android/src/Recall.java android/src/Microphone.java evaluation/Panel40.java
if($LASTEXITCODE){throw 'Benchmark compiler failed'}
& "$bin/jar.exe" cf build/v40/eval.jar -C $dir .
if($LASTEXITCODE){throw 'Benchmark jar failed'}
& "$bin/java.exe" -cp .tools/android-15/lib/d8.jar com.android.tools.r8.D8 --release --min-api 29 --lib $jar --output build/v40/bench.jar build/v40/eval.jar
if($LASTEXITCODE){throw 'Benchmark dex failed'}
