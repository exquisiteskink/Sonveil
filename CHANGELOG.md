# Changelog

## 1.3.21 — 2026-12-20

### Fixed
- Fixed album, artist, favorites, and artwork lists failing to load on OpenSubsonic/Navidrome servers that return `releaseDate` and `originalReleaseDate` as `{year, month, day}` objects. Both album models now normalize object and string date forms.

### Validation
- Album grouping, repository, model, OpenSubsonic date/folder decoding tests: 34 pass.
- Release build compiled and signed by GitHub Actions; `apksigner verify` passed.

## 1.3.20 — 2026-12-20

### Fixed
- Fixed album, artist, favorites, and artwork lists failing to load on servers that return `musicFolderId` as a number in `AlbumID3` responses. The new index model now decodes both numeric and string `musicFolderId` values.

### Validation
- Album grouping, repository, model, and music-folder ID decoding tests: 33 pass.
- Release build compiled and signed by GitHub Actions; `apksigner verify` passed.

## 1.3.19 — 2026-12-20

### What's new
- Unified album grouping across Albums, Artists, Home, Search, Favorites, and Android Auto. Albums split into multiple server entries are shown as one group and opened into a merged, deduplicated track list.
- A persistent, account-scoped album index is refreshed in the background after sign-in. The index is swept per music folder and hydrated off the main thread so grouping works across pages and sessions.
- Album artwork now walks ordered library candidates (group member albums, tracks, and album IDs) before lazily resolving same-origin `getAlbumInfo2` images. Android Auto album tiles use album-mode artwork URIs and grouped albums try sibling cover IDs.

### Fixed
- Album grouping no longer merges albums from different music folders or differing nonblank artist IDs.
- Re-feeding grouped display albums into the repository no longer inflates song counts or durations; loaded groups use exact deduplicated counts.
- `AlbumScreen` and `ArtistAlbumsScreen` refresh when a background library sync completes.
- Album-info artwork caching is account-scoped, does not cache empty failures, and empty successful library sweeps no longer wipe a populated index.
- Metadata and artwork fallbacks: decoded HTML entities in artist biographies, filtered mismatched popular tracks, prevented album covers from being used as artist portraits, and scoped download progress to the correct collection.
- Library index loading no longer blocks the UI thread, and persisted snapshots are ignored when the index schema changes.

### Validation
- Album grouping, repository, and model tests: 32 pass.
- Debug compilation and targeted album/model tests pass on the host build.

## 1.3.17 — 2026-10-20

### Fixed
- Equalizer changes now reach the audio thread promptly instead of potentially keeping the previous curve indefinitely (memory visibility of the live EQ state).
- Album artwork lookup for Android Auto can no longer hold a worker thread for up to a minute on a hung server; the resolve is now bounded to 10 seconds.
- Clearing offline downloads reports "Could not clear downloads" instead of crashing when the filesystem refuses the operation.
- "Play next" / "Add to queue" used before the player connects no longer discards the restored playback position.
- Seeking works again while the track duration is still unknown (it previously snapped to the start).
- Recent searches no longer corrupt when a query contains a control character; storage is now a JSON array with legacy migration.
- Playback look-ahead prefetch re-runs after switching accounts so the new account's cache is populated.

### Validation
- 183 debug JVM/Robolectric tests pass.

## 1.3.16 — 2026-10-19

### Fixed
- Restore swiping on the Now Playing screen. The scrollable metadata column added in 1.3.15 for large-text accessibility was consuming vertical drags before the player sheet could see them, so neither swiping up to the queue nor swiping down to collapse worked anywhere over the content. Unconsumed scroll and flings are now forwarded to the player sheet, keeping edge scrolling and accessibility behavior intact.

### Validation
- Compose UI tests confirm fast, medium, and short upward swipes on the artwork open the queue; a deliberately slow swipe settles back on the player as intended.
- 180 debug JVM/Robolectric tests pass; release build compiled.

## 1.3.15 — 2026-10-11

