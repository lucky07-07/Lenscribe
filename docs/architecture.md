# How a meeting becomes a note

[Home](../README.md) · [Build and install](build.md) · [Privacy](privacy.md) · [Testing](testing.md)

Lenscribe runs a speech pipeline during recording and a separate reasoning stage after the meeting. Each recognized interval keeps its original timestamps so a reader can trace an action back to speech.

```mermaid
flowchart TD
    A[16 kHz mono audio] --> B[Silero voice activity detection]
    B --> C{Acoustic language scores}
    C -->|Hindi| D[BetterFlow CTC]
    C -->|English| E[Zipformer]
    C -->|Mixed or uncertain| F[Nemotron]
    D --> G[Timestamped transcript]
    E --> G
    F --> G
    G --> H[Gemma 3 1B]
    H --> I[Evidence checks]
    G --> I
    I --> J[Decisions, actions and highlights]
    G --> K[Local journal]
    J --> K
    K --> L[Room search index]
```

## Audio and language

[CaptureService](../android/src/CaptureService.java) owns foreground recording. [Session](../android/src/Session.java) coordinates audio, recognition, speaker labels and finalization. [Engine](../android/src/Engine.java) bridges the app to the [native libraries](../android/native/).

The [router](../core/LanguageRouter.java) compares English and Hindi confidence on the first 1.22 seconds and up to 1.78 seconds of a speech segment. It chooses a specialist only with consistent evidence. Short or ambiguous audio goes to the mixed route. The decision stays fixed until the segment ends.

| Component | Role |
| --- | --- |
| Silero VAD and language classifier | Find speech boundaries and estimate language probabilities |
| BetterFlow Hindi streaming CTC | Decode Hindi |
| English streaming Zipformer | Decode English |
| Nemotron multilingual transducer | Handle Hinglish, uncertain language and short speech |
| CAM++ | Produce speaker embeddings for voice matching |
| Gemma 3 1B IT, Q4_0 | Classify transcript evidence and rank excerpts locally through llama.cpp |

Each segment is decoded once. There is no Whisper pass. A strong English opening can still route a later Hindi phrase to the English decoder. Script and spelling corrections in [Cleaned](../core/Transcript.java) do not retrain the recognizer.

## Speakers and evidence

Auto compares [voice embeddings](../core/Voices.java) across turns. Solo bypasses clustering and assigns Speaker 1 throughout. Speaker labels and the person responsible for a task are separate. Someone can assign work to another person.

After speech finishes, Gemma processes batches of source lines with a [constrained grammar](../prompts/events.gbnf). [Memory](../core/Memory.java) and [DecisionGraph](../core/DecisionGraph.java) track supporting lines, revisions, cancellations and missing information. A failed inference batch falls back to source cues. A transcription error can carry through to a task, so reviewers should verify names and dates.

### When a date changes

The host tests feed transcript lines directly into the decision logic. These examples illustrate what the checks do when the words are already known.

| Transcript excerpt | Expected result |
| --- | --- |
| “Monday launch confirmed” → “Maybe launch Tuesday” | The confirmed date stays Monday. The suggestion remains a proposal. |
| “The launch is now confirmed for Wednesday” | The new confirmation supersedes Monday and retains a link to the earlier decision. |
| “Maybe launch Monday” → “Maybe deliver samples Monday” → “Drop Monday” | The date matches two subjects. The cancellation stays unresolved. |

See [revision tests](../tests/Checks.java) and [ambiguous dates](../tests/TemporalEvidenceTest.java). Microphone input adds another source of error. A missed word such as “maybe” can change what the checks see.

## Storage and presentation

[Journal](../android/src/Journal.java) stores each note, source intervals, corrections and references to retained audio. [StudioDb](../mobile/src/main/java/in/brecall/StudioDb.java) indexes entries and searchable text in Room. [Desk](../mobile/src/main/java/in/brecall/Desk.kt) holds screen state for the [Compose UI](../mobile/src/main/java/in/brecall/Studio.kt).

Exact keeps the original recognition. Cleaned can join adjacent fragments and show user edits. Recovering a note from retained audio creates a separate entry. See [data handling](privacy.md) for recording controls and export boundaries.
