# Recording and data handling

[Home](../README.md) · [Architecture](architecture.md) · [Validation](testing.md)

## Recording safeguard

During testing of 5.1.1, Android reported approximately 7.6 seconds of microphone activity in the installed app. The user reported no intentional start. A separate synthetic replay was running at the time. The available records establish that the capture service ran, but they do not establish what triggered it. The cause remains open.

In 5.1.2, choosing a mode or granting permission cannot start capture by itself. The app presents a separate **Start microphone** confirmation, dismisses it on pause and checks that the app is still in the foreground before starting the service. The [UI tests](../mobile/src/test/java/in/brecall/StudioTest.kt) exercise the start buttons and cancellation with simulated permissions.

A hands-off launch on the OnePlus produced no new microphone event. Android reported that microphone permission was off during that check. The result covers a single launch and leaves the earlier incident unresolved.

## What stays on the phone

| Data | Handling |
| --- | --- |
| Transcript, edits and timestamps | Private meeting journal. Exact preserves the original recognizer output. |
| Searchable text and metadata | Local Room database. The index can be refreshed from journals. |
| Retained audio | Local WAV for playback and recovery. About 115 MB per hour for mono 16 kHz, 16-bit audio. |
| Optional voice profiles | Local alias and voice pattern. Enrollment samples are discarded after processing. |

The [application manifest](../mobile/src/main/AndroidManifest.xml) disables Android backup, removes internet permission and keeps the capture service private to the app. The [packaging check](../scripts/verify_offline.ps1) inspects the signed APK. Model downloads happen on the developer’s machine.

## Controls

- Get consent before recording and before enrolling a speaker. Pause or finish from the recording screen or notification.
- Turn off **Keep recordings** if you do not need playback or recovery. Use **Delete audio** to remove retained audio from an existing note.
- Removing a voice profile leaves earlier notes intact. Correct speaker labels within the individual note.
- Copy, Share and Export text expose the selected content outside Lenscribe after confirmation. The receiving app controls its copy. Deleting the note cannot recall it.

Keep real recordings, personal transcripts, voice vectors, device logs and signing credentials out of repository files and issue reports. Use synthetic examples to reproduce problems.
