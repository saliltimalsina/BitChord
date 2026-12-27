# BitChord fork: Morioh FM (Prism)

Personal fork of `kushagrasinghx/BitChord`, a Kotlin / Compose music player.
Current work is on the `prism` branch: **Morioh FM**, a redesigned Android build
that installs beside the normal app (`com.dev.bitchord.prism`). "Prism" is still
its name in code, commits and the Gradle flavor.

This repo is public. Never commit keys, passwords, personal details or
machine-specific paths.

## What matters now

1. **Phone first.** Most new work goes in the Android phone app. Leave web, TV,
   Wear and desktop alone unless asked.
2. **Don't break or drop features we already added** (list below). A redesign may
   move or restyle a feature, but it must stay reachable and working. Ask before
   removing one.
3. **Keep Prism changes behind the flag**, so the dev and prod apps don't change.

## Where things are

- `app/`: phone app. `app/src/prism/`: Prism's manifest, icons, colours, widgets XML
- `app/.../ui/prism/`: `PrismChrome.kt` (bottom controls), `PrismArtist.kt` (artist page)
- `app/.../widget/PrismWidgets.kt`: Now Playing, Record and Mixtape widgets
- `app/.../data/canvas/FanartArt.kt`: fanart.tv artist logos and photos
- `sharedUi/.../ui/prism/`: `PrismArt`, `PrismPrint`, `PrismSurfaces`, `PrismMode`
- `sharedUi/.../ui/screens/`: Home, Library, Search, Explore; also used by desktop
- `shared/`: shared code. `web/`, `tv/`, `wearos/`, `backend/`: the other parts

In `app/` check `BuildConfig.PRISM`. In `sharedUi/` check `PrismMode.enabled`,
which the app sets at startup.

## Phone features to keep

**Prism design**
- Floating glass bottom bar: back and more circles, Home / Library / Search pill,
  glass mini player; tabs glow in the playing song's colours
- Radio and Explore open from Search, and Back returns to Search
- Page titles sit in the page, below the account photo (the top bar was tried and
  read worse)
- Artist page: Music / Library switch, star, shuffle, large Play, fanart logos
- Release header, also on device folders, with Download all beside Play
- Print look: paper and ink, one spot colour, duotone, halftone and grain, on
  Replay cards, mood covers, Library folders, art-less covers and the widgets

**Added before Prism**
- Home: daylist, your playlists and albums, From Spotify, Recent playlists (counts
  lists played from, not just opened; syncs through the account)
- Library: search, Spotify section with View all, three-across grids
- Search: Spotify's public playlists
- Artist page: On Spotify row (This Is, Radio)
- Playlists: select several songs, edit description and visibility, find a
  playlist in Add to playlist
- Play counts on album songs and an artist's top songs

Connect, Your devices and the fork's own party server were built and then
reverted on purpose (`45cd0820`). Don't bring them back unless asked.

## Mistakes already made once

- Glass inside a page must not sample the backdrop. It makes the layer draw
  itself and crashes the app. Only the floating controls may sample it.
- Draw the backdrop inside each page. Behind the glass layer it shows as black.
- Song rows must not paint an opaque background over the backdrop, but the Listen
  Together sheet must stay opaque.
- Keep the backdrop still. Animating it re-blurred the page at 120fps.
- Declare state before `init` reads it. Getting this wrong crashed fresh installs
  that were signed out.
- MusicBrainz allows one request a second. Keep the spacing and the disk cache.

## Branches

- `prism`: current work, built on top of `personal`
- `personal`: the fork's everyday build, with phone and web features merged
- `main`: follows upstream's `main`
- `feat/android-*`: single phone features, already included in `prism`
- Other `feat/*` and `fix/*`: mostly single web features and fixes, kept as
  separate branches for upstream PRs, one feature each

Don't merge `prism` into `main` or a PR branch. Start upstream PR branches from
`upstream/main`.

## Build

Use JDK 21; Java 26 fails. On macOS with Homebrew:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
./gradlew :app:installPrismDebug        # build and install on a phone
./gradlew :app:testPrismDebugUnitTest   # unit tests
./gradlew :app:assemblePrismRelease     # release APK
```

Two private files stay out of git:
- `local.properties`: `sdk.dir` and `FANART_API_KEY` (without it, no fanart)
- `keystore.properties`: signing details; `storeFile` is this machine's path to the
  `.jks`. Release updates need the same key every time.

Before finishing a phone change, check it on a device in the Prism build. If it
touched `sharedUi/`, check that the dev build still looks the same.

## Two laptops

`git pull` before starting; commit and `git push` before switching.
