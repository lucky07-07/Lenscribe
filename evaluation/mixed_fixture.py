"""Synthesize a single development fixture locally. Never include it in the APK."""
from pathlib import Path
import sys
import re
import wave

sentence = "Good morning everyone, आज हम अपने AI application के development progress के बारे में discuss करेंगे।"

def check(path):
    text = Path(path).read_text(encoding="utf-8-sig")
    live = re.findall(r"^Live turn (.*)$", text, re.M)
    saved = re.findall(r"^Saved turn (.*)$", text, re.M)
    expected = "Speaker 1 | " + sentence
    if live[-1:] != [expected] or saved != [expected]:
        raise ValueError("Mismatch in the last live or reopened turn. Inspect the synthetic panel log.")
    if not re.search(r"^Exact intervals=[1-9][0-9]*$", text, re.M) or "failures=0 errors=\n" not in text or "PASS recovery" not in text:
        raise ValueError("Incomplete or failed replay")
    print("PASS exact final live and saved turn, Speaker 1, retained source intervals")


def synthesize():
    root = Path(".tools/tts")
    sys.path[:0] = [str(root/"site"), str(root/"deps")]
    import numpy as np
    import onnxruntime as ort
    from kokoro_onnx import Kokoro
    options = ort.SessionOptions()
    options.intra_op_num_threads = 3
    options.log_severity_level = 3
    session = ort.InferenceSession(str(root/"kokoro-v1.0.onnx"), sess_options=options,
                                   providers=["CPUExecutionProvider"])
    voice = Kokoro.from_session(session, str(root/"voices-v1.0.bin"))
    spoken = sentence.replace("AI ", "A I ")
    parts = re.findall(r"[\u0900-\u097f][\u0900-\u097f\s,.?!]*|[A-Za-z][A-Za-z\s,.!?'-]*", spoken)
    phonemes = " ".join(voice.tokenizer.phonemize(
        x.strip().replace("।", "."), lang="hi" if ord(x[0]) > 128 else "en-us") for x in parts)
    wav, sr = voice.create(phonemes, voice="hm_omega", speed=.95, is_phonemes=True)
    audio = np.interp(np.arange(0, len(wav), sr / 16000), np.arange(len(wav)), wav).astype("<f4")
    dest = Path("build/v42/group.wav")
    dest.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(dest), "wb") as out:
        out.setparams((1, 2, 16000, 0, "NONE", "NONE"))
        for samples in (np.zeros(4800), audio, np.zeros(8500)):
            out.writeframes((np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes())

if __name__ == "__main__":
    if len(sys.argv) == 1:
        synthesize()
    else:
        check(sys.argv[1])
