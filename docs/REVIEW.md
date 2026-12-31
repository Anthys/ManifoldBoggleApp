# App review and improvement log

Review of the app done on 2026-12-31, after the toolchain upgrade (Gradle 9.1, AGP 8.13,
Kotlin 2.2, targetSdk 36). Each item has a status, updated as work progresses.

Status: `TODO` · `DONE` · `WONTFIX` (with reason) · `LATER`

## Bugs

| # | Issue | Status |
|---|-------|--------|
| 1 | Empty / invalid input in the "time" or "board size" dialogs crashes (`toLong()` / `toInt()` on raw text). Size 0 or very large sizes give a broken grid; from size 9 the fallback letter size goes negative. | DONE: the dialogs are replaced by the settings screen; values are validated and clamped (board 3–7, timer 10–3600 s) |
| 2 | Rotation breaks the timer: `init_timer()` runs before the saved time is restored (timer shows 3:00 again), and a running timer keeps going invisibly, bound to the destroyed activity, while the new screen shows it stopped. | DONE: timer state is an end timestamp saved with the instance state; countdown restarted after rotation, cancelled in `onDestroy` |
| 3 | Changing the time while the timer runs replaces the `CountDownTimer` without cancelling the old one, which then can't be stopped. | DONE: a single countdown, cancelled before any restart |
| 4 | "Return on letters" / "Go through edges" checkboxes lose their check mark after rotation (the value itself is kept). | DONE: the toggles moved to the settings screen, so there are no menu check marks to get out of sync |
| 5 | Settings (time, board size, rules) are not persisted across app restarts. | DONE: stored in SharedPreferences (`GameSettings`) |
| 13 | After rotation the board size was restored but `NCOLS` was not, so e.g. a 5×5 board was solved as 5×4. | DONE: a single `gridSize`, saved with the grid |
| 14 | Dark mode crashed the app on launch: the night theme had a window action bar (`DarkActionBar`) while `MainActivity` also sets its own toolbar. | DONE: night theme uses `NoActionBar` |
| 15 | Landscape: the bottom row of the grid was cut off; letter sizes came from a fixed per-size table. Landscape button label was "GenerateL". | DONE: cells are square and sized from the grid's measured space (both orientations, any size); landscape grid constrained to the screen |

## Performance

| # | Issue | Status |
|---|-------|--------|
| 6 | The whole dictionary (~950k entries in two `HashMap`s, ~100 MB) is loaded on the main thread on every launch *and every rotation*. Should load once, in the background, with a lighter structure (sorted word list + binary search for prefixes makes `OUT_PREFIX.txt`, 7 MB, unnecessary). | DONE: `Dictionary` loads `OUT_WORDS.txt` once per process on a background thread into a sorted array; words and prefixes found by binary search. `OUT_PREFIX.txt` deleted. Java heap ≈ 21 MB after loading |
| 7 | `liste.txt` (4 MB), `make_word_list.py`, `additionnal_words.txt` are in `assets/` and ship inside the APK although unused at runtime. | DONE: moved to `tools/wordlist/`; `make_word_list.py` now writes only the sorted `OUT_WORDS.txt` straight into the assets |
| 8 | Solver concatenates arrays at every step (`solutions + ...`, `out + Pair`) and runs on the main thread; large boards with "Return on letters" can freeze the UI. | DONE: `Solver`: precomputed neighbour indices, visited flags, a `HashSet` of results; runs on `Dispatchers.Default`, Solve button disabled meanwhile, cancelled when a new grid is generated |

## Cleanup

