# Tandem

Move and remember. Tandem is an Android app that pairs gentle movement with memory cues: a calm cue, on screen or spoken, names a key, and you do the exercise you paired with it. It is built for people rebuilding moving-and-thinking skills, and for the clinicians who work with them.

Tandem is practice for moving and thinking together. It is not medical advice and does not treat any condition.

## What's in it

- **Games.** Thirteen cue games, grouped by what they train and never ranked: spotting (colors, colored shapes, colored letters, patterns, pictures), remembering (remember the pair, sequence, one or two back, count and recall), switching and holding back (rule switch, go / hold, ink vs word), and Game Room, which uses spots in one room after a quick clear-path check. Nothing is set up on the floor. Each game pairs 2 to 20 keys with exercises you choose (up to 6 in games that go by color or pattern alone, so every cue stays easy to tell apart), each with its own reps per cue, from 1 to 15. An optional reps challenge puts a number on some cues, to do instead. Cues can be on screen, on screen and spoken, or spoken only. Each cue is finished with one tap or by saying "done", or cues can come on a steady beat of 2 to 8 seconds with rounds measured in time. An optional recall card asks what the cues were, in order; the answer is always one tap away and no score is shown. After a session the app may suggest a game to try; it never changes your game on its own.
- **Move library.** A rehab set written for the app (side steps, marching in place, heel raises, toe taps, seated arm reaches, step in and out, squat, jump in and out), then bodyweight moves from free-exercise-db. A level filter starts at Gentle bodyweight. Every move has a seated option, and any move can go with any key.
- **Daily check-in.** Two taps, energy and brain fog, or skip. Low-energy or foggy days get a slower, simpler session. A private log shows a month calendar and plain counts.
- **Protect my energy.** Optional, off unless someone turns it on in setup or Settings. For people who can feel much worse a day or more after doing too much. Sessions start seated, slower and 2 minutes long, rest after every 4 cues, and end by themselves. The app asks how the person feels for three days after a session, suggests less after a worse day, and never offers more. The 2 minutes and the 14 quiet days before it says a little more is reasonable are starting points for a clinician to settle, in `core/checkin/ProtectEnergy.kt`; they do not come from research.
- **Programs, for clinicians.** Behind a PIN: profiles by code or initials, and a program for each that can limit games, exercises, pairs, pace, reps, rounds, rest and time. A person can always do less than a program allows and never more. A program travels as a code (text or a QR picture) that holds settings only.
- **Heart-rate gate.** Optional. With a strap or arm band that sends the standard Bluetooth heart-rate signal (Android 12 or newer), the rest screen shows a plain number and says when it has settled under a ceiling the person or their clinician chose.
- **Check-ups and the Log.** Three one-minute parts, moving, remembering, then both, show what happens when someone does two things at once. The Log has still charts, each also in words, and makes a care-team PDF of whatever the person ticks, with the days to ask about near the top.
- **Webpage.** [web/index.html](web/index.html) introduces the app and has one cue to try. Everything in `web/` is what the site at <https://chiral-code.github.io/tandem-app/> serves, from the `gh-pages` branch.
- **Game designer webpage.** [web/game-designer.html](web/game-designer.html) runs in a browser with no server and sends nothing anywhere. It makes a game code (text or a QR picture) to add on the Games screen, and any saved game can be shared as a code. A unit test checks that the page and the app agree on games, moves, colors and codes; after changing any of those, run it and copy `app/build/designer-facts.json` into the page.
- **Settings.** Light, dark and custom themes; three fonts (rounded sans, Atkinson Hyperlegible, OpenDyslexic); text size including Large; a chime (at the start of a game and the end of a session) and spoken affirmation as separate switches; optional name and pronouns.

## Ground rules the code keeps

