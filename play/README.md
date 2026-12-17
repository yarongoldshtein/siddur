# Google Play kit – סידור יומי

Everything needed to publish Siddur Yomi on Google Play. Images are in this folder; the steps that only the account owner can do are in **Release steps** at the end.

| | |
|---|---|
| App ID | `com.yarongoldshtein.siddur` (permanent) |
| Privacy policy | https://yarongoldshtein.github.io/siddur/privacy.html |
| Feedback form | https://forms.gle/dDdne4rYxtTQwAxo7 (also in the app's Settings) |
| Category | Books & Reference |
| Price | **Free, no ads, no in-app purchases** |
| Upload key | Kept on your computer, outside the repo – back it up (GitHub secrets `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_STORE_PASSWORD`) |

## Store listing (Hebrew, default language: עברית – he-IL)

**App name** (30 max): `סידור יומי – תפילה וזמנים`

**Short description** (80 max):
```
סידור לימות החול בנוסח ספרד, אשכנז או עדות המזרח, עם זמני היום ומה שאומרים היום.
```

**Full description:**
```
סידור יומי – שחרית, מנחה וערבית לימות החול, בנוסח ספרד, אשכנז או עדות המזרח.

• רק מה שאומרים היום: משיב הרוח ומוריד הטל, ותן טל ומטר, יעלה ויבוא, על הניסים, עננו, תחנון, הלל, שיר של יום, ספירת העומר ועוד – לפי התאריך והמקום
• קריאת התורה של היום, מחולקת לעליות
• מוסף לראש חודש ולחול המועד, והושענות
• זמני היום לכל תאריך, עם ספירה לאחור לזמן הבא: עלות השחר, הנץ, סוף זמן קריאת שמע ותפילה, שקיעה, צאת הכוכבים ועוד
• מיקום משוער (לא חובה) או בחירה מתוך כ-1,750 יישובים
• גודל וסוג גופן, מצב כהה, תוכן עניינים, אפשרות לכתיבת השם בכינוי
• עובד בלי חיבור לאינטרנט, בלי פרסומות ובלי חשבון
```

**Graphics**
- App icon: `icon-512.png` (512 × 512)
- Feature graphic: `feature-graphic.png` (1024 × 500)
- Phone screenshots: `screenshots/01…05` (1080 × 1920)

## App content forms

### Data safety

Play Console → *App content → Data safety*. The first screen, *Data collection and security*:
1. "Does your app collect or share any of the required user data types?" → **Yes**
2. "Is all of the user data collected by your app encrypted in transit?" → **Yes**
3. "Which of the following methods of account creation does your app support?" → **My app does not allow users to create an account**
4. "Do you provide a way for users to request that their data is deleted?" → **No** (nothing is stored off the phone; uninstalling the app deletes everything)
5. *Data types* → tick only **App activity → In-app search history** (the text typed in the optional online place search, sent to the phone's geocoding service, usually Google's).
6. *Data usage and handling → In-app search history*:
   - Is this data collected, shared, or both? → **Collected** (not shared)
   - Is this data processed ephemerally? → **Yes**
   - Is this data required for your app, or can users choose whether it's collected? → **Users can choose whether this data is collected**
   - Why is this user data collected? → **App functionality**
7. *Next → Save*. The location isn't declared: it is used only on the phone and never leaves it.

### Content rating

*App content → Content rating → Start questionnaire*:
1. Category: *Reference, news, or educational*.
2. Answer **No** to every question (violence, sexual content, language, controlled substances, gambling, user interaction, sharing location with other users, digital purchases).
3. *Save → Submit*. Expected rating: everyone (3+).

### Target audience and content

*App content → Target audience and content* → age groups: tick only **18 and over**. When asked whether the app could unintentionally appeal to children → **No**.

### Permissions in this app

`ACCESS_COARSE_LOCATION` (optional, while using the app).

## Common questions in Play Console

| Play Console asks | Answer |
|---|---|
| Advertising ID: does your app use advertising ID? | **No** |
| Health apps | **My app does not have any health features** |
| Financial features | **My app doesn't provide any financial features** |
| Government apps | **No** |
| News apps | **No** |
| Ads: does your app contain ads? | **No, my app does not contain ads** |
| App access | **All functionality in my app is available without any access restrictions** |
| Location permissions | Foreground only (while using the app): no background-location form |
| Foreground service | Nothing to declare: the app doesn't use one |
| "Target API level" warning | Nothing to do: the app targets the latest Android (API 36) |

If Play Console adds a question that isn't here: the app has **no ads, no account, no payments, no health or finance features**, and the only data that leaves the phone is what is declared in Data safety above.

## Release steps (account owner)

1. **Create a developer account** at https://play.google.com/console (one-time $25, identity verification), if not done yet.
2. **Create the app:** name `סידור יומי`, default language Hebrew, *App*, *Free*. Accept the declarations.
3. **Build the bundle:** on GitHub, *Actions → Release (Google Play) → Run workflow*. Download the `siddur-yomi-release` artifact; upload `app-release.aab`. Upload `mapping.txt` under *App bundle explorer → Downloads → ReTrace mapping file*.
4. **Play App Signing:** accept the default (Google creates and keeps the app-signing key).
5. **Fill in** *Store listing*, *Privacy policy*, *App content* (the forms above).
6. **Closed test:** at least **12 testers for 14 days** (required for new personal accounts), then **apply for production**.

Each upload needs a higher version code. It's the number of commits, so commit, push, and run the Release workflow again for every new upload.

Installing from Google Play replaces your sideloaded copy only after you uninstall it once.
