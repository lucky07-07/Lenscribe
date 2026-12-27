# Tests and device results

[Home](../README.md) · [Build and install](build.md) · [Privacy](privacy.md)

## Host tests

Run from the root with JDK 17 and Python 3.11 or later.

```sh
python scripts/test.py
```

The [GitHub workflow](../.github/workflows/ci.yml) runs this command for pushes to main and pull requests. Nine Java suites cover evidence handling, revisions, temporal references, language routing, transcript presentation and scoring. Nine Python tests cover metric calculations and a simulated acoustic protocol. These checks require no phone or model weights.

For the Compose screens and storage layer, install the [Android build tools](build.md) and run the following command.

```sh
gradle -p mobile testDebugUnitTest
```

[StudioTest](../mobile/src/test/java/in/brecall/StudioTest.kt) covers mode selection, confirmation, speaker correction, persistence and navigation. [Preview51Test](../mobile/src/test/java/in/brecall/Preview51Test.kt) draws the library, Solo mode, live captions and a saved transcript using synthetic content. To regenerate just the screenshots, run the preview test from the repository root.

```sh
gradle -p mobile testDebugUnitTest --tests 'in.brecall.Preview51Test' --rerun-tasks
```

Inspect `library.png`, `solo.png`, `live.png` and `note.png` in `mobile/build/preview51/` before replacing the [published screenshots](images/). The preview injects example text directly into the UI. It illustrates the screens without testing recognition accuracy.

## 5.1.2 on a OnePlus CPH2805

The signed update retained the original app installation. The APK on the phone matched the original build, and all 14 packaged assets passed verification.

| Observation | Result |
| --- | ---: |
| Cold activity launch | 1.371 s |
| Speech model initialization | 28.860 s |
| Capture service active during seven follow-up checks | 0 of 7 |
| New Android microphone operations observed | 0 |

The phone remained connected. Microphone permission was off. This was a hands-off startup check. It did not measure live recording, airplane-mode behavior, battery life or recognition accuracy. See the [5.1.1 microphone incident](privacy.md#recording-safeguard).

## Earlier synthetic measurements

These measurements come from 5.1.1 using generated audio in a separate process. Elapsed times exclude initialization and model reloads between cases.

| Fixture | Audio | Processing | Observation |
| --- | ---: | ---: | --- |
| Auto, group | 54.06 s | 38.04 s | 18 saved intervals. Expected script in 15 of 18 turns. |
| Auto, mixed sentence | 8.68 s | 14.92 s | Cleaned text matched the fixture in the final live turn and reopened note. |
| Solo, separated turns | 15.12 s | 10.24 s | All four intervals kept Speaker 1. |

The group test had 25 word edits across 115 reference words. The fixtures were used during development and cannot establish general accuracy. Check speaker identity, names and dates against the original speech.

## Optional synthetic replay

The [replay harness](../evaluation/Panel40.java) consumes generated WAV files. The [device script](../scripts/replay.ps1) targets the tested CPH2805 and requires the same signed APK on disk and on the phone. It stages synthetic files in a temporary device directory. It checks for active capture before starting. Run this only on a designated test device with authorization. Keep microphone access denied during synthetic tests.

Fixture generation needs NumPy, ONNX Runtime and `kokoro_onnx`, with `kokoro-v1.0.onnx` and `voices-v1.0.bin` in `.tools/tts/`. The fixture generators depend on the timing of these assets. A different release can change the generated durations.

After building and installing the matching APK, use PowerShell 7 with UTF-8 output.

```powershell
py evaluation/group_fixture.py
py evaluation/mixed_fixture.py
./scripts/build_replay.ps1
./scripts/replay.ps1 -Mode default | Tee-Object build/replay.log
py evaluation/score_group.py build/replay.log
py evaluation/mixed_fixture.py build/replay.log
```

The default run derives a [Solo fixture](../evaluation/solo_fixture.py) from the group WAV. It checks routing, Gemma batches, note recovery and speaker assignment. Keep generated audio and logs under `build/`.
