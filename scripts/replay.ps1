param([ValidateSet('default','group','mixed')][string]$Mode='default',[string]$Apk='build/Lenscribe-5.1.2-Offline.apk')
. "$PSScriptRoot/device.ps1"
Set-Location "$PSScriptRoot/.."
Invoke-RecallPhoneSession {
    Get-RecallDevice
    if((Invoke-RecallDevice shell getprop ro.product.model) -ne "CPH2805"){throw "Not the target phone"}
    "Airplane setting at start: $(Invoke-RecallDevice shell settings get global airplane_mode_on)"
    "Local model test only. Connectivity unchanged."
    $dir='/data/local/tmp/lenscribe-probe-'+(New-Guid).ToString('N')
    $audio=if($Mode -eq 'mixed'){'build/v42/group.wav'}else{'build/host30/group.wav'}
    $files=@("build/v40/bench.jar","build/libs/libreason.so","build/libs/libspeech.so","build/libs/libonnxruntime.so",
        "build/libs/libsherpa-onnx-c-api.so","prompts/original.txt","prompts/events.txt","prompts/events.gbnf",$audio,"build/ranges.txt")
    if($Mode -eq 'default'){
        New-Item -ItemType Directory -Force build/v50 | Out-Null
        Copy-Item build/v42/group.wav build/v50/mixed.wav
        if(!$env:RECALL_PYTHON){$env:RECALL_PYTHON='py'}
        & $env:RECALL_PYTHON evaluation/solo_fixture.py
        if($LASTEXITCODE){throw 'Solo fixture generation failed'}
        $files+=@('build/v50/mixed.wav','build/v50/solo.wav')
    }
    if((Invoke-RecallDevice shell dumpsys activity services in.brecall) -match 'CaptureService'){throw 'Recording service busy'}
    if((Invoke-RecallDevice shell cmd appops get in.brecall RECORD_AUDIO) -match 'running|duration=-'){throw 'Microphone busy'}
    $archive=(Invoke-RecallDevice shell pm path in.brecall).Substring(8)
    if($archive -notmatch '^/data/app/[a-zA-Z0-9_=+~./-]+/base\.apk$'){throw 'Unexpected application path'}
    if(!(Invoke-RecallDevice shell sha256sum $archive).StartsWith((Get-FileHash $Apk).Hash.ToLowerInvariant())){throw 'APK differs'}
    if(!$env:RECALL_PYTHON){$env:RECALL_PYTHON='py'}
    & $env:RECALL_PYTHON scripts/verify_assets.py $Apk | Set-Content -Encoding ascii build/ranges.txt
    if($LASTEXITCODE){throw 'Asset verification failed'}
    Invoke-RecallDevice shell mkdir $dir
    try{
        foreach($file in $files){
            $name=Split-Path $file -Leaf
            Invoke-RecallDevice push $file "$dir/$name"
            if(!(Invoke-RecallDevice shell sha256sum "$dir/$name").StartsWith((Get-FileHash $file).Hash.ToLowerInvariant())){throw 'Copy mismatch'}
        }
        Invoke-RecallDevice shell chmod 444 "$dir/bench.jar"
        & $script:adb -s $script:serial shell "cd $dir && CLASSPATH=$dir/bench.jar LD_LIBRARY_PATH=$dir timeout 720 app_process / in.brecall.Panel40 $archive $Mode"
        if($LASTEXITCODE){throw "Model probe failed: $LASTEXITCODE"}
    }finally{
        foreach($file in $files){Invoke-RecallDevice shell rm -f "$dir/$(Split-Path $file -Leaf)"}
        Invoke-RecallDevice shell rm -f "$dir/1.synthetic"
        if($Mode -eq 'default'){
            Invoke-RecallDevice shell rm -f "$dir/2.synthetic"
            Invoke-RecallDevice shell rm -f "$dir/3.synthetic"
        }
        Invoke-RecallDevice shell rmdir $dir
        "Isolated scratch removed"
    }
}