### Changed
- Show explicit loading, failure, retry, and genuinely empty library states; keep Back available when details fail.
- Guard search and album pagination against stale responses and duplicate in-flight page requests; retain confirmed pages on failure.
- Keep the flat seek bar while adding screen-reader progress actions, keyboard seeking, and visible focus feedback.
- Show sustained buffering honestly and allow pausing pending playback before the media session connects.
- Use readable metadata/error roles in both themes and keep saturated light artwork washes luminous enough for dark text.
- Adapt Now Playing to short windows and large text, keep transport/queue access visible, and hide inactive sheets from accessibility navigation.
- Reserve measured mini-player space in scrolling screens, use an adaptive artist grid, and allocate 48dp player metadata actions.
- Label technical format information as source-file metadata rather than device-output quality.
- Keep landscape player artwork square inside its measured pane after transport/queue allocation.
- Add visible labels to existing navigation tabs with matching mini-player clearance.
- Limit Home to six playlist previews and add a complete lazy playlist list with Back, loading/error states, and retry.
- Use consistent title/artist typography and trailing duration in song rows without changing playback actions.

### Validation
- 179 debug JVM/Robolectric tests passed after the initial P1 slice; debug APK built.
- Debug/release lint: no errors, 37 warnings and 5 informational findings each.
- Normal-size phone smoke tests cover player/queue, labeled navigation, playlist browsing, and track rows. Full TalkBack, physical keyboard, server-failure, and audio acceptance remain pending. See `docs/design-review/P0-IMPLEMENTATION.md` and `docs/design-review/P1-IMPLEMENTATION.md` for scope and acceptance gaps.

## 1.3.14 — 2026-10-10

### What's new
- Sonveil keeps up to 256 MB of recently streamed music to reuse during playback. This temporary cache is separate from music you choose to download.
- Album artwork is shared more consistently between the phone player, notifications, and Android Auto.
- Android Auto now has Playlists, Recently played, Favorites, and Library sections. In Library, browse artists, their albums, and the songs on each album.

### Fixes
- Album artwork requests no longer hold up unrelated artwork lookups while waiting for the server.
- Signing back into the same account no longer invalidates artwork links already used by Android Auto.
- Playback handles sign-out during loading as a temporary error rather than leaving the player stuck with a permanent error.
- Fix an equalizer timing issue that could apply audio filters to the wrong channel.
- Audio formats unsupported by the DVC safety filter now bypass that filter instead of stopping playback.
- Equalizer settings survive restarts on phones whose language uses commas in decimal numbers.
- Batch downloads do their file work away from the screen's main thread to reduce freezes.
- If the download list becomes damaged, Sonveil keeps a copy for recovery instead of silently discarding it. Automatic recovery of that list is not included.

### Cleanup
- Complete the Sonveil naming cleanup in the active app code, themes, and notification icon.
- Keep existing saved settings, credentials, compatibility IDs, and signing identity so the naming cleanup does not break upgrades.

### Validation
- All 146 release-build unit tests passed; release lint reported no errors (36 warnings and 6 informational findings).
- Release APK signature, alignment, version, and non-debuggable packaging were verified; signing certificate matches the published 1.3.13 APK.
- The instrumentation-test APK built, but device tests were not run. Phone launch, on-device visuals, connected Android Auto, and external Poweramp EQ/Wavelet were not tested.

## 1.3.13 — 2026-10-09

### Changed
- Derive a full Material 3 color scheme from one album-art seed so the seek bar, mini progress, Settings buttons, sliders, switches, selected navigation, and action buttons follow the artwork.
- Keep the static gold fallback when nothing is playing.

### Validation
- 123 unit tests passed; lint reports no errors.
- On-device visuals were not checked (no phone attached). A connected car and external Poweramp EQ/Wavelet were not tested.

## 1.3.12 — 2026-10-06

### Fixed
- Apply Track/Album ReplayGain in decoded PCM with native sample byte order, without enabling DynamicsProcessing for gain tags.
- Set gain before startup buffering to prevent an initial loud burst; keep independent gain during crossfades.
- Ignore malformed peak tags that previously suppressed playback volume.

### Changed
- Sign account-scoped artwork capabilities and restrict server artwork URLs to the configured origin.
- Require explicit consent for authenticated LAN HTTP while retaining saved account fields.
- Verify Android Auto, Automotive, and Assistant host identity and resolve authenticated stream URLs inside the player.
- Bound downloads to 2 GiB per file and 32 GiB total storage, retain 128 MiB free space, and enforce a 30-minute request deadline.
- Limit local artwork imports to 8 MiB and route voice playback through the authorized media service.

