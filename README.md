# Siddur Yomi (סידור יומי)

An Android siddur, in nusach Sefard, Ashkenaz or Edot HaMizrach, for the weekday services: Shacharit, Mincha and Arvit, with a screen of the day's zmanim (זמני היום). The app is in Hebrew (right-to-left) and works offline.

## Features

- **Nusach** – Sefard, Ashkenaz or Edot HaMizrach, chosen on the first launch and in Settings.
- **Home** – today's Hebrew date, the three services with the one for the current time highlighted, key times and notes about today (Rosh Chodesh, Chanukah, a fast day, no Tachanun…).
- **Only what is said today** – the app works out each day's insertions and shows only them:
  - משיב הרוח / מוריד הטל, ותן טל ומטר / ותן ברכה (in Israel from 7 Cheshvan, outside Israel from December);
  - יעלה ויבוא, על הניסים (Chanukah, Purim – 15 Adar in Jerusalem), עננו on fast days, עשרת ימי תשובה changes and אבינו מלכנו;
  - Tachanun (with והוא רחום on Monday and Thursday), half or full Hallel, the song of the day, לדוד ה' אורי from Elul, מזמור לתודה, למנצח;
  - Mussaf for Rosh Chodesh and Chol HaMoed (with the day's sacrifices and Birkat Kohanim), and the day's Hoshana on Sukkot, all of them on Hoshana Rabba;
  - אתה חוננתנו and ויהי נועם on Saturday night, and tonight's Omer count.
  Settings can turn this off to show the whole text, with day-dependent passages marked. The Torah readings, the Hoshanot and the day's sacrifices are always shown for today only.
- **Torah reading** – the text of the day's reading, divided into aliyot: on Monday and Thursday the start of the coming parasha, and the readings of Rosh Chodesh, Chanukah, Purim, fast days (also at Mincha, with the haftara), Tisha B'Av and Chol HaMoed, in Israel or outside it.
- **Reading** – adjustable text size and font, light/dark theme, the screen stays on, a table of contents, a date picker to read another day's service, and the reading position is kept for 3 hours. Arvit from midday on belongs to the next Hebrew day.
- **Censoring the Divine Name** (optional) – the Names are shown as many siddurim print them: ה׳, אלוקים, קל, קה, אדו-ני, שד-י, in the prayers, the Torah readings and the titles. The vowels tell a Name from an ordinary word (אֵל from אֶל, אֲדֹנָי from אֲדֹנִי).
- **זמני היום** – dawn, misheyakir, sunrise, latest Shma and tefila (MGA and GRA), midday, mincha gedola and ketana, plag, sunset and nightfall for any date, with a countdown to the next one. Choose dawn and nightfall opinions in Settings.
- **Place** – your approximate location (optional), Jerusalem, Tel Aviv, Haifa, Eilat or Harish, or a place you add: from a built-in list of about 1,750 Israeli localities, your current location, or an online search (on phones with a geocoding service; for a place abroad you choose its time zone). Added places can be deleted. Jerusalem is detected for Shushan Purim.

## Privacy

- The approximate-location permission is optional. The location is rounded to about 1 km, used only on the phone to calculate zmanim, and never sent anywhere.
- The online place search, only when you press it, sends the text you typed to the phone's geocoding service (usually Google's). The built-in list needs no connection.
- The app has no internet permission.

## Disclaimer

The zmanim and the day's insertions are calculated automatically and may contain mistakes. Check with your rabbi or a printed luach when in doubt.

## Sources and licenses

- Nusach Sefard: *Siddur Sefard* on [Sefaria](https://www.sefaria.org/Siddur_Sefard):
  - "The Metsudah siddur, 1981" – [CC-BY](https://creativecommons.org/licenses/by/3.0/) – the weekday services.
  - "Torat Emet 357" – [CC-BY-NC](https://creativecommons.org/licenses/by-nc/4.0/) – Hallel, Hoshanot, the Torah readings, and Mussaf for Rosh Chodesh and Chol HaMoed. Because of this part, the app may not be used commercially.
  - "Tanach with Nikkud" – public domain – the Tisha B'Av morning reading and haftara.
- Nusach Ashkenaz: *Siddur Ashkenaz* on [Sefaria](https://www.sefaria.org/Siddur_Ashkenaz):
  - "The Metsudah siddur, 1981" – CC-BY – the weekday services.
  - "Daat Siddur Ashkenaz" – public domain – Mussaf for Rosh Chodesh and Chol HaMoed, and the Hoshanot. This edition writes the Name as ה'.
  - Hallel, the Torah readings and the Tisha B'Av texts are the same sources as in nusach Sefard ("Torat Emet 357", CC-BY-NC, and "Tanach with Nikkud").
- Nusach Edot HaMizrach: *Siddur Edot HaMizrach* on [Sefaria](https://www.sefaria.org/Siddur_Edot_HaMizrach):
  - "Shaliehsaboo Edition" – [CC0](https://creativecommons.org/publicdomain/zero/1.0/) – the weekday services, Hallel and Mussaf for Rosh Chodesh and Chol HaMoed. This edition has no Hoshanot, so the app has none in this nusach.
  - The Torah readings and the Tisha B'Av texts are the same sources as in nusach Sefard ("Torat Emet 357", CC-BY-NC, and "Tanach with Nikkud").
- Calendar and zmanim: [KosherJava Zmanim](https://github.com/KosherJava/zmanim) – LGPL 2.1.
- Locality list (`app/src/main/assets/places.json`): © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, available under the [Open Database License (ODbL)](https://opendatacommons.org/licenses/odbl/). Rebuilt with `python3 tools/build_places.py` (needs `pip install osmium`).

### Rebuilding the text

Each nusach's text (`app/src/main/assets/siddur_<nusach>.json`) is generated by a script that downloads the texts from the Sefaria API (once, into `tools/.cache/`) and marks which passages are said on which days. The scripts share `tools/siddur_common.py`.

```bash
python3 tools/build_siddur.py     # Sefard
python3 tools/build_ashkenaz.py   # Ashkenaz
python3 tools/build_mizrach.py    # Edot HaMizrach
```

The unit tests check the day's Torah reading against ten years of readings from [Hebcal](https://www.hebcal.com), in Israel and outside it. `tools/hebcal_reference.py` downloads them into `app/src/test/resources/hebcal_readings.json`. Where the siddur's own rules differ from Hebcal's, the app follows the siddur:

- In Israel, every aliyah of Chol HaMoed Sukkot reads the day's sacrifice.
- When Shabbat falls on 17 Nisan, the weekdays of Chol HaMoed Pesach read קדש לי, אם כסף, במדבר סיני.

## Not included

- Shabbat and festival services.

## Build

Requirements: Android Studio (or the Android SDK with platform 36) and JDK 17+.

```bash
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Every push to `main` runs the unit tests and builds the APK in GitHub Actions; download `siddur-yomi-debug-apk` from the run's **Artifacts**.

### Signing

GitHub builds are signed with one permanent key, so each new APK installs as an update over the previous one. The key and its password are stored in the repository secrets `SIGNING_KEYSTORE_BASE64` and `SIGNING_STORE_PASSWORD`.

To build a signed APK locally:

```bash
SIGNING_KEYSTORE=/path/to/key.jks \
SIGNING_STORE_PASSWORD="$(cat /path/to/password.txt)" \
./gradlew assembleDebug
```

Without these variables the build uses a temporary debug key, and Android won't install that APK over one signed with the permanent key.
