# Bol

A music player that tells you what the song is saying. Tap a line you don't understand and the music dips while a voice
tells you what it means, in your language, with the feeling of that line.

"Bol" means both "lyrics" and "speak". Built for the Sarvam Year-End Hackathon (Beta Testers track), December 2026.

## Where it stands

Early work. The hackathon began with a different idea, a talking radio station, and this repo still holds that first slice.

- Works on a phone: type what you feel like hearing, and the app answers aloud, finds real songs and plays them.
- Next: lyrics that move with the song, and spoken meanings for each line. Neither is built yet.
- A recorded voice request has worked. Live calls are waiting on a working microphone.

The code still uses the project's first working name in its package names.

## How it uses Sarvam

| Moment | Model | |
|---|---|---|
| You ask for a song | Saaras v4 turns speech into text and says which language it was | Built |
| Finding the music | Sarvam-105B works out what to search for, then picks only from songs YouTube Music really has | Built |
| The voice | Bulbul v4 Flash in Hindi and English, Bulbul v3 in nine more Indian languages | Built |
| What a line means | Sarvam-105B explains the line, and Bulbul says it with its feeling | Planned |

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

Bol is not affiliated with YouTube or Google.

## Licence

GPL-3.0, as NewPipeExtractor requires. Figtree and Bricolage Grotesque are under the SIL Open Font License; their notices
are in `app/src/main/assets/credits`.
