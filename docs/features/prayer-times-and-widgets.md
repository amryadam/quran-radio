# Prayer times and widgets

Prayer times from the car's position, and the three widgets of the home screen.
They share one document because the prayer widget is the reason for the only alarm of the app.

## Invariants

- Prayer times are calculated on the device, and the position never leaves it.
- The approximate place comes from the internet address, which the asked service sees, as every server does.
  Nothing else about the car is sent.
- Without a position there are no prayer times.
  Cairo is never used in its place.
- The app asks for the location only after a tap on "Show prayer times", and never at the car start.
  That permission counts for both ways to a position, so without it the internet is not asked either.
- The GPS is switched on only while the app is open, for at most 60 s.
- A position from the GPS that is younger than 24 hours is never replaced by an approximate one.
- The event log never says where the car is, also not the city.
- The position is kept rounded to 0.01 degrees, about 1 km.
- Play and Stop on a widget are two different actions, so an old widget never does the opposite of its label.
- Old programme data never stays on a widget while the radio is stopped or waits for CarPlay music.
- No letter is cut.
  A line that does not fit is left out, and only a programme title may lose whole words at its end.
  The next programme is left out when not one word of its title fits beside its time.
- The app never sends a colour to a widget.
- There is one alarm.
  It exists only while a prayer widget is placed, and it never wakes a sleeping car.
- Widgets have no periodic update by Android.

## Prayer times

`PrayerCalculator` uses the adhan2 library.

| Setting | Method |
| --- | --- |
| Automatic, zone `Asia/Riyadh` | Umm al-Qura |
| Automatic, zone `Africa/Cairo` | Egyptian |
| Automatic, any other zone | Muslim World League |
| Chosen by the driver | One of these three |

- With Umm al-Qura, Isha is 30 minutes later in Ramadan.
- Asr follows the standard rule (`Madhab.SHAFI`).
- The next prayer is one of five, because sunrise is no prayer.
  After Isha it is tomorrow's Fajr.
- It is looked for from yesterday to the day after tomorrow, by the car's date.
  Isha can come after midnight, and the car's zone can be far from the place.
- The times shown are those of the day that holds the next prayer.
  Only after the last prayer of the car's day do its times stay until midnight, with none of them marked.
- Where the sun does not rise or set on a day, there are no times.

### The iqama

After an adhan the app counts down to the iqama, and then to the next prayer.

| Prayer | Minutes from the adhan to the iqama | In Ramadan |
| --- | --- | --- |
| Fajr | 25 | 15 |
| Dhuhr | 20, and none on Friday | The same |
| Asr | 20 | The same |
| Maghrib | 10 | The same |
| Isha | 20 | 15 |

- These are the minutes that the Ministry of Islamic Affairs of Saudi Arabia tells its mosques.
  A mosque can still differ.
- So there is an iqama only with the method Umm al-Qura.
  Elsewhere each mosque decides, and a wrong time is worse than none.
- On Friday the sermon follows the adhan of Dhuhr, so the app goes on to Asr at once.
- While the iqama is awaited, the main screen and the prayer widget show its time in the place of the next prayer.
  The list of the day and the dial go on to show the adhan times only.

## Position

- The last known GPS position is read when the radio starts and when the app opens.
  This does not switch the GPS on.
- If there is no position, or it is older than 24 hours, the open app asks for one new position.
  It asks the GPS and the internet at the same time.
- "Finding the car's position" is shown until the first of the two answers.
  The GPS may go on after it, because its answer is better.
- A position that is dated in the future counts as old.
- A permission that was taken away only means that there is no new position.
- The calculation and the widgets do not know which way a position came.
  Only the About page says it, with the name of the city.

### The approximate place

A car without GPS would never have prayer times.
`PlaceApi` therefore asks a public service where the internet connection is, which is right to some tens of kilometres.

```http
GET /v1/ip/geo.json HTTP/1.1
Host: get.geojs.io
User-Agent: QuranRadio/1.0
```

| Limit | Value |
| --- | --- |
| Host | This one only, over HTTPS, and no redirect is followed |
| Time | 5 s to connect and for each part, about 10 s for the whole answer |
| Size | 4 KB |

`PlaceSearch` decides when it is asked:

