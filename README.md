<p align="center">
  <img src="docs/images/lenscribe.svg" width="76" alt="">
</p>
<h1 align="center">Lenscribe</h1>
<p align="center">
  <strong>Offline meeting notes for Hindi, English and Hinglish</strong><br>
  Android 10+ · ARM64 · v5.1.2
</p>
<p align="center">
  <a href="docs/build.md">Build and install</a> ·
  <a href="docs/architecture.md">Architecture</a> ·
  <a href="docs/privacy.md">Privacy</a> ·
  <a href="docs/testing.md">Tests and device results</a>
</p>

Lenscribe turns a conversation into a searchable transcript with decisions, action items and deadlines. Tap an item to see the words and timestamps behind it. If you kept the audio, you can replay that part of the conversation.

Speech recognition and Gemma run on the phone. The installed app needs no account and requests no internet permission.

<p align="center">
  <a href="docs/images/library.png"><img src="docs/images/library.png" width="30%" alt="Meeting library with Auto selected and the Start meeting button"></a>
  &nbsp;
  <a href="docs/images/live.png"><img src="docs/images/live.png" width="30%" alt="Live English and Hinglish captions with two speakers and timestamps"></a>
  &nbsp;
  <a href="docs/images/note.png"><img src="docs/images/note.png" width="30%" alt="Saved note showing the Cleaned transcript and a switch to Exact"></a>
</p>
<p align="center"><sub>Library · Live captions · Saved transcript &nbsp; | &nbsp; <a href="docs/images/solo.png">View Solo mode</a><br>
Screenshots from the <a href="mobile/src/test/java/in/brecall/Preview51Test.kt">Compose preview test</a> use synthetic conversations.</sub></p>

## Key features

- **Multilingual captions.** Lenscribe chooses a Hindi, English or mixed-language recognizer for each speech segment. You can switch languages without changing a setting.
- **Meetings and voice notes.** Auto estimates speaker changes and can leave uncertain voices unlabeled. Solo keeps one speaker across pauses and language switches.
- **Decisions and tasks.** Trace an assignment or due date back to the timestamped excerpt that supports it. Mark tasks complete as you go.
- **Editable transcripts.** Compare the original speech recognition in **Exact** with grouped turns and corrections in **Cleaned**. Search across notes or within one transcript.
- **Local storage.** Keep audio for playback and recovery, delete it separately, or share text from the current view after confirmation. [See recording and export controls](docs/privacy.md).

## Getting started

**Install on Android.** This is a source release. Follow the [Windows build and installation guide](docs/build.md) to download the 14 model assets (about 1.59 GB), sign the APK and [install it over USB](docs/build.md#install-on-android). The phone needs Android 10 or newer and an ARM64 processor with FP16 and dot-product support.

**Explore the code without a phone.** With Git, JDK 17 and Python 3.11 or newer on your path, run the same host tests as [GitHub Actions](https://github.com/lucky07-07/Lenscribe/actions/workflows/ci.yml). They need no Android SDK or model downloads.

```sh
git clone https://github.com/lucky07-07/Lenscribe.git
cd Lenscribe
python scripts/test.py
```

On Windows, you can use `py -3 scripts/test.py` if the Python launcher is installed.

## Record and review

1. Get everyone’s consent. Choose **Auto → Start meeting** or **Solo → Start voice note**. Review the permission prompts, then confirm **Start microphone**.
2. Tap **Finish**. Open **Actions** or use the arrow beside the tabs to see **Decisions** and **Deadlines**.
3. Expand an excerpt to check names, dates and speaker labels. If Auto split one voice, tap the speaker count and select **Use one speaker**. **Restore speakers** reverses the change.

**Recording safeguard.** Version 5.1.2 adds a separate microphone confirmation after an unexplained recording event in 5.1.1. [Read what changed and what remains unverified](docs/privacy.md#recording-safeguard).

## How it works

Kotlin and Jetpack Compose handle the interface. Java coordinates capture and transcript processing, and Room indexes notes for search. Native C++ code connects to sherpa-onnx and ONNX Runtime for speech processing. After recording, Gemma 3 1B runs through llama.cpp to classify excerpts. Java checks the results against the transcript.

For example, if a launch and a delivery are both proposed for Monday, which one does “Drop Monday” cancel? In this [test case](tests/TemporalEvidenceTest.java), Lenscribe leaves the change unresolved. The [architecture guide](docs/architecture.md) explains these checks and the limits of language and speaker detection.

## Repository map

| Directory | Contents |
| --- | --- |
| [mobile](mobile/) | Compose screens, Room search index and UI tests |
| [android](android/) | Recording service, local journals, native inference and app resources |
| [core](core/) | Language routing, speaker matching, transcript processing and evidence checks |
| [models](models/) · [prompts](prompts/) | Model inventory, Gemma prompts and output grammar |
| [tests](tests/) · [evaluation](evaluation/) | Host tests, synthetic fixtures, replay and scoring tools |
| [scripts](scripts/) | Setup, building, signing and verification |
| [docs](docs/) · [licenses](licenses/) | Guides, screenshots and third-party notices |

## Model and runtime terms

The [model manifest](models/manifest.json) lists sources, checksums and terms for each asset. Review the [Gemma notice](licenses/Notice.txt) and [third-party terms](licenses/) before downloading or redistributing weights. This repository does not include model weights or a license for Lenscribe’s own source code.
