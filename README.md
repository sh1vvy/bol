# Tarang

A radio station that listens back. Hold the button, say what you feel like hearing in your own language, and a host
answers you on air, picks the songs and introduces them.

Built for the Sarvam Year-End Hackathon (Beta Testers track), December 2026. Early work: see "Where it stands".

## How it uses Sarvam

| Moment | Model |
|---|---|
| You call in | Saaras v4 hears any of its languages, code-mixed speech included, and says which one it was |
| Programming the station | Sarvam-105B reads the call, the hour and what has played, answers the listener, says what to search for, then programmes the show from songs YouTube Music really has |
| The host | Bulbul v4 Flash in Hindi and English, Bulbul v3 in nine more Indian languages |

Credits are spent carefully: two short written answers cover about eight songs, a line is voiced only when its song is about to
play, every voiced line is kept on the phone, and the app stops at ₹100 a day of estimated spend.

## Setup

Needs JDK 17 and the Android SDK (platform 36).

1. Create an API key on Sarvam's dashboard.
2. Put it in `local.properties` as `SARVAM_API_KEY=...`, or leave it out and enter it when the app opens. Only debug
   builds read that file, and it is never committed. Don't share a debug APK built with your key.
3. `./gradlew :app:installDebug`

Tests: `./gradlew test`. With `LIVE=1`, the YouTube test also looks up and resolves a real song.

## Layout

- `sarvam/`: the Sarvam client and its spending limit
- `youtube/`: song search and audio streams from YouTube Music, through NewPipeExtractor
- `radio/`: turns a request into a show
- `app/`: the Android app

## Where it stands

The first slice works on a phone: type a request, get a station, hear the host open it. Calling in by voice is written but
not yet tested.

## What came before

The idea, and lessons about radio hosts, playback and design, come from Daylight, the author's own private music app.
This repo was put together during the hackathon, with help from Claude. The YouTube Music adapter and the build setup
are adapted from Daylight, and the two fonts were copied over; the Sarvam client, the station and the screens are new.

Tarang is not affiliated with YouTube or Google.

## Licence

GPL-3.0, as NewPipeExtractor requires. Figtree and Bricolage Grotesque are under the SIL Open Font License; their
notices are in `app/src/main/assets/credits`.
