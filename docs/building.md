# Build it yourself

[Back to the front page](../README.md)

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

Release signing is not set up: `assembleRelease` makes an unsigned APK.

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
docs/                     The front page's pictures, the feature list and this page
web/                      The website: front page, game designer, and the page a game's QR code opens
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
