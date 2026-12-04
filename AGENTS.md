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
- Check before pushing: `scripts/verify`. It runs
  `./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease` and prints only the result;
  the full log is in the file it names. `scripts/verify <gradle args>` runs other tasks the same way
  (CI fails the release on a lint error that isn't in `app/lint-baseline.xml`)
- Devices: read `~/projects/android/AGENTS.md` before using an emulator or the phone. It has the rules
  for `android-emu` (a disposable Pixel 11 Pro Fold emulator of your own) and `android-phone` (the one
  real Motorola, which is Jordan's everyday phone) that every Android repo here shares.
