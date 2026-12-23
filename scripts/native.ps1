param([ValidateSet('speech','reason','both')]$Target='both')
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$cache=(Resolve-Path .tools).Path.Replace('\','/')
$cmake="$cache/cmake/bin/cmake.exe"
$toolchain="$cache/android-ndk-r28c/build/cmake/android.toolchain.cmake"
foreach($name in 'reason','speech'){
    if($Target -ne 'both' -and $Target -ne $name){ continue }
    $dir='llama.cpp-b6500'
    $useRouter=$name -eq 'speech'
    $output=if($useRouter){'build/routed'}else{"build/$name"}
    & $cmake -S android/native -B $output "-DROUTED_ASR=$useRouter" -G Ninja "-DCMAKE_MAKE_PROGRAM=$cache/cmake/bin/ninja.exe" "-DENGINE=$name" "-DUPSTREAM=$cache/$dir" "-DCACHE_DIR=$cache" "-DCMAKE_TOOLCHAIN_FILE=$toolchain" "-DCMAKE_BUILD_TYPE=Release" "-DANDROID_ABI=arm64-v8a" "-DANDROID_PLATFORM=android-29" "-DANDROID_STL=c++_static"
    if($LASTEXITCODE){throw "CMake failed for $name"}
    & $cmake --build $output --target $name --parallel 5
    if($LASTEXITCODE){throw "$name build failed"}
}
