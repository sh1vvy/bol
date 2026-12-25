# Farmaish

Send someone a song, the way radio used to. Pick a song and say what you feel, and a voice performs your dedication in their
language. Then the full song plays, untouched.

A "farmaish" is a request, as in the songs people once asked radio stations to play for someone they loved. It's a working
title. Built for the Sarvam Year-End Hackathon (Beta Testers track), December 2026.

## Where it stands

Early work. The hackathon began with a different idea, a talking radio station, and this repo still holds that first slice.

- Works on a phone: type what you feel like hearing, and the app answers aloud, finds real songs and plays them.
- Next: writing and voicing a dedication, a link anyone can open without the app, and songs sent to you. None is built yet.
- A recorded voice request has worked. Live speech is waiting on a working microphone.

The code still uses the project's first working name in its package names.

## How it uses Sarvam

| Moment | Model | |
|---|---|---|
| You say it instead of typing | Saaras v4 turns speech into text and says which language it was | Built |
| Finding the music | Sarvam-105B works out what to search for, then picks only from songs YouTube Music really has | Built |
| Writing the dedication | Sarvam-105B turns a messy note into a short dedication in the listener's language | Planned |
| Performing it | Bulbul speaks once, before the song and never over it. The app already speaks with v4 Flash and v3 | Planned |

Every Sarvam call goes through a spending limit, and the app stops at an estimated ₹100 a day.

## Setup

Needs JDK 17 and the Android SDK (platform 36).

1. Create an API key on Sarvam's dashboard.
2. Put it in `local.properties` as `SARVAM_API_KEY=...`, or leave it out and enter it when the app opens. Only debug
   builds read that file, and it is never committed. Don't share a debug APK built with your key.
3. `./gradlew :app:installDebug`

Tests: `./gradlew test`. With `LIVE=1`, the YouTube test also looks up and resolves a real song.

## Layout

- `sarvam/`: the Sarvam client and its spending limit
- `youtube/`: song search and audio streams, through NewPipeExtractor
- `radio/`: turns a request into a set of songs
- `app/`: the Android app

## What came before

Lessons about playback and design come from Daylight, the author's own private music app. This repo was put together during
the hackathon, with help from Claude. The YouTube Music search adapter and the build setup are adapted from Daylight, and
the two fonts were copied over; the Sarvam client and the screens are new.

Farmaish is not affiliated with YouTube or Google.

## Licence

GPL-3.0, as NewPipeExtractor requires. Figtree and Bricolage Grotesque are under the SIL Open Font License; their notices
are in `app/src/main/assets/credits`.
