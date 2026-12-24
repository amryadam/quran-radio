# Schedule and details

What the broadcaster has scheduled, its picture, and the details of the moment.
Prayer times are in [prayer-times-and-widgets.md](prayer-times-and-widgets.md).

## Invariants

- Nothing is invented: no programme, no reciter, no filled gap.
  A text is shown as published, apart from spaces, line ends and shortening for the space on the screen.
- The screens label the schedule as the broadcaster's schedule, because it is a plan and not a measurement.
- The radio never waits for the schedule or a picture and never stops because of them.
- Nothing is asked while the car's clock is not set.
- A failure never removes a good saved list.
- Cairo time comes only from `CairoTime`, never from the zone data of the car.
- A request carries a date and nothing else about the driver.
- A picture is loaded only while the main screen can be seen, only over HTTPS and without following a redirect.
- The address of a picture is never logged, and its file name is a hash.
- No real schedule, picture or logo of the broadcaster is in the repository, also not in a test.

## Cairo time

The zone data of a car can be too old to know Egypt's summer time.
`CairoTime` therefore has its own rule:

| From | Offset |
| --- | --- |
| The last Friday of April, 00:00 | UTC+3 |
| The end of the last Thursday of October | UTC+2 |

- A time that comes twice in October means the first one.
  In the second of the two hours the programme that runs over midnight is therefore still on, and no programme comes back.
- A time that is skipped in April moves one hour forward.
- A list day runs from 01:00 to 00:59 on the next day, in Cairo.
  At 00:30 the list of the day before is still the current one.
- If Egypt changes its law, the app needs an update.

## Reading a list

`ScheduleApi` sends a POST request with the date, and `ScheduleParser` reads the answer.

| Case | Rule |
| --- | --- |
| Last minute | The end time is the last minute of a programme, so one minute is added |
| Start in the midnight hour | Falls on the next calendar day, but belongs to this list |
| End before the start | The programme crosses midnight |
| Overlap | The programme that started later wins |
| Missing, blank or `"null"` text | Counts as missing. Without a title the item is skipped |
| A time in another form | The item is skipped |
| Empty list with success | Not published yet |
| Another status than 200, broken JSON, another day, no usable item, more than 1 MB | Failed |

## When it is loaded

The schedule is looked after only while the radio is wanted or the app is open.

- Today's and tomorrow's lists are each loaded once in a list day.
  Tomorrow's list is therefore loaded again when it becomes today's.
- After a failure the next try comes after 1, 5, 15 and then every 60 minutes.
- A day that is not published is asked for again after 60 minutes.
- A new list day ends every wait, so at 01:00 in Cairo both lists are asked for at once.
- The result of the last try is kept for each date, and it is said while the date is asked for again.
- While the radio waits for internet, the saved lists are read once.
- Yesterday's list stays for the dial, and older ones are deleted.
- A list is written to a second file and then renamed, so a half-written list is never read.

| No list for now, because | The screen says |
| --- | --- |
| The first load is running | Loading the schedule |
| It failed, or there is no internet | Schedule not available |
| The day is not published | The broadcaster has not published this day yet |
| The list has a gap | No programme listed for this time |

## Picture

| Limit | Value |
| --- | --- |
| Largest file | 1.5 MB |
| All saved pictures | 8 MB, the oldest file goes first |
| Decoded size | Just large enough for its place on the screen |

A picture is decoded before it is saved, so only a real picture gets to the disk.
Whatever goes wrong, there is simply no picture, and the text takes its place.
The picture leaves the memory when the main screen is hidden.

## Details of the moment

`DetailsReader.read()` answers from memory.
It gives the current and the next programme, the programmes for the dial, the list of the day and the prayers.

- `watch` gives new details after each change, at the next known change, and at least every 30 s.
- The car may set its clock long after the start.
  `AppGraph` listens for a new clock or time zone, and everything that waits for a time looks again.
