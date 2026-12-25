# jellyfin-client (AFinity Fork)

- **Fork (`origin`):** https://github.com/klinker41/jellyfin-client
- **Upstream (`upstream`):** https://github.com/MakD/AFinity

## Upstream Mergeability

All changes in this repository must be structured so that merging future
upstream changes remains straightforward and conflict-free:

- Isolate new functionality and state logic into standalone files or helper
  functions rather than expanding existing upstream files.
- Keep edits to upstream files (especially large shared files like
  `MainNavigation.kt`) minimal and surgical.
- Avoid re-indenting, reformatting, or restructuring large upstream code blocks
  when a targeted parameter or hook suffices.

## Intentionally Removed Features & Paths

This fork intentionally removes unused integrations, features, and alternate
UX options to stay tightly focused on core Jellyfin usage. When merging
`upstream/master`, **discard** upstream edits or new files targeting removed
paths (via `git rm -f`) rather than reviving them:

- **Integrations:** `ui/requests/`, `ui/jellyseerr/`, `ui/onboarding/`,
  `data/repository/jellyseerr/`, `data/models/jellyseerr/`,
  `ui/audiobookshelf/{libraries,item,genre,login,rewind}/`,
  `data/repository/audiobookshelf/`, `data/models/audiobookshelf/`,
  `data/websocket/AudiobookshelfSocketManager.kt`,
  `data/workers/AbsMediaDownloadWorker.kt`,
  `data/workers/AbsProgressSyncWorker.kt`, external metadata/ratings/awards/
  franchises/curated lists/Last.fm/SubtitleDB (`Tmdb*`, `Omdb*`, `MdbList*`,
  `Wikidata*`, `LastFm*`, `HotTracks*`, `SubtitleDb*`, `ui/franchise/`,
  `data/{models,repository}/curated/`, `ui/curated/`,
  `res/drawable-nodpi/cover_*.webp`, `SubtitleSearchPanel.kt`,
  `TvMazeApiService.kt`, `data/models/tvmaze/`,
  `data/{models,repository}/calendar/`, `ui/calendar/`), `retrofit` /
  `socketio`.
- **Removed features:** Server Admin Control Panel (`ui/admin/` except item
  refresh, `ServerAdminRepository*`, `ControlPanel*`, `ScheduledTasks*`),
  In-App Log Viewer & File Logger (`ui/settings/logs/`, `util/logging/` except
  `SdkLogBridge.kt`), Audio Widget (`widget/`, `ui/widget/`,
  `ui/watchlist/`, `data/syncplay/`, `ui/settings/backup/`, `LicensesScreen.kt`,
  `ui/settings/update/`, `data/updater/`, `player/theme/`, Comics archive
  extraction (`libarchive`), `ass-media`, `lottie-compose`, `:homebutton` and
  `:homebutton-shared` helper modules,
  `ui/tv/homebutton/TvHomeButtonDialogs.kt`, `SkipHelperAccessibilityWork.kt`,
  Open-Meteo weather (`data/{models,repository}/weather/`,
  `OpenMeteoApiService.kt`, `ui/tv/weather/`, `ic_weather_*.xml`,
  `METEOCONS-LICENSE.txt`), `ui/tv/{requests,watchpath}/`,
  `ui/watchpath/`, `assets/watch_paths/`, `CoverLettering.kt`, `ui/lockdown/`,
  `data/repository/home/HomeLayout*`, `HomeTheme*`, `ThemedRowLoader.kt`,
  `TvAudiobookshelfSignIn.kt`, `TvAppearanceSettingsScreen.kt`,
  `TvHomeRowsScreen.kt`, `TvLicenseWindow.kt`.
- **Opinionated UX & Resources:** `AppearanceOptionsScreen.kt`,
  `ui/settings/home/`, `FavoritesLayout` / `FavoritesChips.kt` /
  `ui/favorites/chips/`, `EpisodeBlur.kt`, `HeroStyle` variants (locked to
  `FULL_BLEED`), `DetailLayout.CLASSIC` / `EpisodeLayout` (locked to `MODERN`),
  `CardSize` variants (locked to `DEFAULT`), `NavigationSuiteScaffold` /
  `NavigationSuiteState.kt` (drawer-only), `ThemeMode` / `AppFont` selectors
  (locked to System + Dynamic + `Google Sans Flex`), `Playback -> Controls`
  settings & `PauseScreen`, subtitle appearance customizer, `CircleFlag.kt`,
  `assets/flags/`, `showChapters` / `showEpisodeCounts` toggles, and all
  non-English `res/values-*` locales.
- **GitHub Actions:** `.github/workflows/` (CI and publishing run on Jenkins
  instead of GitHub Actions).
- **Room DB Migrations:** Version numbers stay contiguous (`AFINITY_DB_VERSION`
  starting from `93 -> 94`). Discard upstream migrations that only touch
  deleted tables; port migrations touching retained tables to `current + 1`.

## Screen Sizes and Responsive Layout

Every change must work well across all screen sizes, including phones,
foldables (unfolded and folded states), and tablets:

- Verify layouts, navigation (bottom bar vs. navigation rail), spacing, and
  adaptive sizing across compact, medium, and expanded window size classes.
- Avoid hard-coded dimensions or assumptions tied to a single phone portrait
  viewport.

## Verification

Run formatting, static checks, compilation, unit tests, screenshot tests, and
Android Lint via Gradle:

```bash
bash ./gradlew ktfmtCheck checkCancellationRethrow checkItemProjection \
  compileDebugKotlin testDebugUnitTest :app:lintDebug \
  :app:testDebugScreenshotTestDefaultTestSuite
```

Every UI change must have an associated screenshot test—either add a new
screenshot test or update an existing screenshot—so the change can be easily
verified. Update reference screenshots after intentional UI or preview changes,
and visually inspect every modified PNG against `HEAD` before committing
(especially during upstream merges) rather than accepting diffs blindly:

```bash
bash ./gradlew :app:updateDebugScreenshotTestDefaultTestSuite
```

Generate a JaCoCo unit test coverage report (XML and HTML) for debug builds:

```bash
bash ./gradlew :app:createDebugUnitTestCoverageReport
```

Android Lint (with Slack Compose lint checks) uses `app/lint-baseline.xml` so
existing upstream issues are baselined while new warnings and errors fail the
build. After merging upstream changes, refresh the baseline if upstream
introduced new findings:

```bash
bash ./gradlew :app:updateLintBaselineDebug
```
