"""Run the host suites without an Android SDK, model weights or a phone."""
from pathlib import Path
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SUITES = (
    "Checks", "RecallTest", "MinutesTest", "OriginalTest", "BriefingTest",
    "EnglishNotesTest", "TemporalEvidenceTest", "LongMemoryTest", "ScoreChecks",
)


def run(*args):
    subprocess.run(args, cwd=ROOT, check=True)


def main():
    sources = sorted(ROOT.glob("core/*.java")) + sorted(ROOT.glob("tests/*.java"))
    acoustic = ROOT / "evaluation/acoustic"
    sources.extend([
        acoustic / "AcousticScore.java",
        acoustic / "SyncTone.java",
        acoustic / "tests/ScoreChecks.java",
    ])
    with tempfile.TemporaryDirectory(prefix="lenscribe-test-") as out:
        run("javac", "-encoding", "UTF-8", "--release", "11", "-d", out, *sources)
        for suite in SUITES:
            limit = ["-Xmx64m"] if suite == "LongMemoryTest" else []
            run("java", *limit, "-Dfile.encoding=UTF-8", "-cp", out, "in.brecall." + suite)
    print(f"Passed {len(SUITES)} Java suites", flush=True)
    run(sys.executable, "-m", "compileall", "-q", "scripts", "evaluation")
    run(sys.executable, "-m", "unittest", "discover", "-s", "tests", "-p", "test_*.py")


if __name__ == "__main__":
    main()
