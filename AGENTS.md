# Working on Tinyscreen

- Work on `main` and push it. There are no other branches.
- Every push to `main` that changes the app (`app/`, Gradle files) builds a signed APK and publishes
  it as a GitHub release, which Obtainium on the phone installs as an update
  (`.github/workflows/release.yml`).
- Don't bump `version_name`/`version_code`, create tags or run `gh release` by hand. CI assigns the
  next `1.0.N`.
- Release notes are the commit subjects since the last release, so write subjects a user can read.
- Never change the release signing key: Android only installs updates signed with the same certificate.
  The keystore lives outside the repo in `~/.android/tinyscreen/` (`key.properties` here is a symlink to it)
  and in the repo's Actions secrets.
- Check before pushing: `./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease`
  (CI fails the release on a lint error that isn't in `app/lint-baseline.xml`)
- Emulators: `serial=$(android-emu start)` boots a fresh Android 16 Pixel 11 Pro Fold emulator of your
  own in a few seconds and prints its adb serial. Pass that serial to everything (`adb -s "$serial"`,
  `ANDROID_SERIAL` for Gradle and scripts): other agents run their own emulators at the same time. It
  boots unfolded; `android-emu fold "$serial"` switches to the phone-sized cover display. It starts
  clean every time, so install the APK after starting, and run `android-emu stop "$serial"` when done
  (it also stops itself after an hour without adb traffic). `android-emu help` covers the rest,
  including how to read the screen, tap and take screenshots. Don't create AVDs or start emulators
  any other way (`emulator`, `android emulator`, avdmanager): that damages the image every instance
  starts from.
