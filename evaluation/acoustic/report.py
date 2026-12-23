"""Describe aggregate on-phone measurements. No speech, notes or identities."""
import json
from pathlib import Path
import sys


def ratio(n, d):
    return f'{n}/{d} ({100*n/d:.1f}%)' if d else 'unavailable'


def mean(total, count):
    return f'{total/count:.0f} ms' if count else 'unavailable'


def render(m):
    def score(a, b):
        return ratio(m[a], m[b])

    if m['matched_ms'] + m['miss_ms'] + m['confused_ms'] != m['ref_ms']:
        raise ValueError('Inconsistent frame totals')
    if m['mode'] not in (0, 3):
        raise ValueError('Unknown model')
    problem = []
    if m['playback_underflow']:
        problem.append('Playback underrun. Alignment and content scores require a repeat.')
    expected = 100000 if 'room_ppm' in m else 300000
    if abs(m['capture_ms'] - expected) > 1000:
        problem.append('Capture clock differed from the WAV by over one second. Check synchronization.')
    if m['failures']:
        problem.append('Language inference failures occurred. Treat the result as partial.')
    label = 'Automatic' if not m['mode'] else 'Hindi-led'
    errors = sum(m[k] for k in ('miss_ms','false_ms','confused_ms'))
    summary = f"{m['summary_ms']} ms" if m['summary_ms'] >= 0 else 'unavailable'
    lines = [
        '# Synthetic microphone regression · ' + label,
        '', 'Development input only. This does not measure real participants or certify a live demo.',
        '', *problem, '',
        '## Speech and attribution', '',
        f"- Word errors against the intended TTS script · {score('edits','words')}.",
        f"- English · {score('en_edits','en_words')}. Hindi · {score('hi_edits','hi_words')}. Mixed · {score('mix_edits','mix_words')}.",
        f"- {m['voices']} clusters across {m['segments']} final segments for three reference voices.",
        f"- Attributed reference time · {score('matched_ms','ref_ms')}. Quiet voice · {score('match3_ms','ref3_ms')}.",
        f"- Diarization error proxy · {ratio(errors,m['ref_ms'])} with {m['miss_ms']} ms missed, {m['false_ms']} ms false alarm and {m['confused_ms']} ms confused.",
        '', 'Word errors include spelling and script differences. Language scores assign each segment to its largest reference overlap. Across all turns, word error uses the full word stream. Speaker assignment maximizes duration over one consistent mapping. Timing uses 20 ms bins, no collar and reference turn intervals including pauses. The quieter voice has simulated distance.',
        '', '## Evidence and event matching', '',
        '| State | Reference | Predicted | Matched | Precision | Recall |',
        '|---|---:|---:|---:|---:|---:|']
    for state in ('CONFIRMED', 'ASSIGNED', 'OPEN', 'REJECTED', 'CANCELLED'):
        n, p, h = (m[state+'_'+s] for s in ('ref', 'pred', 'match'))
        if not 0 <= h <= min(n,p):
            raise ValueError('Inconsistent event totals')
        lines.append(f'| {state} | {n} | {p} | {h} | {ratio(h,p)} | {ratio(h,n)} |')
    lines += [
        '', 'This proxy requires a status match, a predefined word anchor and 200 ms of source overlap. It can miss paraphrases and accept an incomplete claim. Unmatched predictions require review.',
        '', f"- Across all reference actions, owners · {score('correct_owner','ASSIGNED_ref')}, deadlines · {score('correct_date','ASSIGNED_ref')}, both · {score('correct_action','ASSIGNED_ref')}.",
        f"- Matched active events with predecessor links · {m['revisions_linked']}. A link alone does not verify a revision.",
        f"- Matched evidence selected for briefing · {m['summary_decisions']} decisions and {m['summary_actions']} actions.",
        '', '## Worker timing and resources', '',
        f"- Capture · {m['capture_ms']} ms. First draft · {mean(m['preview_sum_ms'],m['previews'])} mean across {m['previews']} previewed segments. Final caption after segment end · {mean(m['lag_sum_ms'],m['segments'])} mean. Screen rendering is excluded.",
        f"- Isolated briefing · {summary}. Notes after stop · {m['notes_ms']} ms. Observed with journal completion and polling · {m['observed_stop_ms']} ms.",
        f"- ASR time / processed audio · {score('asr_ms','audio_ms')}. CPU · {m['cpu_ms']} ms. Sampled peak PSS · {m['peak_mib']} MiB. Peak queue · {m['queue']}. Max Android thermal status · {m['thermal']}.",
        f"- Language batches · {m['batches']}. Failures · {m['failures']}. Malformed responses · {m['malformed']}. Playback underruns · {m['playback_underflow']}.",
        '', f"Playback SHA-256 · `{m['playback_sha256']}`", '']
    if 'room_ppm' in m:
        lines += [
            '## Matched 100-second trial', '',
            f"- Room floor · {m['room_ppm']} parts per million of full scale (0 means disabled). Gain · {m['gain_percent']}%.",
            f"- Frame RMS p10 / p50 / p90 · {m['rms_p10_dbfs']} / {m['rms_p50_dbfs']} / {m['rms_p90_dbfs']} dBFS.",
            f"- Unclear turns · {m['unclear']} ({m['unclear_ms']} ms). Mixed · {m['mixed']}. Empty final decodes · {m['filtered']}. Six-second nonempty finals · {m['six_second_finals']}.",
            f"- First draft p50 / p95 · {m['draft_p50_ms']} / {m['draft_p95_ms']} ms. Final from onset · {m['final_p50_ms']} / {m['final_p95_ms']} ms. Negative means unavailable.",
            f"- Shadow centering · {score('center_matched_ms','ref_ms')} with {m['center_clusters']} clusters. Never used for ownership.",'']
    return '\n'.join(lines)


if __name__ == '__main__':
    path = Path(sys.argv[1])
    report = render(json.loads(path.read_text('utf8')))
    path.with_suffix('.md').write_text(report, 'utf8')
    print(report)