- Nothing flashes, strobes or pulses. A finished cue fades out over 800 ms to a few words on the plain background, and after a pause the next one fades in just as slowly. Unit tests check both fades against the WCAG flash limits. Screens change with no transitions. The cue circle is still, with no glow, ripple or progress animation.
- Every cue has a shape, letter or picture as well as its color, unless the person picks the Colors game or the Just color setting. Settings shows all six colors next to the color-blind palette switch, so people can check they can tell them apart, and neither is ever suggested. Its name is not written on the cue screen, because recalling it is part of the game, but screen readers always say it. Each color also has its own coarse pattern (half, waves, dots, petals, ring, plus; never stripes). Standard cue colors sit at matched brightness; an optional color-blind palette stays distinct for protan, deutan and tritan vision. Neither uses saturated red. Text pairs meet WCAG AA (checked in unit tests).
- Sound is off by default. The chime is soft with a slow attack and follows the phone's media volume.
- "Roll or walk" wording, a seated version of every move, no gendered wording, and pronouns only as optional free text.
- Fully on-device: the INTERNET permission is removed in the manifest, Bluetooth is used only for a heart-rate sensor someone picks and never for location, backups are off, there are no accounts and no analytics. Voice counting, spoken answers and the microphone on text boxes use Android's on-device recognizer only (Android 12+), and spoken lines use on-device voices only.
- No streaks and no shaming copy. Stopping early is always fine.

## Setup

You need:

- JDK 17 (for example Microsoft Build of OpenJDK 17)
- Android SDK with platform 35 and build-tools 35 (Android Studio installs these, or use the command-line tools)

Then:

1. Clone the repo and open it in Android Studio (Ladybug or newer), or use the command line.
2. If you use the command line, create `local.properties` in the project root with your SDK path, for example:
   ```
   sdk.dir=C\:\\Users\\you\\Android\\Sdk
   ```
3. Build and run the unit tests:
   ```
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```
   On Windows use `gradlew.bat`.
4. Install on a device or emulator (API 26 or newer):
   ```
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Project layout

```
app/src/main/java/app/tandem/
  core/       Plain Kotlin rules, unit tested: cues, check-in adjustments,
              session engine, level suggestions, log counts, moves,
              program limits and codes, heart-rate gate, check-ups
  data/       Encrypted database (Room and SQLCipher), profiles, programs,
              saved games, heart-rate sensor, care-team PDF, move library
  audio/      Soft chime, on-device spoken lines, on-device "done" listener
  ui/         Compose theme, components and screens
app/src/main/assets/
  exercises.json   Trimmed free-exercise-db text, plus equipment moves that have a drawing
  art/             Still move drawings (WebP, transparent); <name>_seated.webp is the chair or wheelchair version
  licenses/        Font and data licenses
tools/trim_exercises.py   Rebuilds exercises.json from free-exercise-db
```

To refresh the exercise data, download `dist/exercises.json` from free-exercise-db and run:

```
python tools/trim_exercises.py path/to/exercises.json app/src/main/assets/exercises.json
```

The script keeps bodyweight moves only, drops heavy-lift and jumping entries (those need a review by hand), drops entries with blank fields, and never copies the photos. Rerunning it alone drops the equipment moves and the `equipment` and `art` fields, so add them back for every file in `assets/art/`. Each entry names its drawing in `art` and its seated drawing in `seatedArt`; several moves can share one drawing.

## Credits

- Inter, Atkinson Hyperlegible and OpenDyslexic fonts: SIL Open Font License 1.1.
- Exercise names and steps: [free-exercise-db](https://github.com/yuhonas/free-exercise-db), The Unlicense. Its photos are not used.
- Program codes are drawn as QR pictures with [ZXing](https://github.com/zxing/zxing) core, Apache License 2.0.
- Move drawings in `assets/art/`: supplied by the owner. Moves without a drawing show a line icon. In seated mode the library shows the seated drawing where there is one.
- The launcher icon is the chosen logo: one gold loop on charcoal, drawn as a vector in `res/drawable/ic_launcher_foreground.xml`.

## Before anyone relies on it

- The free-exercise-db moves were written for gym training. A clinician should review them before release.
- Equipment moves are off unless someone picks Home or Gym equipment.
- **Release signing is not set up.** `assembleRelease` makes an unsigned APK. Make your own signing key, keep it and its passwords out of this repo, and back it up: losing it means never being able to update the app.
- A forgotten clinician PIN can't be reset. The only way past it is to remove the app, which deletes everything in it.
- Not done yet: run screen recordings of every screen through a flash-analysis tool and test it with people from the groups the app serves.

## License

No license has been chosen yet, so the code is here to read, not to reuse. That goes for the drawings and characters too. The fonts, exercise text and ZXing keep their own licenses, listed under Credits.
