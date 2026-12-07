# Pixel Seasons

A pixel-art screensaver for Android TV, Google TV and Fire TV. A red house by a Norwegian fjord, two people living
their day, the real sun and moon for where you live, today's weather from [yr](https://www.yr.no), and a calendar
full of small occasions. Now and then something strange passes through.

![Christmas Eve, with Santa over the fjord](docs/christmas-eve.png)

| | |
|---|---|
| ![Summer night with a bonfire](docs/summer-night.png) | ![17 May with the flag and a balloon](docs/17-may.png) |
| ![Northern lights in January](docs/aurora.png) | ![A UFO takes the snowman](docs/ufo.png) |
| ![Halloween, pumpkins and bats](docs/halloween.png) | ![Fireworks at midnight on New Year's Eve](docs/new-year.png) |

*Screenshots from a Fire TV Stick 4K, drawn at 320×180 and scaled up without smoothing.*

## What happens in the picture

- **Light** follows the sun's real height for your location: long blue winter nights, golden hours, light summer
  nights. The windows light up when it gets dark and go out at bedtime. The chimney smokes when it is cold.
- **Weather** comes from MET Norway's forecast (the data behind yr) every 30 minutes: rain, sleet, snow, fog,
  clouds and thunder, plus the temperature under the clock.
- **Seasons**: snow on the ground and a snowman in winter, green grass, sheep and a birch in leaf in summer,
  autumn colours, spring green.
- **Occasions**: a Christmas tree and lights from 1 December to Twelfth Night, Santa's sleigh before Christmas,
  fireworks on New Year's Eve with the two of them outside watching, pumpkins and bats in late October, the flag
  on 17 May and Christmas Day, a bonfire on dry summer evenings.
- **Rare surprises**: northern lights, a UFO with a taste for snowmen and sheep, a moose wandering past, shooting
  stars, a hot-air balloon, a plane blinking across the night sky.
- **The clock** drifts by a few pixels during the day, so nothing burns into an OLED.

## Install

You need `adb` on a computer, and network or USB debugging switched on in the TV's developer options.

1. **Download** `pixel-seasons-vX.Y.apk` from the [latest release](https://github.com/jonkristian/pixel-seasons/releases/latest).
2. **Install it and make it the screensaver.**
   ```
   adb connect <tv ip>
   adb install -r pixel-seasons-vX.Y.apk
   adb shell settings put secure screensaver_components io.github.pixelseasons/.SeasonsDream
   ```
   On Android TV you can pick *Pixel Seasons* under Settings → Device Preferences → Screen saver instead. Google
   TV and Fire TV only list their own screensavers there, so the `settings` line does it for them.
3. **Choose your place.** Open *Pixel Seasons* from the apps on the TV, search for your town and pick it, or type
   coordinates. Until you do, the weather is Oslo's.

   ![The settings screen](docs/settings.png)

   Or from the computer, in one line (`name` is optional):
   ```
   adb shell am start -n io.github.pixelseasons/.SettingsActivity --es lat 59.91 --es lon 10.75 --es name Oslo
   ```

To go back to the TV's own screensaver: `adb shell settings delete secure screensaver_components`, or choose
another one in Settings. Updates install over the old version with `adb install -r` and keep your place.

### Build it yourself

`./build.sh` builds inside Docker (nothing else to install) and runs the tests; with JDK 17 and the Android
SDK 34, `./gradlew assembleRelease` does the same. The APK lands in `app/build/outputs/apk/release/`. It is
signed with your own debug key, so it installs only where the release APK is not already installed (or after
`adb uninstall io.github.pixelseasons`). The built-in place can be changed in `local.properties`:
```
seasons.lat=59.91
seasons.lon=10.75
```

Releases are built by GitHub Actions (`.github/workflows/release.yml`) from a version tag.

## Look around

"Preview the scene" on the settings screen opens it full screen, and the remote moves through time:

| Button | Does |
|---|---|
| Up / Down | One hour later / earlier |
| Left / Right | Play the previous / next surprise |
| OK | Next weather (rain, snow, fog, thunder…), then back to yr's |
| Menu | The settings |
| Back | Leave |

Or from a computer:

```
adb shell am start -n io.github.pixelseasons/.SeasonsActivity \
  --es at 2026-12-24T21:00 --es weather heavysnow --ef temp -8 --es event SANTA
```

`weather` takes any yr symbol code (`clearsky_night`, `lightrain`, `fog`, `rainandthunder`…). `event` is one of
`SANTA`, `BATS`, `UFO`, `AURORA`, `MOOSE`, `SHOOTING_STAR`, `BALLOON`, `PLANE`.

## Privacy

Two things leave the TV: a forecast request to `api.met.no` every 30 minutes with your place's coordinates
(rounded to four decimals, as MET asks), and, only while you search on the settings screen, the words you type,
sent to Open-Meteo's geocoding service. Your place is stored on the TV and nowhere else. No accounts, no
analytics, no other permissions.

## How it is made

Plain Java with no libraries. Every frame is drawn into a 320×180 array of pixels: dithered sky gradients, the
landscape and the house in code, then a few hundred particles for the weather, at 20 frames a second. The sun's
position comes from the usual almanac formula (`Sun.java`); the calendar is `Occasion.java`; the scene is
`Scene.java`.

If your TV runs the [cleanyourtv](https://github.com/Gathin23/cleanyourtv) launcher, Pixel Seasons also shows up
as a card in its dock.

## Licence

MIT. Weather data from [MET Norway](https://api.met.no), under CC BY 4.0.
