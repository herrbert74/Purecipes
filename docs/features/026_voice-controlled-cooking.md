# Feature 026: Voice-Controlled Cooking (Next / Back)

## Status: <span style="color:green;">🟢 ACCEPTED</span>

## Feature Overview

Add basic, hands-free voice navigation to step-by-step cooking on **Android and iOS** so cooks can move forward and backward between steps without touching the screen.

This v1 scope is intentionally minimal: on-demand activation from the cooking screen, local command matching for **next** and **back**, and **no text-to-speech (TTS)**.

## User Story

As a home cook with messy or busy hands, I want to say "next" or "back" during step-by-step cooking so I can move through recipe steps without touching my phone.

## Core Functionality

### On-demand activation

- A single microphone toggle on the cooking screen starts and stops voice command listening.
- Off by default every time the user enters the cooking screen (no automatic background listening).
- Displays a clear visual listening indicator while active.
- Automatically stops listening when leaving the cooking screen, backgrounding the app, or reaching the finished page.

### Supported commands (v1)

| Action | Example phrases |
|--------|-----------------|
| **Next step** | `next`, `next step`, `forward` |
| **Previous step** | `back`, `go back`, `previous`, `previous step` |

- Match against a small fixed phrase list on recognized transcripts.
- Apply a short cooldown/debounce after executing a command to avoid accidental double-skips.
- Trigger the same pager navigation path as manual swiping / button taps (`StepByStepCookingViewModel.nextStep()` / `previousStep()` and `HorizontalPager` scroll).

### Permissions

Request permissions **just-in-time** when the user taps the voice-control toggle (never on app launch or when simply opening a recipe).

- **Android** (`app/src/main/AndroidManifest.xml`):
  - `android.permission.RECORD_AUDIO` (runtime permission)
  - `<queries>` entry for `android.speech.RecognitionService` (Android 11+ package visibility)
- **iOS** (`iosApp/PurecipesIOSApp/Config/Info.plist`):
  - `NSMicrophoneUsageDescription`
  - `NSSpeechRecognitionUsageDescription`
  - Request both microphone and speech recognition authorization at runtime.

If permission is denied, keep voice control off and show a clear message with a graceful fallback to manual navigation (and a path to system settings if permanently denied).

## Technical Implementation

| Layer | Work |
|-------|------|
| **feature/cooking/ui** | `VoiceCommandController` abstraction (start, stop, state, command flow), command phrase matcher with debounce, cooking screen mic toggle + listening indicator, lifecycle cleanup |
| **Android** | Built-in `SpeechRecognizer` (prefer `createOnDeviceSpeechRecognizer` when available), auto-restart on result/timeout while active, handle transient errors cleanly |
| **iOS** | Built-in `SFSpeechRecognizer` + `AVAudioEngine` (prefer `requiresOnDeviceRecognition = true` when supported), restart recognition task before Apple's ~1 minute limit while active, handle `AVAudioSession` interruptions/cleanup |
| **WasmJS** | Unsupported / no-op stub (toggle hidden or unavailable on web) |
| **app / iosApp** | Manifest permission + `<queries>` on Android; `Info.plist` usage descriptions on iOS |

## Platform Considerations

- **Mobile only (Android & iOS).** WasmJS is out of scope for v1.
- Reuse built-in OS speech recognition frameworks; no third-party SDK dependencies.
- Handle audio focus / interruptions gracefully when music or podcasts are playing.
- No continuous background listening.

## Dependencies

- Feature 004: Basic step-by-step cooking (`StepByStepCookingScreen`, `StepByStepCookingViewModel`)

## Acceptance Criteria

- User can toggle voice control on/off directly from the step-by-step cooking screen on Android and iOS.
- Permissions are requested only when the user enables voice control.
- Saying "next" / "next step" advances to the next step; saying "back" / "previous" / "go back" returns to the previous step.
- Rapid duplicate transcripts do not skip multiple steps.
- Denied or unavailable speech recognition fails gracefully without blocking manual cooking navigation.
- Listening stops automatically on screen exit, app backgrounding, or when reaching the finish screen.
- Unit tests cover command phrase matching, debounce behavior, and ViewModel/UI state handling.
- WasmJS builds cleanly with no voice-control UI shown.

## Out of Scope (v1)

- Text-to-speech (TTS) / reading steps aloud
- WasmJS / web support
- Wake word detection ("Hey Purecipes")
- Timer, ingredient, or repeat-step voice commands
- Auto-start setting in Settings
- Freemium / quota gating
- Multi-language custom command localization (beyond basic platform locale handling)
