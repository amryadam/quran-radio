# Start with the car

How the radio and its screen start by themselves, at most once for each start of the car.

## Invariants

- At most one automatic start for each boot.
- The main screen comes to the front with the radio, and only at the car start.
  With "Start with the car" off, neither starts.
- Nothing touches normal storage before the user is unlocked, and that includes `AppGraph`.
- The boot is marked on the disk before the radio starts.
  Otherwise a crash could start it again and again.
- An automatic start takes the sound from no app that it can notice.
- A tap on Play or Stop before the first trigger counts as the start of this boot.
- Late internet costs only a network callback: no polling and no time limit.

## Triggers

Three triggers are used, because a car's firmware can hold one of them back.
Each one is enough, and the first one wins.

| Trigger | Comes through |
| --- | --- |
| `LOCKED_BOOT_COMPLETED`, then the unlock | `BootReceiver` |
| `BOOT_COMPLETED` | `BootReceiver` |
| The widgets' update after the unlock | `RadioWidget.onUpdate` |

- A widget update counts only in the first 3 minutes after the car's computer started.
  Android sends the same update when a widget is placed or the app is replaced.
- Android sends no boot trigger to an app that was never opened.
  The app must be opened once after the first installation.

## Rules

```text
 trigger
    |
    +-- widget update after 3 min --------> nothing
    |
    +-- "Start with the car" is off ------> one update job
    |
    +-- this boot was handled ------------> nothing
    |
    +-- else: save the boot, show the screen, then play (automatic)
```

- A boot is recognised by Android's `BOOT_COUNT`.
  If it cannot be read, only the first trigger in this process counts.
- While the user is locked, `BootReceiver` waits for `ACTION_USER_UNLOCKED`.
- `BootReceiver` holds its broadcast until the start is done, which keeps the process alive, but for at most 5 s, locked or not.
  Other apps wait for the end of that broadcast.
  A slow disk can take longer, and the start then goes on without the broadcast.
- The update job is set only if updates are on and this boot had no good check yet.
  See [updates.md](updates.md).

What an automatic start does with other sound is in [radio.md](radio.md#two-ways-to-start).

## The screen at the start

While the car starts, its home screen and other apps still open their own pages.
In the car, DiPlay opened its page 5 s after the first trigger, and the home screen came back 2 s later.

- `AppGraph` opens the main screen at once, and looks again after 4, 8 and 12 s.
  If the screen is not in front then, it opens again.
- After 12 s it never opens by itself, because from then on the driver has chosen what is in front.
- An update or a restarted service opens no screen.
- From Android 10 on, an app may not open a page from the background.
  There only the sound starts.

## After a killed process, and after sleep

- If Android brings the service back, the radio plays only if it was wanted in the same boot.
- If the car only sleeps, there is no new boot.
  A radio that was wanted goes on when the network returns, and a stopped one stays stopped.
- There is no rule yet for a car that is switched off while its computer stays on.
