# Radio

The state machine that decides when the radio sounds, the controller that carries it out, and the player.
What the radio hears of other apps is in [sound-watching.md](sound-watching.md).

## Invariants

- The radio sounds only while it is wanted, is online, holds audio focus, waits for nothing and has no mute reason.
- Every loss of focus silences it at once.
  It never plays at half volume.
- It never starts or comes back by itself during a call, an assistant or other sound that it can notice.
  The two known exceptions are under [Limits](#limits).
- It is silent while a call or an assistant is seen, and until 5 quiet seconds have passed after it.
  No gain of focus, no tap on Play and no return of the internet shortens them.
- It never asks for a lost focus again by itself while Android shows any other player, or when nothing explained the loss.
  Only a navigation voice that is ignored does not count.
- After Stop it stays silent until the next Play or the next car start.
- Play never stops the radio, and Stop never starts it.
- After giving way to another app it does not come back by itself.
- It is wanted on the disk before the first sound.
- `RadioMachine` stays pure: no Android class, no clock, no stored state.
- Every wait ends, or the driver can end it with Stop.
- When the radio is no longer wanted, no timer is left.
- Only the two addresses in `StreamSource` are used.
  An address that they lead to carries a short-lived token and is never saved, logged or written in code.

`InvariantTest` checks the first rules with 6,000 random histories, and the rule of the call after every single event.

## Phases

`RadioState` keeps separate facts, and `phase` is derived from them.
The first row that is true wins.

| Phase | True when | Large button |
| --- | --- | --- |
| `STOPPED` | Not wanted, and the driver ended it or it never started | Play |
| `GAVE_WAY` | Not wanted, and CarPlay music or another app ended it | Play |
| `YIELDED` | Waits for CarPlay music to end | Play |
| `CHECKING_SOUND` | Lost the focus, and looks for 3 s who plays | Stop |
| `WAITING_FOR_INTERNET` | Not online | Stop |
| `PAUSING_CARPLAY` | Asked CarPlay to pause after a tap on Play | Stop |
| `WAITING_FOR_QUIET` | An automatic start waits for other sound to end | Stop |
| `INTERRUPTED` | A mute reason is true | Stop, or Play when [only a tap helps](#when-no-gain-comes) |
| `RETRYING` | Both streams failed, waits for the next round | Stop |
| `PLAYING` | The player sounds and the focus is held | Stop |
| `CONNECTING` | Everything else | Stop |

Mute reasons: the focus is away or only promised, a call or assistant that is [not over yet](#calls-and-assistants), or a navigation voice that is not ignored.

## Two ways to start

| | Driver taps Play | Automatic (car start, restart by Android, after an update) |
| --- | --- | --- |
| CarPlay music plays | Asks it to pause, waits up to 3 s | Yields |
| Another app plays | Takes the focus | Waits up to 60 s, then gives way |
| Call or assistant that is not over yet | Waits without a limit | Waits. The 60 s start again while it lasts |
| Navigation voice already open | Ignored until it goes | Counts as other sound |
| Any other player, such as a ringtone or an alarm | Takes the focus | Counts as other sound |
| No internet | Waits without a limit | Waits without a limit |

- A start that had to wait for internet goes on by the automatic rule, even after a tap.
  The driver may have started something else meanwhile.
- If CarPlay does not pause within 3 s, the radio yields and says "Pause CarPlay music first".
  A second tap then wins: it asks for the pause again and does not wait.
- Without notification access the radio cannot see CarPlay.
  A tap on Play then sends one ordinary pause key if music is active.

## Calls and assistants

DiPlay pauses its voice player in the gaps of a call, and Android 9 then no longer lists it.
A player that is gone therefore does not mean that the call is over.

```text
 voice seen, or audio mode not normal
        |
        v
 call: silent, no timer while the voice is listed
        |
        | voice gone, or first normal look
        v
 5 quiet seconds -- voice comes back ------> call
        |
        v
 look at the audio mode -- not normal -----> call
        |                                    (next look in 5 s)
        v
 over: unmute, connect or ask for the focus
```

- One rule holds in every state: `callMutes` is true from the first sign of a call until it is over.
- The wait for the audio mode has no limit.
- A mode that was not normal must stay normal for 5 s, from one look to a later one.
- Stop ends the wait at once, and a Play right after it still waits for the rest of the 5 s.
- A tap on Play brings the audio mode with it.
  If that shows a call, a radio that plays falls silent.
- A navigation voice has no such wait: the radio is back at once.

## Audio focus

| Event | What follows |
| --- | --- |
| Granted | Connects, or unmutes when nothing else mutes |
| Delayed | `INTERRUPTED` until the gain comes |
| Refused at a start or a return | Gives way |
| Lost for a moment, also "may duck" | Mutes at once |
| Gain | Unmutes, or connects again, but never before a call is over |
| Lost for good, without notification access | Gives way |
| Lost for good, with access | Mutes, and judges after 3 s |

```text
 focus lost for good
        |
        v
 mute, wait 3 s, look at the sound
        |
        +-- CarPlay plays --------------------> yield
        |
        +-- CarPlay just connected, nobody
        |   plays, fewer than 3 in 10 min ----> take focus back,
        |                                       after a call or
        |                                       another player
        |
        +-- CarPlay played since the loss,
        |   no other app plays ---------------> yield
        |
        +-- CarPlay is there and a player of
        |   music was open, no other app -----> yield until
        |                                       it closes
        |
        +-- anything else --------------------> give way
```

CarPlay takes the focus when it connects, even without music.
"Just connected" means that its session appeared at most 3 s before or after the loss.

### When no gain comes

Some car firmware takes the focus for a moment and never gives it back.
But a missing gain can also mean that somebody still holds the focus, so the radio asks again only when it saw who took it.

```text
 focus lost for a moment, or only promised
        |
        v
 somebody is seen --------------------------> wait for the end,
        |                                     no limit
        | nobody, or nobody any more
        v
 5 s with the player still open for a gain
        |
        v
 close the player, look every second
        |
        v
 10 s of silence --- somebody was seen -----> ask for the focus
        |
        +----------- nobody was ever seen --> offer Play, no timer
```

- "Seen" means a call, an assistant, a navigation voice, any other player, a session that plays, active music, or an audio mode that is not normal.
- It counts from the loss on, also if it began before.
  Each loss needs its own sign.
- The player closes first, since the radio's own muted player would count as active music.
- A refusal starts the 10 s again.
- While Play is offered, the state says "Paused. Tap Play to go on".
  A gain still brings the radio back, and one tap asks for the focus at once, unless a call is seen.
- Somebody who appears later explains the loss too, and the radio then asks after the end.

## CarPlay music

"Yield" means: keep the stream ready without a sound, give up the focus, stay wanted, and wait.

- The radio comes back when all has been quiet for 0.5 s: no session plays, no call, assistant, navigation voice or other player, a normal audio mode and no active music.
  When a song was skipped in the car, the iPhone reported no pause at all, so this time is not for songs.
  It is for calls and Siri: the music pauses first, and their sound is seen a moment later.
- After a call it still waits for the 5 s of the call, which run at the same time.
- Active music is not asked while DiPlay's session is there.
  In the car its silent track stayed open for 6 s after the music, and its session passes on what the iPhone itself says.
- There is no time limit on this wait.
- After three returns in 10 minutes that were lost again within 10 s, the radio waits for 30 quiet seconds instead of half a second.
  Otherwise it would come and go while somebody opens one short video after the other.
- An app on the phone, such as Twitter, can open CarPlay's sound while DiPlay's session goes on saying "paused".
  In the car, Twitter sent plain silence for 56 s.
  The radio then waits until no other player of music is open (`waitsForTrack`), and comes back 0.5 s later.
  If the session says "playing" meanwhile, it also tells the end again.
- The wait ends with `GAVE_WAY` when the setting "Resume after CarPlay music" is switched off or notification access is taken away.
- If the internet is missing when the 0.5 s end, the radio waits for it without asking for the focus.
  When the internet is there, it still waits for silence.

## The stream that is kept ready

A new connection takes about 3 s, so the player goes on loading while the radio may not sound.
The driver then hears the radio at once.

```text
 connected, sounding or muted
        |
        | yields, or muted for 30 s, or no gain came
        v
 held: paused player that goes on loading
        |                 |                  |
        | may sound       | network lost     | Stop, gives way
        v                 v                  v
 sound at once      loads again with     closed
                    the next network
```

- `held` in the state says so, and `player` is `IDLE` meanwhile: nothing can be heard.
- The paused player has no active sound track, so Android and other apps do not take it for music.
- Every 10 s it moves on to the live sound, which is already loaded.
  After a failure it tries again at the same moment.
- There is no time limit, and it uses as much data as playing: about 167 MB an hour, measured in the car.
- Only the official stream is held.
  The relay cannot move on to the live sound, so it is closed.

## Streams

| | Official | Relay |
| --- | --- | --- |
| Kind | HLS | A plain stream |
| When | First in every round | When the official one fails |
| Counts as failed without sound after | 20 s | 8 s |

- When both have failed, the next round starts after 2, 4, 8, 16 and then every 20 s.
- 30 s of steady play reset that count.
- The radio stays on the relay while the relay plays well.
- A new default network resets everything and connects again with the official stream.
  Without a network nothing is tried.
- Falling behind the live window is no failure: the player jumps to live.
- After 30 muted seconds the player pauses, and the stream is only [kept ready](#the-stream-that-is-kept-ready).
- Android's "validated" flag is not needed, because the car has no Google services.

`Media3StreamPlayer` switches off Media3's own focus handling and the video track.
It also switches off the track for data beside the sound, because Media3 wakes up 100 times a second for such a track.
The speed is fixed at 1, so a recitation is never stretched to follow the live sound.
It holds 15 to 30 s of sound, and it exists only while it is connected or held.

## Timers

The lengths are constants of `RadioMachine`.
Starting a timer replaces a running one, and each one checks that it still applies.

| Timer | Length | Purpose |
| --- | --- | --- |
| `LOSS_CHECK` | 3 s | Wait after a loss before judging who plays |
| `CALL_END` | 5 s | Silence after a call or assistant, then a look at the audio mode |
| `QUIET` | 0.5 s, 30 s after three short returns, or the rest of the 5 s after a call | Silence after CarPlay music |
| `CARPLAY_PAUSE` | 3 s | Wait for CarPlay to pause |
| `GUIDANCE_LIMIT` | 30 s | A navigation voice open longer than this is ignored |
| `MUTE_LIMIT` | 30 s | A muted player pauses and is only kept ready |
| `STALL` | 20 s, relay 8 s | No sound counts as a failure |
| `STEADY` | 30 s | Play that resets the failure count |
| `RETRY` | 2, 4, 8, 16, 20 s | Wait after a failed round |
| `RECOVERY` | 1 s or 5 s | Next look while a gain is missing |
| `OTHER_SOUND_LIMIT` | 60 s | Longest wait of an automatic start |
| `SOUND_CHECK` | 1 s | Next look during that wait |

`GUIDANCE_LIMIT` goes on while the radio yields, so that a navigation voice left open does not hold it back by itself.
Its stream may still count as active music, see [Limits](#limits).

## Limits

- While CarPlay is connected but silent, an automatic start and the return after CarPlay music do not ask for active music, because CarPlay's open and silent track counts as music.
  An app that plays without a media session is then not noticed.
- When the radio takes the focus back from a silent CarPlay, active music is not asked either.
  Its own muted player would count.
- After a navigation voice was open for 30 s it is ignored until it closes.
  Later prompts in the same open stream then sound over the radio.
- Android 9 counts a navigation stream that stays open as active music, also when it gives only silent sound.
  The voice itself is ignored after 30 s, but wherever the radio asks for active music it stays on the safe side.
  Without DiPlay's session the return after CarPlay music then waits until that stream closes or the driver taps Play.
  The wait for a missing gain lasts until the stream closes, or until the driver taps Stop and then Play.
- A player of another kind that some app never closes holds back every start and return by itself.
  A start with the car then gives way after 60 s, and one tap on Play helps.
  DiPlay's own silent tracks are music and navigation voices, so they do not do this while its navigation audio channel is 0.
- Another app that plays with exactly the radio's own attributes is noticed only as active music.
- Without notification access and with CarPlay music, both can sound until the driver pauses one of them.
