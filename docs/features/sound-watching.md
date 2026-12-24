# Sound watching and steady volume

How the radio learns what other apps are doing, and how it evens out its own sound.
What it decides from this is in [radio.md](radio.md).

## Invariants

- DiPlay needs no change, and nothing is sent to it except an ordinary "pause".
- Of a media session only two things are used: which app it belongs to, and whether it is playing.
  Titles, artists and pictures are never read, logged or kept.
- No notification is ever read.
  `SessionAccessService` does nothing in its callbacks and asks Android to disconnect it at once.
- Everything is watched only while the radio is wanted.
- The radio works without notification access, with fewer abilities.
- A repeated report without news causes no event.
  CarPlay sends a new song position all the time, and that must cost nothing.
- The radio's own session is never counted, and its own player is closed before active music is asked, except in the first cases under [Limits](radio.md#limits).
- Steady volume gives all channels the same gain and never exceeds full scale.

## Four signals

| Signal | Question | Permission | Sends events |
| --- | --- | --- | --- |
| Audio focus (`FocusGate`) | Does another app want the sound? | None | Yes |
| Media sessions (`SessionWatch`) | Is CarPlay or another app playing? | Notification access | Yes |
| Started players (`VoiceWatch`) | Is there a call, an assistant or a navigation voice? | None | Yes |
| Active music and audio mode (`CarSound`) | Is anything else heard? | None | No |

## Sessions

- "Playing" means exactly `PlaybackState.STATE_PLAYING`.
- DiPlay has three builds, and a session of any of them is CarPlay: `com.shihab.diplay`, `com.shihab.diplay.hudtest` and `com.shilapi.xcertplay`.
  One that plays is enough, and a pause goes to all of them.
- Each session is asked once when it appears.
  After that Android hands over each change.
- `carPlayAppearedAtMs` is null for a session that was there before the watch began, because it did not just appear.
- A `SecurityException` means that the access is missing.
  The setting is observed, so the access can come and go while the radio plays.

| Without notification access | Effect |
| --- | --- |
| CarPlay takes the focus | The radio stops, and one tap brings it back |
| CarPlay music ends | The radio does not come back by itself |
| The driver taps Play during CarPlay music | One pause key is sent, and the result cannot be checked |
| Calls, assistant and prompts | Still silence the radio |

Access is granted on Android's own page, which Settings opens.
Settings also shows the ADB command for a car without that page.

## Voices

Android lists every started player with its usage, but not with its app.

| Usage | Taken as | Silences the radio |
| --- | --- | --- |
| `USAGE_VOICE_COMMUNICATION` | Call | Until 5 s after it went |
| `USAGE_ASSISTANT` | Assistant | Until 5 s after it went |
| `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` | Navigation voice | Until it goes, at most 30 s |

Android 9 lists a player only while it is started.
DiPlay pauses the player of a call or of Siri when no sound arrives, so such a voice goes and comes back within one call.

A phone's ringtone may come with the usage of a navigation voice.
The radio cannot tell them apart.

## Looks at the sound

Active music and the audio mode send no event on Android 9, so the machine asks for a look with `CheckSound`.
Repeated looks happen only in these waits:

| Wait | Next look |
| --- | --- |
| An automatic start waits for other sound to end, at most 60 s unless a call lasts | 1 s |
| A gain is missing and nobody sends events of sound | 1 s in silence, 5 s with sound |
| After CarPlay music | 5 s |
| After the voice of a call or assistant, or while only the audio mode shows a call | 5 s |

- While the voice of a call is listed there is no look at all.
- What the radio makes of the end of a call is in [radio.md](radio.md#calls-and-assistants).
- A look writes to the event log only when its answer differs from the last one.

## Steady volume

The broadcast is much louder in some programmes than in others.
`SteadyVolume` evens that out inside the player, through `SteadyVolumeProcessor`.

```text
 16-bit sound -> slow gain -> compressor -> limiter -> clip
```

| Stage | Values |
| --- | --- |
| Slow gain, for each block of 100 ms | Target -22 dB, from -14 to +18 dB, no change below -48 dB or within 0.8 dB |
| Speed of the slow gain | 0.30 of the way down, 0.08 of the way up |
| Compressor | -22 dB, knee 10 dB, ratio 6, 5 ms and 200 ms, make-up 11.0 dB |
| Limiter | -2 dB, no knee, ratio 20, 2 ms and 50 ms, make-up 1.1 dB |

The switch in Settings works while the radio plays.
When it is off, the sound passes through unchanged.
