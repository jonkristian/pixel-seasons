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

You need a computer with `adb` and Docker (or JDK 17 and the Android SDK 34), and ADB debugging switched on in
the TV's developer options.

1. **Your location.** Put it in `local.properties` in this folder (it is never committed). Two decimals,
   about a kilometre, is plenty. Without it you get Oslo.
   ```
   seasons.lat=59.91
   seasons.lon=10.75
   ```
2. **Build.** `./build.sh` builds inside Docker and runs the tests; with a local SDK, `./gradlew assembleRelease`.
   The APK is `app/build/outputs/apk/release/app-release.apk`, about 30 KB.
3. **Install and choose it as the screensaver.**
   ```
   adb connect <tv ip>
   adb install -r app/build/outputs/apk/release/app-release.apk
   adb shell settings put secure screensaver_components io.github.pixelseasons/.SeasonsDream
   ```
   On Android TV you can pick *Pixel Seasons* under Settings → Device Preferences → Screen saver instead. Google
   TV and Fire TV only show their own screensavers there, which is why the `settings` line is given.

   To go back: `adb shell settings delete secure screensaver_components`, or choose another screensaver in
   Settings.

## Look around

Open the *Pixel Seasons* app on the TV. The remote moves through time:

| Button | Does |
|---|---|
| Up / Down | One hour later / earlier |
| Left / Right | Play the previous / next surprise |
| OK | Next weather (rain, snow, fog, thunder…), then back to yr's |
| Back | Leave |

Or from a computer:

```
adb shell am start -n io.github.pixelseasons/.SeasonsActivity \
  --es at 2026-12-24T21:00 --es weather heavysnow --ef temp -8 --es event SANTA
```

`weather` takes any yr symbol code (`clearsky_night`, `lightrain`, `fog`, `rainandthunder`…). `event` is one of
`SANTA`, `BATS`, `UFO`, `AURORA`, `MOOSE`, `SHOOTING_STAR`, `BALLOON`, `PLANE`.

## Privacy

The only thing that leaves the TV is one forecast request to `api.met.no` every 30 minutes, with the coordinates
you built it with. No accounts, no analytics, no other permissions.

## How it is made

Plain Java with no libraries. Every frame is drawn into a 320×180 array of pixels: dithered sky gradients, the
landscape and the house in code, then a few hundred particles for the weather, at 20 frames a second. The sun's
position comes from the usual almanac formula (`Sun.java`); the calendar is `Occasion.java`; the scene is
`Scene.java`.

If your TV runs the [cleanyourtv](https://github.com/Gathin23/cleanyourtv) launcher, Pixel Seasons also shows up
as a card in its dock.

## Licence

MIT. Weather data from [MET Norway](https://api.met.no), under CC BY 4.0.