| # | Issue | Status |
|---|-------|--------|
| 9 | "Settings" menu item loads a hard-coded test grid; `SettingsActivity` is the untouched Android Studio template (email/sync prefs) and nothing opens it. | DONE: `SettingsActivity` is now the real settings screen (board size, timer, minimum word length, both rules); the test grid item is gone |
| 10 | Dead code: `activity_main_prev.xml`, unused imports, many `Log.d("salut", …)`, menu titles like "TimerSeconds"/"BoardSize", hard-coded strings instead of `strings.xml`. | DONE: `activity_main_prev.xml` and the duplicate landscape `mytextview.xml` deleted; `MainActivity` tidied (camelCase, no debug logs, no test grid, dice sets in a companion object, `rollDice()`); UI strings in `strings.xml` |
| 11 | Text sizes use `dp` instead of `sp`, so they ignore the system font-size setting. | DONE: timer text in `sp`; letters are scaled to the cell size on purpose (it's a game board) |
| 12 | Publishing blockers: `com.example.*` package is rejected by the Play Store; "Boggle" is a Hasbro trademark (app name). | WONTFIX for now: owner's decision, only matters if published |

## Feature ideas

| # | Idea | Status |
|---|------|--------|
| F1 | Vibrate when the timer ends. | DONE: two buzzes when the timer reaches zero (not when an already-finished timer is restored after rotation) |
| F2 | Keep the screen on while the timer runs. | DONE |
| F3 | Setting for the minimum word length (`SMALLEST_WORD_SIZE` exists but can't be changed). | DONE |
| F4 | Show the solution count / score; tap a word to highlight its path on the grid. | Partly DONE: word count shown in the toolbar subtitle. Score and path highlight: LATER |

## Remaining / later

| # | Item | Status |
|---|------|--------|
| L1 | Newer libraries are available (core-ktx 1.20, appcompat 1.8, material 1.14, lifecycle 2.11, compileSdk/targetSdk 37). They likely require compileSdk 37 and a newer AGP (9.x, which also changes how Kotlin is applied): do it as a separate toolchain upgrade. | LATER |
| L2 | Lint: `android:onClick` in XML is discouraged (`UsingOnClickInXml`), `marginLeft`/`marginRight` duplicates (`RtlHardcoded`). Harmless. (The missing monochrome launcher icon is fixed: see the 2026-12-31 icon entry.) | LATER |
| L3 | `tools/wordlist/additionnal_words.txt` is not read by `make_word_list.py`, and some of its words (e.g. "fioul") are not in `OUT_WORDS.txt`. Probably meant to be merged in. | LATER: owner's decision, it changes the dictionary |

## Log

- 2026-12-31: review written.
- 2026-12-31: batch 1, bugs and settings: #1–5, #9, #13, #14, F2, F3. Settings changes are applied when
  returning to the main screen: a new board size generates a new grid, changed solver rules re-solve if the
  solutions were shown, a new timer value resets an idle timer.
- 2026-12-31: batch 2, performance: #6–8, #15, word count (part of F4). Checked on the emulator: solver
  results identical to a Python port of the original algorithm (87 words on a 4×4 board, 709 on a wrapped
  6×6 board); settings screen, timer validation (5 s rejected, 90 s accepted), rotation with a running
  timer, dark mode, landscape layout.
- 2026-12-31: batch 3, cleanup: #10, #11, F1; safe dependency bumps (constraintlayout 2.2.2, test libs);
  obsolete `tools:targetApi` removed. Lint: no errors. Checked on the emulator: 10 s timer reaches STOP,
  vibrates (pattern seen in `dumpsys vibrator_manager`), keep-screen-on flag set while running and cleared after.
- 2026-12-31: new app icon: vector adaptive icon (four letter tiles spelling MOTS on the app's purple),
  monochrome layer for themed icons, layer-list fallback for Android 5–7; old template PNGs removed.
- 2026-12-31: app renamed "Manifold Boggle App" (label, Gradle project, theme `Theme.ManifoldBoggle`);
  `applicationId` kept as `com.example.boogleapp` so installs update in place and keep their settings.
  Icon: a ring wrapped around the MOTS tiles (behind the grid, in front through the row gap, with an
  arrowhead) to show the wrap-around ("manifold") board.
- 2026-12-31: F1 fix: on a Xiaomi (Android 16) the timer vibration was dropped (`ignored_for_settings`,
  `usage: UNKNOWN`) because touch vibration was off. The vibration is now tagged as an alarm
  (`VibrationAttributes.USAGE_ALARM` on Android 13+, `AudioAttributes.USAGE_ALARM` on 8–12).