- At once when the screen opens and a position is needed, if there is internet.
- After a failure only when other internet comes while the screen is open, or when the screen opens again.
  It never repeats a try by itself.
- After a success not for 24 hours.
- When the screen closes, a late answer is thrown away.

`placeFrom` does not trust the answer.
It takes a place only if all of this is true:

- Both numbers are plain, in range, and not 0 and 0.
- It says that it is right to at most 100 km, which is about 4 minutes in a prayer time.
  If only the country is known, the answer is the middle of it.
- Its time zone has the same offset from UTC at this moment as the zone of the car.
  A phone abroad and a VPN give a place far away, and wrong prayer times are worse than none.

The name of the city may be missing.
It is kept without signs that cannot be seen, and with at most 40 characters.

### Which position wins

| Kept now | A position from the GPS | An approximate place |
| --- | --- | --- |
| Nothing | Is kept | Is kept |
| From the GPS, younger than 24 hours | Is kept if it is newer | Is ignored |
| From the GPS, older | Is kept if it is newer | Is kept |
| Approximate | Is kept if it is newer or younger than 24 hours | Is kept, and asked for only after 24 hours |

A saved position without the mark "approximate" counts as one from the GPS.

## The three widgets

| Widget | Class | Cells | Shows |
| --- | --- | --- | --- |
| Play | `CompactWidget` | 2x1 | State and name. The whole widget is the button |
| On air | `WideWidget` | 4x2 | State, programme, its time, the next one, and a button |
| Prayer times | `PrayerWidget` | 4x2 | Next prayer or iqama with a countdown, Hijri date, the five times |

A tap outside the button opens the app, except on "Play".

### Drawing

```text
 radio, schedule, settings, position, clock change
        |
        v
 WidgetPublisher: a new model?  --no-->  nothing is sent
        | yes
        v
 TextSize measures each line  -->  RemoteViews
```

- A widget cannot measure itself, and Arabic lines are higher than Latin ones.
  So the app measures each text before it sends it.
- While the radio is wanted and does not yield, one timer waits for the next programme or prayer.
- The home screen gives two sizes: the widest and lowest for landscape, and the narrowest and highest for portrait.
  The one of the current orientation is used, and a size that is not said is taken from the other one.
- A new language, text size, density or orientation, and a change between day and night, redraw the widgets while the app runs.
- There is a layout for each direction and each appearance, because the home screen may use another language than the app.
- The layouts name their colours, and the home screen looks them up for day or night, also while the app does not run.
- The content is sent inside `widget_frame`, so that the home screen looks the colours up again.

### Sizes

The limits are constants of `WidgetPublisher`, in dp.
Those of "On air" and of the prayer widget without a position are for the car's normal text size, and larger text raises them in the same proportion.

| Widget | Below | What changes |
| --- | --- | --- |
| Play | 250 wide or 90 high | Only the button, with its sign and word |
| On air | 400 wide or 170 high | Shorter words for the state |
| On air | 170 high | Smaller letters |
| On air | 195 high | No next programme |
| On air | 130 high | No time of the programme |
| Prayer times without a position | 400 wide or 176 high | Smaller letters |

A line also needs its full width and height, so it can become smaller or go earlier:

- The state, the word on the button and the title of the prayer widget step down until they fit.
  Their last size is as large as 20 sp are at the normal text size, so these lines always stay.
- The five times are shown only if every name and every time fits into a fifth of the width, and the title above them has at least 24 sp.
- The title of the prayer widget has 32, 24 or 20 sp.
  Without the five times it starts at 24 sp, and the Hijri date loses its year.
- Text that would be cut is never sent.

### The alarm

The prayer widget must be right while the app does not run.

- `PrayerAlarm` sets one alarm at the awaited iqama, the next prayer or local midnight, whichever comes first.
  That moment is never in the past.
  It is exact, unless a newer Android refuses that.
  Drawing the widget then sets the next one.
- The kind is `AlarmManager.RTC`.
  In a sleeping car it comes when the car wakes.
- The home screen counts the seconds down with a `Chronometer`.
- `PrayerReceiver` also hears of a new clock or time zone.
  It is switched off while no prayer widget is placed.
- When the last prayer widget is removed, the alarm goes with it.
