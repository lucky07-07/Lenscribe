param([Parameter(Mandatory)] [string]$Apk)
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$java=(Get-ChildItem '.tools/jdk17*/bin' -Directory|Select-Object -First 1).FullName
$bt='.tools/android-15'
& "$bt/zipalign.exe" -c -P 16 4 $Apk
if($LASTEXITCODE){throw 'Signed APK alignment failed'}
& "$java/java.exe" -jar "$bt/lib/apksigner.jar" verify --verbose $Apk
if($LASTEXITCODE){throw 'Signature verification failed'}
$permissions=& "$bt/aapt.exe" dump permissions $Apk
$permissions
$manifest=& "$bt/aapt.exe" dump xmltree $Apk AndroidManifest.xml
if($LASTEXITCODE){throw 'APK inspection failed'}
$manifest | Set-Content "$Apk.manifest.txt"
$grants=@($permissions|Where-Object {$_ -match 'uses-permission'})
# AndroidX Core protects same-app broadcasts with this package-local signature permission.
if($manifest -match 'in.brecall.Studio' -and $manifest -match 'android:protectionLevel.*0x2$'){
    $grants=@($grants | Where-Object {$_ -ne "uses-permission: name='in.brecall.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'"})
}
$expected=@('RECORD_AUDIO')
if($manifest -match 'CaptureService'){
    $expected+=@('FOREGROUND_SERVICE','FOREGROUND_SERVICE_MICROPHONE','POST_NOTIFICATIONS','MODIFY_AUDIO_SETTINGS')
}
$actual=@($grants | ForEach-Object {if($_ -match "name='android\.permission\.([A-Z_]+)'"){$Matches[1]}})
if($grants.Count -ne $expected.Count -or (Compare-Object $expected $actual)){throw 'Unexpected permission'}
foreach($attr in 'allowBackup','debuggable','usesCleartextTraffic'){
    if($attr -eq 'debuggable' -and !($manifest -match 'android:debuggable')){
        $badging=& "$bt/aapt.exe" dump badging $Apk
        if($LASTEXITCODE -or ($badging -match 'application-debuggable')){throw 'Debuggable release'}
        continue
    }
    if (!($manifest -match "android:$attr.*0x0$")){ throw "Check $attr in packaged manifest" }
}
Get-FileHash $Apk | Format-List
