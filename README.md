<p align="center">
  <img src="docs/images/lenscribe.svg" width="80" alt="">
</p>
<h1 align="center">Lenscribe</h1>
<p align="center">
  Offline meeting notes for Hindi, English and Hinglish.<br>
  <strong>Android 10+</strong> · ARM64 · v5.1.2
</p>
<p align="center">
  <a href="docs/build.md">Build</a> ·
  <a href="docs/architecture.md">Architecture</a> ·
  <a href="docs/privacy.md">Privacy</a> ·
  <a href="docs/testing.md">Testing</a> ·
  <a href="https://github.com/lucky07-07/Lenscribe/actions/workflows/ci.yml">CI</a>
</p>

<p align="center">
  <img src="docs/images/library.png" width="30%" alt="Meeting library in light mode with Auto selected">
  &nbsp;
  <img src="docs/images/live.png" width="30%" alt="Live Hindi and English captions with speaker labels in dark mode">
  &nbsp;
  <img src="docs/images/note.png" width="30%" alt="Saved transcript with timestamps and the Exact and Cleaned views">
</p>
<p align="center"><sub>Library · Live captions · Transcript &nbsp; / &nbsp; Compose previews with synthetic content</sub></p>

Lenscribe turns speech into a searchable transcript, decisions and action items. Tap a result to check who said it and when. Speech recognition and Gemma run on the phone, and the installed app needs no account or internet access.

## Record and review

| Choose | Best for | How it works |
| --- | --- | --- |
| **Auto** | Meetings and interviews | Estimates speaker changes. Uncertain voices can remain unlabeled. |
| [**Solo**](docs/images/solo.png) | Dictation and personal notes | Keeps one speaker across pauses and language switches. |

1. Get everyone’s consent. Choose **Start meeting** or **Start voice note**, review permissions, then confirm **Start microphone**.
2. Tap **Finish**. Open **Actions** to review assignments or expand the tabs for **Decisions** and **Deadlines**.
3. Check names, dates and speaker labels against the source. **Exact** keeps the recognizer output. **Cleaned** groups fragments and includes edits. If Auto splits one voice, tap the speaker count and choose **Use one speaker**. **Restore speakers** reverses that change.

**Recording safeguard.** Version 5.1.2 adds a separate microphone confirmation after an unexplained recording event in 5.1.1. See [what changed and what remains unverified](docs/privacy.md#recording-safeguard).

## Run the tests

From the repository root, use JDK 17 and Python 3.11 or later. The host suite runs without an Android SDK, phone or model downloads.

```sh
python scripts/test.py
```

For a signed APK, follow the [Windows build guide](docs/build.md). It covers the Android toolchain, model downloads and signing. This repository contains source and model checksums. The release build packages the weights locally.

## Find your way around

| Directory | Responsibility |
| --- | --- |
| [mobile](mobile/) | Jetpack Compose screens, Room search index and Android UI tests |
| [android](android/) | Audio capture, note storage, native inference and app resources |
| [core](core/) | Language routing, speaker matching, transcript processing and evidence checks |
| [models](models/) · [prompts](prompts/) | Pinned model inventory, Gemma prompts and output grammar |
| [tests](tests/) · [evaluation](evaluation/) | Host tests, synthetic fixtures, replay and scoring tools |
| [scripts](scripts/) | Setup, build, signing and verification |
| [docs](docs/) · [licenses](licenses/) | Implementation guides and third-party notices |

Model and runtime terms are listed in the [manifest](models/manifest.json) and [license directory](licenses/). Review the [Gemma notice](licenses/Notice.txt) and applicable terms before downloading or redistributing weights.
