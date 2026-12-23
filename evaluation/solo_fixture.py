"""Use four separated turns of synthetic voice 1 from the fixed host30 panel."""
from pathlib import Path
import wave

out = Path("build/v50/solo.wav")
out.parent.mkdir(exist_ok=True, parents=True)
with wave.open("build/host30/group.wav") as src, wave.open(str(out), "wb") as dst:
    assert (src.getframerate(), src.getnchannels(), src.getsampwidth()) == (16000, 1, 2)
    assert 54000 <= src.getnframes() / 16 <= 54100
    dst.setparams(src.getparams())
    for start, end in [(0, 3380), (9240, 12700), (21340, 24760), (32380, 35240)]:
        src.setpos(start * 16)
        dst.writeframes(src.readframes((end - start) * 16))
        dst.writeframes(bytes(16000))
