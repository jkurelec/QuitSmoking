# Releasing to Google Play

The phone app (`:mobile`) and the Wear OS app (`:wear`) share the package name
`hr.senea.quitsmoking` and are published as **one Play listing** with two form factors.

## 1. Signing key (once)

Create an upload key and keep it safe (a lost key means asking Google to reset it):

```
keytool -genkeypair -v -keystore quitsmoking-upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias upload
```

Next to `settings.gradle.kts`, create `keystore.properties` (it's in `.gitignore`; never commit it):

```
storeFile=quitsmoking-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

Enrol in **Play App Signing** when creating the app; Google then holds the app signing key and
this one is only the upload key.

## 2. Version

Before each release, raise `versionCode` (and `versionName`) in `mobile/build.gradle.kts`, and
the watch's `versionCode` in `wear/build.gradle.kts`. The watch uses the phone's code plus
1,000,000 (phone 2 → watch 1_000_002) so the two never clash.

## 3. Build

```
./gradlew :mobile:testDebugUnitTest :wear:testDebugUnitTest
./gradlew :mobile:bundleRelease :wear:bundleRelease
```

The bundles are in `mobile/build/outputs/bundle/release/` and `wear/build/outputs/bundle/release/`.
Release builds are shrunk with R8 (keep rules in each module's `proguard-rules.pro`). Before
uploading, install the release build once and open each tab:

```
./gradlew :mobile:installRelease
```

## 4. Play Console

- **App content → Privacy policy:** host `PRIVACY.md` somewhere public (for example GitHub Pages)
  and paste the link.
- **Data safety:** no data shared with third parties; no data collected except, with the
  optional account, name, e-mail address and username (account management), encrypted in
  transit. Health and app activity data stay on the device and are not collected.
- **Health apps declaration:** the app is a smoking-cessation tool; it's not a medical device.
- **Target audience:** adults (18+); tobacco-related content.
- **Wear OS:** under *Advanced settings → Form factors*, add Wear OS, upload the watch bundle in
  the same release, and add watch screenshots (and a tile screenshot). The watch app is not
  standalone: it needs the phone app.
- **Store listing:** English and Croatian texts are below. Screenshots: phone 1080×1920 or larger
  (Today, Stats, Plan/Journey, widgets); watch 384×384.

### Store listing: English

**Short description (80):** Cut down step by step or quit today, and stay smoke-free.

**Full description:**

Quit Smoking helps you stop for good, at your pace.

• Cut down gradually: a daily limit that steps down week by week, spread across your waking
  hours, with a timer for the next one. Going over lowers tomorrow's limit by one.
• Or quit today, and see the health benefits build up, based on the World Health Organization's
  timeline.
• Every cigarette is recorded with its time and real cost, so the money figures are exact: what
  you didn't spend compared with your old habit, and how you're doing against the plan.
• Cravings: note the ones you beat, or wait 10 minutes for one to pass. See what sets them off.
• Slips are recorded honestly without wiping out your progress, and the app tells you plainly if
  they start adding up.
• Streaks, a weekly recap, a day-by-day calendar, a savings goal, nicotine replacement tracking.
• Home-screen widgets and a Wear OS app with a tile and a watch-face complication.
• Everything stays on your phone. No ads, no tracking. Back it up to a file whenever you like.

### Store listing: Croatian

**Kratki opis (80):** Smanjuj korak po korak ili prestani danas, i ostani bez cigareta.

**Puni opis:**

Quit Smoking ti pomaže da prestaneš za stalno, svojim tempom.

• Postupno smanjivanje: dnevno ograničenje koje se svaki tjedan smanjuje, raspoređeno kroz
  dan, s odbrojavanjem do sljedeće. Prekoračenje smanjuje sutrašnje
  ograničenje za jednu.
• Ili prestani danas i prati kako se zdravstvene koristi grade, prema vremenskoj crti Svjetske
  zdravstvene organizacije.
• Svaka cigareta bilježi se s vremenom i stvarnom cijenom, pa su iznosi točni: koliko je novca
  ostalo u odnosu na staru naviku i kako ti ide u odnosu na plan.
• Želje za cigaretom: zabilježi one koje odbiješ ili pričekaj 10 minuta da prođu. Vidi što ih
  potiče.
• Posrtaji se bilježe iskreno, bez brisanja napretka, a aplikacija jasno kaže ako se počnu
  gomilati.
• Nizovi, tjedni pregled, kalendar dan po dan, cilj štednje, praćenje nikotinske zamjene.
• Widgeti za početni zaslon i aplikacija za Wear OS s pločicom i komplikacijom za brojčanik.
• Sve ostaje na tvom mobitelu. Bez oglasa i praćenja. Sigurnosna kopija u datoteku kad god želiš.