### Validation
- 116 unit tests and 11 release device tests passed; lint reports no errors.
- Galaxy Z Fold6 playback, artwork, ReplayGain, and pause/resume checks passed, including the Shinedown regression. A connected car and external Poweramp EQ/Wavelet were not tested.

## 1.3.11 — 2026-10-01

### Fixed
- Fall back between artwork sources and show placeholders for missing album/artist images.
- Decode local media-session artwork correctly for notifications.
- Isolate artwork by account, bound the cache, and publish concurrent downloads atomically.
- Serialize album initial loading and pagination; cancel obsolete lyrics requests.

### Changed
- Share lifecycle-aware playback UI state and narrow Home/song-row observations.
- Animate palette backgrounds during drawing and use smaller palette input bitmaps.
- Offer only Ko-fi and Liberapay donations, both under exquisiteskink, in the README, GitHub funding links, app Settings, and F-Droid submission metadata.
- Prepare the F-Droid build recipe; official repository inclusion is pending.

### Validation
- 100 unit tests and two artwork device tests passed; lint reports no errors.
- Galaxy Z Fold6 manual release checks passed for artwork, playback controls, album pagination, notifications, and theme changes. A short frame sample recorded 1.86% jank and a 16 ms 99th percentile; car and unfolded-display checks remain outstanding.

## 1.3.10 — 2026-09-26

### Fixed
- Register Sonveil with Android Auto as a media app so the car launcher can show the Sonveil name and icon and open the player.
- Let Android Auto, Automotive, and Assistant hosts browse and play when the media session is not marked trusted, and show Playlists, Recently played, Favorites, and Recently added before saved credentials are restored.
- Return the full library list when Android Auto does not request a page size.
- Serve album, playlist, and song artwork through a local content URI so Android Auto can display covers.

### Validation
- 88 unit tests passed; Android lint reported no errors and 19 warnings. The signed release APK matches the certificate used by 1.3.9. Android Auto launcher presence was not checked on a car or Desktop Head Unit.

## 1.3.9 — 2026-09-26

### Changed
- Show Home playlists as text chips, so playlists without uploaded artwork remain easy to browse. Remove the redundant Continue shelf.
- Add real device screenshots and refreshed installation, feature, and build guidance to the README.

### Fixed
- Shuffle the full active queue with the playing song first while preserving duplicate entries, playback position, and the current audio stream.
- Make Queue open reliably with an upward swipe, close smoothly with a fast downward swipe, and remain available for the next gesture.

### Validation
- 72 unit tests passed; Android lint reported no errors. The signed release APK was verified against the 1.3.8 certificate and installed over an existing Galaxy Z Fold 6 build. Home, playback, Queue gestures, and playlist navigation were checked on-device.

## 1.3.8 — 2026-09-25

### Changed
- Identify the app as Sonveil everywhere, including the Android package `app.sonveil.music` and the application label. This does not replace an install of 1.3.7 or earlier, which used `app.auralis.music`.
- Replace the genre equalizer presets with a vertical 10-band equalizer and a parametric equalizer. Both include a preamp.
- Add AutoEQ headphone search (8,849 measurements). The chosen curve is saved for the connected output and restored when that output connects.
- Browse the full album list, open all favorites, and load more search results.
- Resume an offline download after Wi-Fi returns or the app restarts, and continue past a single failed track.

### Fixed
- Stop playback from dying in the equalizer with `The source buffer is this buffer`.
- Stop inserting a fade-in on every track change when no external equalizer is installed.
- Keep the sleep timer across seek and automatic track changes.
- Open an artist’s full album grid without crashing.

### Validation
- Unit tests passed. A debug build on a Galaxy Z Fold 6 loaded 8,849 AutoEQ measurements and played without the equalizer runtime error.

## 1.3.7 — 2026-09-25

### Fixed
- Restore clean playback and Pause with Poweramp Equalizer DVC on the Galaxy Z Fold 6. Keep the existing Poweramp-facing Android application label while the launcher and media session identify as Sonveil.

### Validation
- The pre-rebrand Auralis 1.3.5 APK and the Sonveil fix were compared on the same Fold 6. The final Sonveil build played and paused cleanly in five low-volume checks without a burst or repeated audio.

