# Screens

The four pages, the dial, the texts, and the change between day and night.

## Invariants

- The app opens its own screen only at the start of the car, see [start-with-the-car.md](start-with-the-car.md#the-screen-at-the-start).
  Otherwise it opens only after a tap.
- Every button and row is at least 76 dp high.
- Letters are never smaller than 20 sp.
- Nothing moves on the screen, and pages change without a transition.
- A state is always said in words, and never by colour alone.
- Green means sound, and amber means time.
- Every text has a contrast of at least 4.5 to 1, by day and by night.
- A change between day and night changes only colours.
  The sound, the open page, its place and an open row stay.
- Every text exists in English and Arabic, and digits are Latin in both.
- The main screen works only for what changed, and the same texts draw nothing.
- A page collects its data only while it can be seen.

Tests hold most of these rules: `AlignmentTest`, `PaletteTest`, `RedrawTest`, `DayAndNightTest`, `HomeScreenTest` and `RadioTextsTest`.

## Pages

`MainActivity` is the only activity.

```text
 Home --+--> Today
        |
        +--> Settings --> About
```

| Page | Shows |
| --- | --- |
| Home | State, large button, picture, programme, next prayer, dates, dial |
| Today | The six times of the day, and the programme list with the current one marked |
| Settings | Three switches, four choices that open in place, and the way to About |
| About | Version and update, event log, sources and licences, the note on the Hijri date |

- A view model gives facts, and a plain function turns them into texts on the screen.
  The words need the language of the car, which a view model must not hold.
- The state flows go on for 5 s after a page is hidden, so a short look elsewhere starts nothing again.
- Today opens at the current programme.
  When the list arrives later, it goes there once, and after that it stays where the driver left it.
- After "Don't ask again" Android no longer asks for the location.
  "Show prayer times" then opens the page of the app in the car's settings, if the car has one.
- A title or description on the main screen is cut between two words after 120 characters.
  That is a limit for a text beside a driving person.
- "Sources and licences" on the About page names the service for the approximate place.
  It also says when the last position was found, and for an approximate one that it comes from the internet connection and near which city.
- "Adhan at Cairo's time, not yours" stands under a scheduled adhan when the car is not in Cairo's zone.

## Size of the screen

`PageFrame` stands around every page, in the app and in the tests of the pages.
It keeps the page clear of the car's bars and scales everything in it.

- The pages are drawn for a window of 1200 x 480 dp.
- The scale is the smaller of height / 480 and width / 1200, never below 1 and never above 2.
- Every size in dp and sp in this document is a drawn one, before the scale.
- The car's own text size stays as it is, on top of the scale.

| Window without the bars | Scale | The page measures |
| --- | --- | --- |
| The car, 1760 x 656 dp at 160 dpi | 1.37 | 1288 x 480 dp |
| 1200 x 480 dp | 1 | 1200 x 480 dp |
| 1280 x 800 dp | 1.07 | 1200 x 750 dp |
| A phone, 400 x 800 dp | 1 | 400 x 800 dp |

`AlignmentTest` checks the edges of the pages in these windows, at text size 1 and 1.3.
The reference pictures whose names start with `car_` have the size and density of the car.

## Home

`HomeSizes` decides what there is room for.
The large button, the picture and the texts beside them start on one line.
The button and the picture also end on one line, with and without "Stay stopped".
The picture is as high as the button, and loses its sides when the width is short.
In the car it is whole.
The page fits without scrolling from 360 dp in height, at the car's normal text size.
With larger text it scrolls instead of losing its end.

| When space is short | What happens |
| --- | --- |
| Height below 440 dp | Smaller gaps, and one line of titles on the dial |
| Little room for the programme | The description loses lines |
| Little room for the prayer | The Gregorian date goes, then the Hijri date |
| Picture narrower than 160 dp | No picture |
| Less than 195 dp between header and dial | "Stay stopped" stands beside Play instead of under it |
| Width below 600 dp | One column that scrolls |

While the radio waits for CarPlay music, the large button is Play, and a second button says "Stay stopped".
It is the same when only a tap can bring the radio back.

## Dial

The dial shows the schedule like the scale of an old radio.

- It is 100 minutes wide, and now is always at minute 20.
- It runs from right to left in Arabic.
- A gap in the schedule stays a gap.
- A title stands whole, on at most two lines and on the wider side of the needle, or it is left out.
- Labels never touch: the label of the needle stays, then the prayer's, then the quarters of an hour.
- It is one drawing with a spoken description for somebody who cannot see it.

## Texts and languages

`RadioTexts` is the only source of words, dates and times.

- "Same as the car" means Arabic in an Arabic car, and English in any other.
- Times are in the car's zone and follow its 12-hour or 24-hour setting.
- A time range is kept in one piece, so that its start and end never swap.
- Programme text is always laid out from right to left, also on the English screen.
- The Hijri date is calculated and can differ by a day from a local sighting.
  About says so.

The pages use IBM Plex Sans Arabic in two weights.
The widgets use the font of the car, because the home screen draws them.

## Day and night

- The setting "Appearance" follows the car, or is fixed to light or dark.
- The activity handles `uiMode` itself, so it is not made again.
- `res/values/colors.xml` holds all colours of both looks.
  `values-notnight` points to the light ones, so a car that says neither day nor night gets the dark look.
- With a fixed look, Android still draws the first empty window in the car's own colour.
