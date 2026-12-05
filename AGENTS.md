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
  `:app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintRelease :app:assembleRelease` and prints only the result;
  the full log is in the file it names. `scripts/verify <gradle args>` runs other tasks the same way
  (CI fails the release on a lint error that isn't in `app/lint-baseline.xml`)
- Devices: read `~/projects/android/AGENTS.md` before using an emulator or the phone. It has the rules
  for `android-emu` (a disposable Pixel 11 Pro Fold emulator of your own) and `android-phone` (the one
  real Motorola, Jordan's dedicated development phone) that every Android repo here shares.

## Flows

`.maestro/` holds a few Maestro flows that answer "does the app still start and do its main jobs" on a
device: it starts, guest chat connects (or shows its own Disconnected state), the menu opens Continue
watching and Settings, and a bigscreen link opens an embed. They pass without an account or a working
network. Run them after a change to the UI, navigation or startup, on an emulator of your own:

- `scripts/flows SERIAL [APK]` (or `ANDROID_SERIAL`). With an APK it installs it first and tests its
  application id; without, it tests the installed debug build (`APP_ID` overrides). Build one with
  `scripts/verify :app:assembleDebug`.
- It prints one line per flow and `flows: OK` or `flows: FAILED` with the run's folder under
  `build/flows/` (`build/flows/latest` is the newest): `maestro.txt`, `report.xml`, and per flow in
  `flows/<flow name>/` its commands, logcat and, on a failure, a screenshot and the screen hierarchy.
- They need a device, so they are not part of `scripts/verify` or CI. They check the UI, not playback
  (`scripts/test-playback.py`) or R8 crashes in a release build (`scripts/smoke-test-release.sh`).
- Maestro needs the device's UI automation connection: `android layout` leaves a server holding it,
  which the script stops first; don't run `android layout` on the device while flows run.

## Screenshots

The JVM screenshot tests run Roborazzi on Robolectric with fixed guest chat, stream listings and watch
history. They cover the offline start screen, drawer, Continue watching with and without saved videos,
Settings, a web embed frame and a blocked embed. The Motorola edge 2025 runs in both system light and
dark modes with Tinyscreen’s built-in dark palette. The Fold cover also shows chat-only mode with a
disconnected chat and the notification permission prompt. The unfolded display shows the side-by-side
and stacked layouts and two-pane Settings.

- Run `scripts/screenshots check` after changing layouts, strings, theme or Compose dependencies.
  A match is silent. Each difference names the reference and its comparison image in
  `app/build/screenshots/diff` (reference, difference, current). The default `scripts/verify` includes
  this comparison. Plain unit-test and release CI tasks skip screenshot tests.
- Run `scripts/screenshots render` to inspect the current UI. Read each screen’s `*.uitree.json` in
  `app/build/screenshots/render` for text and bounds, then open its PNG. Images are recorded at half
  resolution after layout at the device’s full size.
- For an intentional visual change, inspect the diffs and run
  `scripts/screenshots record --reason "<why>"`. The command updates `screenshots/reference`, logs
  the author, reason and affected images in `screenshots/records.log`, and prints their names. Include
  each changed image in your report. Investigate unexpected differences. Keep the comparison tolerance
  and test coverage intact. Use the record command for every reference update. `scripts/screenshot-guard`
  rejects direct reference edits and direct Roborazzi recording: it is a hook for Claude Code
  (`.claude/settings.json`) and, through `~/.local/share/agent-hooks`, for Codex and Antigravity.
- Tests live in `app/src/test/java/io/github/jordanwoodson/tinyscreen/screenshots` and socket fixtures
  in `app/src/test/resources/screenshots`. Robolectric leaves embedded web players, platform chat
  pages and login web pages blank. For playback and device navigation use the checks described above.
