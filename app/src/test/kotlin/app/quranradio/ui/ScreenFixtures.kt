// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.ui

/** The main screen with every detail there. All programmes in the tests are invented. */
internal val fullHome = HomeModel(
    state = "Live",
    stateLine = "Official stream · 42 min · about 111 MB",
    live = true,
    offersPlay = false,
    offersStayStopped = false,
    programmeRange = "\u206614:09 – 14:36\u2069",
    programmeLeft = "17 min left",
    programmeTitle = "حديث المساء",
    programmeDescription = "وصف قصير لهذا البرنامج",
    programmeNote = null,
    adhanNote = null,
    pictureUrl = null,
    date = "Thu 24 December",
    hijri = "15 Rajab 1448",
    prayerPanel = PrayerPanel.TIMES,
    prayerTitle = "Next prayer",
    prayer = Labelled("Asr", "14:51"),
    prayerLeft = "31 min left",
    dial = Dial(
        now = "14:20",
        blocks = listOf(
            DialBlock(0, 9, "أسئلة وأجوبة", false), DialBlock(9, 37, "حديث المساء", true),
            DialBlock(37, 46, "عنوان أطول من مكانه هنا", false), DialBlock(46, 51, "عنوان لا مكان له", false),
            DialBlock(62, 68, "كتاب وكاتب", false), DialBlock(68, 100, "مجلس العلم", false),
        ),
        quarters = listOf("14:15", "14:30", "14:45", "15:00", "15:15", "15:30").mapIndexed { index, time ->
            DialMark(15L + 15 * index, time)
        },
        prayer = DialMark(51, "Asr"),
    ),
    next = Labelled("14:37", "جولة في كتاب"),
    sourceNote = "From the broadcaster's schedule",
    dialDescription = "Scheduled now: حديث المساء, 14:09 – 14:36",
)

internal val fullToday = TodayModel(
    prayers = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha").zip(
        listOf("05:11", "06:35", "11:53", "14:51", "17:11", "18:41"),
    ) { name, time -> PrayerTime(name, time, isNext = name == "Asr") },
    rows = List(40) { ProgrammeRow("%02d:00".format(it % 24), "برنامج $it", "وصف $it", isNow = it == 20) },
    note = null,
)

/** The longest texts that the app can show at once. */
internal val longHome = fullHome.copy(
    state = "No sound from the station. Trying again",
    live = false,
    programmeRange = "\u206610:09 – 10:36 PM\u2069",
    programmeLeft = "1 h 17 min left",
    programmeTitle = glance("عنوان طويل جدًا لبرنامج في الجدول ".repeat(20)),
    programmeDescription = glance("وصف طويل للبرنامج ".repeat(20)),
    next = Labelled("10:37 PM", "عنوان طويل جدًا لبرنامج في الجدول ".repeat(5)),
    date = "Wed 30 September",
    hijri = "29 Jumada al-Akhirah 1448",
    prayer = Labelled("Maghrib", "10:51 PM"),
    prayerLeft = "10 h 42 min left",
)
