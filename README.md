# ISS Tracker

[![Latest release](https://img.shields.io/github/v/release/KevinNortier/iss-tracker)](https://github.com/KevinNortier/iss-tracker/releases/latest)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3ddc84?logo=android&logoColor=white)](#requirements)
[![No Google Play Services](https://img.shields.io/badge/Google%20Play%20Services-not%20needed-success)](#privacy)

An Android app that tells you when the International Space Station, and any other satellite you
choose, passes over you, where to look, and when you can see it with your own eyes. It also shows
what's in tonight's sky (the Moon, the planets, bright stars and constellations) and points your phone
at them. It works offline, doesn't need Google Play Services, and keeps your location on your phone.

## Features

- **Satellites** — tracks the ISS by default. Add up to 20 satellites by browsing CelesTrak's lists
  (space stations, amateur radio, weather, brightest), searching by name, or entering a NORAD ID;
  remove and reorder them in Settings → Satellites. Each satellite gets its own colour when it's
  added (different ones for the first 8) and keeps it when you reorder or remove others. Only
  low-Earth orbits are supported for now (high orbits are shown greyed out).
- **Pass list** — every pass of every tracked satellite for the next 10 days in one list, grouped by
  day: rise → highest point → set, with compass directions, maximum elevation and duration. Filter
  chips show all satellites or just the ones you pick. Passes you can see with the naked eye
  (sunlit while your sky is dark) are marked with a ★, and the "Visible" chip shows only those.
  That's only for bright satellites: space stations and CelesTrak's "brightest" list. Other
  satellites get a "sunlit" note instead, since most are too faint to see.
- **Next / current pass** — a countdown to the next pass, or live azimuth and elevation during one.
- **Pass details** — a sky plot of the path (centre = straight up, edge = horizon, north up) with the
  sunlit part highlighted.
- **Tonight** — the night ahead at a glance (the moon button at the top of the pass list): sunset,
  when it's fully dark, and sunrise; the Moon's phase with its rise, highest point and set; each
  planet's times and brightness (or "too close to the Sun"); the constellations high in the sky and
  the brightest stars that are up. Tap anything for its times and a Find in sky button. Handles
  midnight sun, polar night and summer nights that never get fully dark.
- **Find in sky** — point the phone at a satellite, the Moon, a planet, a bright star or a
  constellation: a ring shows where to move the phone, with "turn right / tilt up" guidance and a
  vibration when you're on target. Tap **Change** to pick another target: search by name (also
  "alpha ori"-style designations) or show only what's up now. Use the back of the phone (held like a
  camera) or its top edge (e.g. strapped along an antenna, binoculars or a camera). While the target
  is below the horizon it points at where it will rise next; stars that never rise from where you
  are say so. A constellation shows its brightest stars, each one tap away.
- **Night sky catalogue** — the Moon, all seven other planets, 451 bright stars (253 with their
  official IAU names) and all 88 constellations, built in and calculated on the phone.
- **Compass or gyro heading** — the compass is corrected to true north and warns about magnetic
  interference (it shows the field strength; magnets like MagSafe make it unreliable). Gyro mode
  ignores magnets: north is taken from the compass once when the screen opens, and can be re-aligned
  by pointing at the sun, the Moon, a bright planet or star, or a bright satellite.
- **Reminders** — tap the bell on a pass to get a notification before it rises or reaches its
  highest point (5–60 minutes before, default 15). Uses exact alarms, survives reboots, and follows
  updated orbit data.
- **Location** — your current position (GPS / network) or a saved location you enter by hand.
- **Minimum elevation** — hide low passes behind trees and buildings (0° / 5° / 10° / 20°).
- **Minimum highest point** — hide passes that never get high enough (up to 45°).
- **Themes** — system, light, dark, and a red-on-black night mode that keeps your eyes dark-adapted.
- **Details screen** — distance, range rate, sunlight, sun elevation and the age of the orbit data.

## Install

<a href="https://github.com/KevinNortier/iss-tracker/releases/latest"><img src="docs/images/badge_github.png" alt="Get it on GitHub" height="48"></a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.kevinnortier.isstracker%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FKevinNortier%2Fiss-tracker%22%2C%22author%22%3A%22KevinNortier%22%2C%22name%22%3A%22ISS%20Tracker%22%2C%22additionalSettings%22%3A%22%7B%5C%22appName%5C%22%3A%5C%22ISS%20Tracker%5C%22%2C%5C%22appAuthor%5C%22%3A%5C%22Kevin%20Nortier%5C%22%2C%5C%22allowedSigningCertHashes%5C%22%3A%5C%226F%3A67%3A21%3A27%3A76%3AF5%3A2E%3A3A%3A81%3A02%3A95%3A81%3AE9%3A0A%3A2C%3AB5%3A12%3ABC%3AEC%3AB7%3AE4%3A0E%3AB8%3AC4%3A94%3A21%3A93%3AB1%3A8A%3A42%3A28%3AD8%5C%22%2C%5C%22about%5C%22%3A%5C%22Pass%20times%2C%20reminders%20and%20Find%20in%20sky%20for%20the%20ISS%20and%20other%20satellites.%20Works%20offline%2C%20no%20Google%20Play%20Services.%5C%22%7D%22%7D"><img src="docs/images/badge_obtainium.png" alt="Get it on Obtainium" height="48"></a>

### Recommended: Obtainium

[Obtainium](https://obtainium.imranr.dev/) installs apps straight from their GitHub releases, keeps them
up to date, and checks that every update is signed with the same key.

Tap **Get it on Obtainium** on your phone: it adds ISS Tracker to Obtainium with its name, description
and signing certificate filled in (Obtainium then refuses updates signed with any other key). If Obtainium isn't
installed yet, the page helps you get it first.

Or add it by hand:

1. Install Obtainium (see its website).
2. In Obtainium, tap **Add App** and enter `https://github.com/KevinNortier/iss-tracker`.
3. Tap **Install**. Obtainium will notify you about new versions from then on.

### Manual

Tap **Get it on GitHub** to open the latest release, download `iss-tracker-<version>-release.apk` and
open it on your phone. Android asks once to allow installs from your browser or file manager. You won't
get update notifications this way; check the [Releases page](https://github.com/KevinNortier/iss-tracker/releases)
now and then.

### Verify the app

Official builds have this package name and are signed with this certificate:

Package name:

```
io.github.kevinnortier.isstracker
```

Signing certificate SHA-256:

```
6F:67:21:27:76:F5:2E:3A:81:02:95:81:E9:0A:2C:B5:12:BC:EC:B7:E4:0E:B8:C4:94:21:93:B1:8A:42:28:D8
```

To check a downloaded APK on a computer with the Android SDK build tools:

```sh
apksigner verify --print-certs iss-tracker-<version>-release.apk
```

The `certificate SHA-256 digest` it prints must match the fingerprint above (the same value, without
colons, in lower case). On the phone, apps like [AppVerifier](https://github.com/soupslurpr/AppVerifier) can check an installed app against the
package name and fingerprint. If they don't match, don't install it.

## Privacy

- Your location is only used on the phone to calculate the passes. It is never sent anywhere.
- The only network requests go to [CelesTrak](https://celestrak.org/): downloading the orbit data
  (TLE) of your satellites about once a day, and, while you add satellites, its lists and your search
  text. They contain no personal data.
- No ads, no analytics, no Google Play Services.

## Requirements

- Android 12 (API 31) or newer.
- Works on de-Googled Android such as GrapheneOS: it uses the platform `LocationManager`
  (AOSP fused provider, GPS or network), not Google's location services.

### Permissions

| Permission | Why |
|---|---|
| Internet | Download orbit data from CelesTrak. |
| Location (precise or approximate) | Calculate passes for where you are. Approximate is enough for pass times; precise helps "Find in sky". Optional if you use a saved location. |
| Notifications | Pass reminders. |
| Exact alarms (`USE_EXACT_ALARM`) | Reminders arrive on time, also when the phone is idle. |
| Run at startup | Re-arm reminders after a reboot. |

## How it works

- **Orbit data:** the current two-line element set (TLE) of each tracked satellite (the ISS is NORAD
  25544) from CelesTrak's GP API, cached on the phone and refreshed daily in the background
  (WorkManager). The app warns when the data is more than 3 days old. Satellite lists come from the
  same API (groups `stations`, `amateur`, `weather`, `visual`, plus name search), cached for a day.
- **Orbit model:** a Kotlin port of the SGP4 propagator from David Vallado's reference implementation
  (*Revisiting Spacetrack Report #3*, AIAA 2006-6753). Only near-earth orbits (period under 225 minutes,
  like the ISS) are supported.
- **Look angles:** TEME → Earth-fixed via GMST, observer on the WGS-84 ellipsoid, giving azimuth,
  elevation, range and range rate.
- **Visibility:** a low-precision solar ephemeris and a cylindrical Earth shadow; a pass is visible
  when the satellite is sunlit, above the horizon, and the sun is more than 6° below your horizon.
- **Pass prediction:** 30-second search steps, bisection for rise/set and golden-section search for
  the highest point (about 0.1 s precision).
- **Find in sky:** the rotation-vector sensor gives the phone's orientation; the target direction is
  rotated into the phone's frame, and the compass is corrected with the magnetic declination
  (`GeomagneticField`). Gyro mode uses the game rotation vector (gyro + accelerometer, no
  magnetometer) and a heading offset set from the compass, the sun or the target.
- **Moon, planets and stars:** the Moon from the main terms of the ELP-2000/82 lunar theory as given
  by Jean Meeus (*Astronomical Algorithms*, ch. 47); the planets from JPL's approximate Keplerian
  elements (E. M. Standish, valid 1800–2050) with light time and the classic magnitude formulas
  (including Saturn's rings); stars from Hipparcos positions with proper motion. Everything is
  precessed to the date and goes through the same Earth-fixed → azimuth/elevation step as the
  satellites, with atmospheric refraction near the horizon. Rise and set times use the almanac
  conventions (34′ of refraction, plus the Sun's and Moon's radius); 5-minute search steps refined to
  a second.

### Accuracy

The calculations are unit-tested against independent, well-established implementations:

| Check | Compared with | Worst difference |
|---|---|---|
| SGP4 positions (7 test orbits) | python-sgp4 (Vallado's code) | < 0.00001 mm |
| Azimuth / elevation | Skyfield | 0.0012° |
| Range | Skyfield | 33 m |
| Sun direction | Skyfield + JPL DE421 | 0.010° |
| Pass rise / highest / set times (66 passes) | Skyfield `find_events` | 0.27 s |
| Visible-to-the-eye flag | Skyfield | 66 / 66 identical |
| Moon direction / distance | Skyfield + JPL DE421 | 0.003° / 0.011% |
| Planet directions (all 7) | Skyfield + JPL DE421 | 0.08° (Saturn), 0.04° (Jupiter), ≤ 0.02° others |
| Star directions (6 stars, incl. fast movers and Polaris) | Skyfield (from raw Hipparcos) | 0.008° |
| Rise / set times (Sun, Moon, planets, stars) | Skyfield almanac | 16 s (mostly 1–3 s) |
| Moon phase times (2027) | Skyfield almanac | 37 s |
| Planet magnitudes | Skyfield | 0.43 (Mercury) |

The real-world accuracy is limited by the orbit data itself: TLEs drift by a few km per day, which
is why the app refreshes them daily.

## Building

Open the project in Android Studio, or from the command line (JDK 17+):

```sh
./gradlew assembleDebug          # build the debug APK
./gradlew testDebugUnitTest      # run the unit tests
./gradlew lintDebug              # Android lint
```

The debug APK ends up in `app/build/outputs/apk/debug/` (`iss-tracker-<version>-debug.apk`). Debug builds
use the package name `io.github.kevinnortier.isstracker.debug` and the name "ISS Tracker (debug)", so they
install next to the release app. They have a red bug badge on the launcher icon and next to the title.

### Versions

The version is set in one place, `appVersion` in `app/build.gradle.kts` (semantic versioning,
`MAJOR.MINOR.PATCH`). The `versionCode` Android uses for updates is derived from it as
`MAJOR × 10000 + MINOR × 100 + PATCH` (1.0.0 → 10000, 1.2.3 → 10203).

### Release builds

`./gradlew assembleRelease` signs the APK if a `keystore.properties` file exists in the project root
(git-ignored) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without it the release
APK is built unsigned. The APK is also copied to `release/` in the project root (git-ignored).

### Regenerating the test reference data and the star catalogue

`tools/generate_orbit_reference.py` produces `ReferenceData.kt` (used by the orbit tests) with
python-sgp4 and Skyfield. `tools/generate_sky_reference.py` produces `SkyReferenceData.kt` (used by the
Moon, planet and star tests), and `tools/generate_sky_catalog.py` builds the app's star and
constellation catalogue `SkyCatalogData.kt`; their docstrings list the catalogue files to download first. Run it from a scratch directory outside the project, because Skyfield
downloads the JPL ephemeris `de421.bsp` (~17 MB) into the current directory:

```sh
python -m venv venv
venv/bin/pip install sgp4 skyfield          # venv\Scripts\pip on Windows
venv/bin/python <project>/tools/generate_orbit_reference.py
```

## Project structure

```
app/src/main/java/io/github/kevinnortier/isstracker/
├── orbit/       TLE parser, SGP4, frames, look angles, sun, pass prediction (pure Kotlin)
├── astro/       Moon, planets, star catalogue, rise/set, Moon phases, tonight's sky (pure Kotlin)
├── data/        TLE download + cache + daily refresh, CelesTrak catalog, settings (DataStore)
├── location/    device location (LocationManager)
├── notify/      pass reminders: planning, exact alarms, notifications, boot receiver
├── sensors/     orientation sensor and pointing math
└── ui/          Compose screens: passes, pass details, find in sky, tonight, details, satellites, settings
```

## Credits

- Orbit data: [CelesTrak](https://celestrak.org/) (Dr T.S. Kelso).
- "Get it on Obtainium" badge: from the [Obtainium](https://github.com/ImranR98/Obtainium) project.
- "Get it on GitHub" badge: the one Obtainium's README uses, from
  [OAndBackupX](https://github.com/machiav3lli/oandbackupx).
- SGP4: David A. Vallado, Paul Crawford, Richard Hujsak, T.S. Kelso, *Revisiting Spacetrack Report #3*
  (AIAA 2006-6753).
- Test references: [python-sgp4](https://pypi.org/project/sgp4/) (Brandon Rhodes) and
  [Skyfield](https://rhodesmill.org/skyfield/).

### Night sky data

- Star positions, motions, magnitudes and colours: the Hipparcos catalogue (ESA 1997, *The Hipparcos
  and Tycho Catalogues*, ESA SP-1200), from the copy at NASA's
  [HEASARC](https://heasarc.gsfc.nasa.gov/).
- Bayer and Flamsteed designations: the Yale Bright Star Catalogue, 5th ed. (Hoffleit & Warren 1991),
  also from HEASARC.
- Star names: the [IAU Catalog of Star Names](https://www.iau.org/public/themes/naming_stars/)
  (IAU Working Group on Star Names), licensed under
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); taken from the WGSN's
  [IAU-CSN table](https://www.pas.rochester.edu/~emamajek/WGSN/IAU-CSN.txt).
- Constellation names and boundaries (used to place the stars and the constellation centres): the
  IAU boundaries (Delporte 1930; Roman 1987) as bundled with Skyfield.
- Moon: Jean Meeus, *Astronomical Algorithms* (2nd ed., 1998), ch. 47, after the ELP-2000/82 theory
  of M. Chapront-Touzé and J. Chapront; the coefficient tables as transcribed in
  [astropy](https://www.astropy.org/) 5.3 (3-clause BSD license).
- Planets: E. M. Standish, *Keplerian Elements for Approximate Positions of the Major Planets* (JPL).
- Icons: the crescent moon and the debug bug are [Material Icons](https://fonts.google.com/icons)
  (Apache License 2.0).

## License

Copyright (C) 2026 Kevin Nortier

ISS Tracker is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version (SPDX: `GPL-3.0-or-later`).

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
[LICENSE](LICENSE) file for the full text.
