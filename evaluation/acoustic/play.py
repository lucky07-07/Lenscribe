"""Play a marked synthetic WAV only after manual consent in the isolated trial app."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
from threading import Event
import time

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / 'build' / 'acoustic' / 'short'


def prepare(digest, gain):
    import numpy as np
    from scipy.signal import resample_poly
    import soundfile as sf
    sys.path.insert(0, str(ROOT / '.tools' / 'tts' / 'audio'))
    import sounddevice as sd
    path = DATA / 'speaker-test.wav'
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest.lower():
        raise ValueError('Unexpected playback file')
    pcm, rate = sf.read(path, dtype='float32')
    if rate != 24000 or pcm.shape != (2414400,) or not np.isfinite(pcm).all():
        raise ValueError('Expected a 100 s synthetic mix with a 600 ms sync prefix')
    matches = [(i, d) for i, d in enumerate(sd.query_devices())
               if d['name'].startswith('Speakers (Realtek') and d['max_output_channels'] >= 2
               and sd.query_hostapis()[d['hostapi']]['name'] == 'Windows WASAPI']
    if len(matches) != 1:
        raise RuntimeError('Expected exactly one Realtek loudspeaker endpoint')
    index, device = matches[0]
    settings = dict(device=index, channels=2, samplerate=48000, dtype='float32')
    sd.check_output_settings(**settings)
    signal = resample_poly(pcm, 2, 1) * gain
    # Boost only the 120 ms pre-roll marker. Scored speech is unchanged.
    signal[19200:24960] *= 3
    if np.max(np.abs(signal)) > 0.38:
        raise ValueError('Playback level exceeds the development limit')
    print(device['name'], 'WASAPI 48000 Hz, playback gain',gain,'duration', len(signal)/48000, flush=True)
    return settings, np.repeat(signal[:, None], 2, axis=1), sd.OutputStream


def run(args, settings, samples, stream):
    def adb(*command):
        result = subprocess.run([args.adb, '-s', args.device, *command], capture_output=True, timeout=12)
        if result.returncode:
            raise RuntimeError('Trial process or USB connection unavailable')
        return result.stdout.decode('utf-8', errors='replace').strip()

    pkg = 'in.brecall.trial'
    activity = pkg + '/in.brecall.AcousticTrial'
    if args.phase3:
        # Switch only on a fresh activity. Never force-stop a running capture.
        activity_args = ['--ez', 'hindiLed', 'true']
    else:
        activity_args = []
    if getattr(args,'room',False):
        activity_args.extend(['--ez','room','true'])
    since = int(adb('shell', 'date', '+%s'))
    state = adb('shell', 'cmd', 'appops', 'get', pkg, 'RECORD_AUDIO')
    if 'running' in state or 'duration=-' in state:
        raise RuntimeError('Trial microphone still active')
    result = adb('shell', 'am', 'start', '-W', '-S', '-n', activity, *activity_args)
    if 'Status: ok' not in result:
        raise RuntimeError('Could not open the isolated test')
    pid = adb('shell', 'pidof', pkg)
    if not pid.isdigit():
        raise RuntimeError('Missing test process')
    print('Trial opened. Waiting for manual start and microphone permission.', flush=True)
    start = time.monotonic()
    deadline = start + 420
    seen = set()
    ready = playing = capturing = False
    output = None
    last_progress = 0
    stop = Event()
    pool = ThreadPoolExecutor(max_workers=1)

    def play():
        drops = 0
        for i in range(0, len(samples), 12000):
            if stop.is_set():
                break
            drops += int(output.write(samples[i:i+12000]))
        return drops

    log = ['logcat', '-d', '--pid='+pid, '-v', 'epoch', '-s', 'RecallTrial:I']
    try:
        while time.monotonic() < deadline:
            now = time.monotonic()
            if now - last_progress >= (4 if capturing else 0.6):
                last_progress = now
                if adb('shell', 'pidof', pkg) != pid:
                    raise RuntimeError('Test process changed')
                for line in adb(*log).splitlines():
                    if line in seen:
                        continue
                    seen.add(line)
                    match = re.search(r'\bRecallTrial\s*:\s*(.+)$', line)
                    if not match or float(line.split()[0]) < since:
                        continue
                    event = match[1].strip()
                    if event == ('READY_PHASE3' if args.phase3 else 'READY_AUTOMATIC'):
                        ready = True
                    elif event == 'ARMED' and ready and not playing:
                        output = stream(**settings, latency='high')
                        output.start()
                        playing = True
                        started = time.monotonic()
                        deadline = started + 450
                        print('Room confirmation received, playing sync and synthetic mix.', flush=True)
                        # Separate blocking audio writer so a slow USB read cannot starve playback.
                        writer = pool.submit(play)
                    elif event == 'CAPTURING' and playing:
                        capturing = True
                    elif event.startswith('METRICS ') and capturing:
                        stats = json.loads(event[8:])
                        if not all(re.fullmatch(r'[A-Za-z0-9_]+', k) and type(v) is int for k, v in stats.items()):
                            raise ValueError('Rejected nonnumeric metrics')
                        if stats.get('mode') != (3 if args.phase3 else 0):
                            raise ValueError('Unexpected profile')
                        underflow = int(writer.result(timeout=8))
                        stats['playback_underflow'] = underflow
                        stats['gain_percent'] = 18
                        stats['playback_sha256'] = args.sha.lower()
                        path = DATA / time.strftime('results-%Y%m%d-%H%M%S.json')
                        with path.open('x', encoding='utf-8') as f:
                            json.dump(stats, f, indent=2, sort_keys=True)
                        print(path.name, json.dumps(stats), flush=True)
                        return
                    elif re.fullmatch(r'(?:CHECK_|FAILED_|NO_SYNC|INCOMPLETE_|MODEL_INIT|ABORTED|MIC_PERMISSION)\w*', event):
                        raise RuntimeError(event)
                    if re.fullmatch(r'(?:READY_[A-Z0-9]+|ARMED|CAPTURING|CAPTURE_SECONDS \d+)', event):
                        print(event, flush=True)
            if playing and writer.done():
                writer.result()
            if playing and not capturing and time.monotonic()-started > 16:
                raise RuntimeError('Sync not confirmed. Playback stopped.')
            time.sleep(0.18)
        raise TimeoutError('Test timeout')
    finally:
        stop.set()
        pool.shutdown(wait=True)
        if output is not None:
            output.close()


if __name__ == '__main__':
    cli = argparse.ArgumentParser()
    cli.add_argument('--sha', required=True)
    cli.add_argument('--device')
    cli.add_argument('--adb')
    cli.add_argument('--phase3', action='store_true')
    cli.add_argument('--room', action='store_true')
    args = cli.parse_args()
    settings, samples, stream = prepare(args.sha, .18)
    if args.device and args.adb:
        run(args, settings, samples, stream)
    else:
        print('Preflight only. No playback or device access.')
