# PetalClock

A blue petal live wallpaper for Android with a big, soft, floating clock. It wakes from thin outlines every time you turn on the screen, and the petals blur on the home screen. Inspired by animated lock screen clocks such as HyperOS's. Not affiliated with Xiaomi, OPPO or Google.

**Download:** https://petalclock.houseli.site

Direct APK: https://github.com/Houssam-2021/PetalClock/releases/latest/download/petalclock.apk

- Android 12 (API 31) or newer, no root needed
- No ads, no account, no data collection

## Build

Open this folder in Android Studio (JDK 17+, Android SDK 36) or run:

    ./gradlew assembleDebug

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Notes

- Samsung's system Always On Display is not replaced; the wallpaper only draws while its surface is visible.
- The website lives in `docs/` and is deployed as a Cloudflare Worker with static assets (`npx wrangler deploy`).

## Fingerprint effect

A glow sits under the fingerprint icon on the lock screen and opens out across the screen on unlock. Four looks:
Bloom (five glowing petal outlines, the default), Standard (a plain white ring that suits any colours), Orbit (dots
chasing each other) and Rays (twinkling rays). It is drawn with plain canvas paths (`PetalBloomFx.kt`), works on every
supported Android version, can be moved, resized or switched off in the app, and `FINGERPRINT_FX` in
`app/build.gradle` turns it off entirely.

## Clock colours

The top row of digits is white and the bottom row dark blue by default. Both can be set to a preset or any custom colour
in the app. Outlines on the always-on screen stay light so they show on black.

## Lock screen clip

The lock screen plays a short petal clip as a seamless loop: 94 WebP frames at 24 fps in
`app/src/main/assets/lock/` (720x1280), decoded ahead on a background thread by `PetalVideo.kt`. On unlock the petals
slide off to the left, and the home screen shows only the clip's blue background. The website demo plays the same clip
(`docs/assets/petals-loop.mp4`).

## Artwork

The still petal artwork (the fallback if the clip cannot play) is generated in code by `art/generate_petals.py` (`python3 art/generate_petals.py 3
petals.png`, then save as `app/src/main/res/drawable-nodpi/petals.webp` and `docs/assets/petals.webp`).

## Releasing

Push a tag such as `v1.2` (or use *Run workflow* on the *Release APK* action). The workflow signs the APK with the
release key from the repository secrets, checks it matches the key that signed v1.0, and publishes `petalclock.apk`
as the latest release, which the website's download button serves.