## 1.3.6 — 2026-09-24

### Changed
- Rebrand the app as Sonveil with a new adaptive launcher icon and matching legacy icons.
- Add subtle glass surfaces and blue and amber accents while keeping the existing screen layout.
- Make the collapsed player opaque, add space above the bottom navigation, and reduce the navigation height.
- Rename the repository and release downloads to Sonveil. The Android app ID remains `app.auralis.music` for in-place updates and saved data.

### Validation
- 63 unit tests passed; Android lint reported 0 errors and 18 warnings. The design was reviewed on a Galaxy Z Fold 6, and the collapsed player and navigation spacing were confirmed on-device.

## 1.3.5 — 2026-09-24

### Fixed
- Keep Poweramp Equalizer's DVC session active across Pause, Resume, seeks, skips, and album changes to prevent brief full-volume bursts.
- Keep ordinary song changes and quick Resume natural while retaining a guarded fallback for cold starts and long pauses.
- Match Now Playing artwork to the album cover shown on Home and the album page, and retain artwork during song changes to avoid blank flashes.

### Validation
- 63 unit tests passed; Android lint reported 0 errors and 18 warnings. A Galaxy Z Fold 6 with Poweramp Equalizer DVC enabled had no audible bursts during quick Pause/Resume, seeks, skips, album changes, automatic next, or Resume after a 15-second pause at low speaker volume.

## 1.3.4 — 2026-09-23

### Fixed
- Guard seeks, queue replacement, pause/resume, and error recovery so audio stays muted while a new AudioTrack is prepared for Poweramp Equalizer DVC.
- Pause at automatic song boundaries when a known external EQ is installed, then advance and resume after the new AudioTrack settles. This introduces a brief gap and disables overlapping crossfade in that mode.
- Clarify the playback settings when the external EQ safety path is active.

### Validation
- 59 unit tests passed; Android lint reported 0 errors and 18 warnings; debug and release APKs assembled. Device testing with Poweramp Equalizer DVC was not available in this environment.

## 1.3.3 — 2026-09-22

