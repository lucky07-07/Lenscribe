$ErrorActionPreference='Stop'
$script:adb=Join-Path $PSScriptRoot '../.tools/platform-tools/adb.exe'

# Match benchmark_device.py. Keep ownership across the whole synchronous
# operation, including prompts and startup checks between ADB commands.
function Invoke-RecallPhoneSession([Parameter(Mandatory)][scriptblock]$Action) {
    $mutex=[System.Threading.Mutex]::new($false,'Local\BRecallUsbBenchmark')
    $owned=$false
    try {
        try {
            $owned=$mutex.WaitOne(0)
        } catch [System.Threading.AbandonedMutexException] {
            # WaitOne grants ownership even when it reports abandonment.
            $owned=$true
            throw 'Previous USB session ended unexpectedly. Confirm the phone is idle before retrying.'
        }
        if(!$owned){throw 'USB phone busy. Retry after the current session finishes.'}
        & $Action
    } finally {
        if($owned){$mutex.ReleaseMutex()}
        $mutex.Dispose()
    }
}

function Get-RecallDevice {
    $devices=@(& $script:adb devices | Where-Object {$_ -match '^\S+\s+device$'})
    if ($devices.Count -ne 1) { throw 'Connect exactly one unlocked phone over USB and authorize debugging.' }
    $serial=($devices[0] -split '\s+')[0]
    if ($serial.Contains(':') -or $serial.StartsWith('emulator-') -or $serial.Contains('tls-connect')) {throw 'Use a physical USB phone.'}
    $script:serial=$serial
}
function Invoke-RecallDevice {
    $result=& $script:adb -s $script:serial @args
    if($LASTEXITCODE){ throw "ADB command failed ($LASTEXITCODE)" }
    return $result
}
function Get-RecallHardware {
    Get-RecallDevice
    foreach($key in 'ro.product.manufacturer','ro.product.model','ro.product.marketname','ro.soc.model','ro.build.version.release','ro.build.version.sdk','ro.build.version.oplusrom','ro.product.cpu.abilist'){
        "$key = $(Invoke-RecallDevice shell getprop $key)"
    }
    Invoke-RecallDevice shell cat /proc/meminfo | Select-String 'MemTotal|MemAvailable' | ForEach-Object Line
    Invoke-RecallDevice shell cat /proc/cpuinfo | Select-String 'Features' | Select-Object -First 1 -ExpandProperty Line
    Invoke-RecallDevice shell getconf PAGE_SIZE
    Invoke-RecallDevice shell df -h /data
    Invoke-RecallDevice shell dumpsys SurfaceFlinger | Select-String 'GLES:' | Select-Object -First 1 -ExpandProperty Line
    "Airplane = $(Invoke-RecallDevice shell settings get global airplane_mode_on)"
}
