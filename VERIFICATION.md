# Final gate

**Pass** = run here and checked. **Code only** = written and reviewed, never run. **At risk** = may not hold.
No known failures. The Android app has not been compiled: Google's libraries were unreachable.

## Build and CI
| Item | Result | Evidence, or how to settle it |
|---|---|---|
| Workflow YAML, 6-space steps | Pass | File parses; every `- uses:` / `- name:` is at 6 spaces |
| No `cd tts-reader`, no duplicate paths | Pass | Searched; project sits at the root |
| `sherpa-onnx.aar` download check | Pass | Downloaded it; SHA-256 matches the workflow. Voice engine code type-checks against it |
| Signing secrets and debug fallback | Code only | Add the four secrets, push twice, install the second APK over the first |
| Manifest permissions and service | Pass | Parses; internet, wake lock, foreground service, media playback, notifications declared |
| Android app compiles | Code only | First GitHub Actions run. Send the error log if it fails |

## Data and downloads
| Item | Result | Evidence, or how to settle it |
|---|---|---|
| Second tap on "Get British voice" refused | Pass | Unit test |
| Force-close resumes sentence (EPUB and web) | Code only | Resume rule is tested. On the phone: play, force-close, reopen |
| `http://` and schemeless addresses | Pass for address handling, code only for loading | Open one of each |
| Loose text mixed with `<p>` | Pass | Unit test |

## Voice and emotion
| Item | Result | Evidence, or how to settle it |
|---|---|---|
| `"Run!" cried the old man.` is not happy | Pass | Unit test (shouted) |
| `Wait' she said.` is dialogue | Pass | Unit test |
| `she` resolves to `Mrs. Hale` | Pass | Unit test |
| Playback with screen off | Code only | Screen off for 10 minutes |
| No British voice gaps | At risk | A 2-core server needed about 0.8 s per second of audio. A slower phone will pause. Fix: Settings, "Use the phone's own voice instead" |

## Screens and blockers
| Item | Result | Evidence, or how to settle it |
|---|---|---|
| Settings persist | Code only | Change, force-close, reopen |
| Speed and pitch clamp to 0.5x-2.0x | Pass | Unit test |
| Tabs keep their own place | Code only | Tab rules are tested. Scroll two tabs and switch between them |
| ⋮ toggles Dark Mode | Code only | Tap it |
| Ad, pop-up and image toggles reach the WebView | Code only | Host matching is tested. View page, flip each toggle |

23 unit tests pass. Compose screens and Android classes were type-checked against hand-written
stand-ins and the API 23 library, which catches typos and type errors but not every real API mismatch.