### Added
- Search suggestions from `search3`, recent searches, and song actions for playback or navigation to the artist or album (#28, #29).

### Fixed
- Wait for saved-session restoration before showing Login; transient server failures retain the signed-in app shell (#27).
- Recover from transient playback connection errors with retry controls and refreshed stream URLs in the existing queue (#30).
- Mute during media transitions while the external equalizer binds; disable dual-player crossfade when Poweramp Equalizer or a known external EQ is installed (#31).

### Validation
- 59 unit tests passed; Android lint reported 0 errors and 18 warnings; debug and release APKs assembled. Device playback and Poweramp Equalizer testing were not performed.

## 1.3.2 — 2026-09-22

### Fixed
- Restored the flat Now Playing seek bar and removed the unfinished waveform UI (#25).
- Kept one audio session for the playback service lifetime, including crossfade, to avoid Poweramp Equalizer DVC volume spikes during session changes. First playback waits briefly while the external EQ binds (#26).

### Validation
- 50 unit tests passed; Android lint reported 0 errors and 18 warnings; debug and release APKs assembled. Device testing with Poweramp Equalizer was not performed.

## 1.3.1 — 2026-09-22

### Fixed
- Session restoration retries after transient network failures instead of leaving the app signed out until restart (#16).
- Offline downloads trust a valid response `Content-Length`, while retaining metadata-size validation when the response length is unavailable (#18).
- Album track lists tolerate duplicate server media IDs without Compose key collisions (#19).
- Sleep timers survive reboot, keep monotonic timing during the same boot, and stay synchronized with Settings when cleared (#20, #22).
- Crossfade now overlaps players without stealing audio focus, and releases the fading player's EQ before attaching EQ to the promoted player (#15, #17).
- Queue, playback position, shuffle, and repeat state restore after process death, including service-first notification, Bluetooth, and Android Auto resumption (#21).

### Validation
- Complete unit tests, Android lint, and release APK assembly checked before publication. Device and Android Auto head-unit tests were not run.

## 1.3.0 — 2026-09-22

### Added
- Softer motion throughout Home, navigation, Now Playing, and the mini-player: shared motion tokens, gentle list snap settling, card and play-button press feedback, smoother palette changes, and album-art crossfades (#11, #12, #13).

### Fixed
- ReplayGain now uses `DynamicsProcessing` input gain when available, keeping the player volume at unity and avoiding the hard volume jumps that could conflict with Poweramp Equalizer DVC on track changes (#10).
- External equalizers receive audio-effect control-session open/close broadcasts; platforms without `DynamicsProcessing` use a short smooth volume ramp as a fallback (#10).

### Validation
- Combined unit tests, Android lint, and APK build checked before publication. Device testing, including Poweramp DVC validation, was not run.

## 1.2.0 — 2026-09-21

### Added
- Offline album/playlist downloads, account-scoped local storage, and Home → Downloads for playback after an offline restart (#5).
- Sleep timer in Settings → Playback (15 / 30 / 45 / 60 minutes or end of track), with safe crossfade cancellation and item-boundary stopping (#4).
- Android Auto browsing for playlists, recently played albums, favorites, and recently added albums; preserves phone queues and duplicate playlist occurrences (#8).
- Bit depth alongside sample rate on Now Playing, using metadata for the current song and omitting unavailable values.
- Artwork override storage and rendering scaffold with observable revisions and collision-resistant file keys; picker and app wiring remain follow-up work (#1).

### Validation
- Combined unit tests, Android lint, and APK build checked before publication. Device and Android Auto head-unit tests were not run.

## 1.1.6 — 2026-09-21

### Fixed
- Removed the large empty gap in Now Playing: the seek bar now sits beneath the artwork, with track details and playback controls grouped closely below it (#9).

### Changed
- Enlarged the Now Playing playback controls (#9).
- Reorganized Home around larger playlist cards, Continue, recently played and recently added albums, compact favorite tracks, artists in rotation, and genres; removed the For you artist-mix section (#7).

## 1.1.5 — 2026-09-20

### Added
- Genre chips and recently played artists on Search when the query is blank and the search field is unfocused (#2).
- Album year and record label when supplied by the server (#3).

### Changed
- Enlarged Now Playing artwork, moved the close button to the top, and placed seek and playback controls lower on the screen (#6).

## 1.1.4 — 2026-09-19

### Changed
- Made the mini-player, now-playing, and queue transitions continuous and velocity-aware.
- Kept navigation and screen layout stable while the player moves, avoiding the mid-animation jump.
- Isolated playback-position updates and deferred queue rendering to reduce animation-frame work.

## 1.1.3 — 2026-09-19

### Added
- Multi-disc album support. Album pages now separate and label discs, keep disc and track order in the playback queue, and handle untagged tracks as disc 1.

## 1.1.2 — 2026-09-18

### Removed
- AutoEq-style headphone targets from the equalizer. The 10-band EQ and general presets remain.

## 1.1.1 — 2026-09-18

### Fixed
- Playback failed on 1.1.0. Custom EQ/ReplayGain audio processors sat in ExoPlayer’s sink and aborted original/hi-res streams. EQ now attaches to the audio session (DynamicsProcessing / platform equalizer); ReplayGain/R128 and the peak limiter apply as output gain.

## 1.1.0 — 2026-09-18

Playback and listening tools.

### Added
- ReplayGain / R128 with track or album gain and an optional peak limiter
- True gapless playback
- Crossfade (1–12 s). Requires gapless; turning gapless off turns crossfade off
- Synced lyrics on now playing from Navidrome/OpenSubsonic (`getLyricsBySongId`, then `getLyrics` / LRC)
- 10-band software equalizer with on/off, general presets, and AutoEq-style headphone targets
- Pause when headphones or Bluetooth audio disconnect
- Settings grouped into Account, Appearance, Playback, Equalizer, and About

### Changed
- Seek bar and player colors still follow the current album art

## 1.0.1 — 2026-09-18

### Fixed
- In-app player could not connect after 1.0.0, so login worked but nothing played. The session now accepts the app’s own controller and still rejects untrusted apps injecting a queue.

## 1.0.0 — 2026-09-18

First public release.

- Navidrome / Subsonic / OpenSubsonic client
- Playlist-first home, favorites, artist grid, search
- Album-art color wash and waveform seek bar
- Heart favorites (`star` / `unstar`)
- Token auth, Keystore-encrypted credentials, HTTPS with LAN-only HTTP
