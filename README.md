# Akas Bashi: Android phone app

Akas Bashi turns an Amazfit watch into a remote viewfinder and shutter for a
Pixel's Google Camera. You see what the camera sees on your wrist, and you
take the photo from the watch. It is useful for group photos, shots from a
tripod, or any time the phone is out of reach.

The project has two parts that work together:

| Part | Repository | What it does |
| --- | --- | --- |
| Phone app (this repository) | [sbabashahi/akasBashiAndroid](https://github.com/sbabashahi/akasBashiAndroid) | Captures Google Camera's viewfinder and presses its shutter |
| Watch app | [sbabashahi/akasBashiWatch](https://github.com/sbabashahi/akasBashiWatch) | Shows the live preview and the shutter button on the watch |

Both are personal, sideloaded apps. They are not published in any store.

## How it works

```
Google Camera on screen -> Akas Bashi phone app -> http://127.0.0.1:8765
  -> watch app's Side Service (inside the Zepp app) -> Bluetooth -> watch
```

- The photo is taken by Google Camera itself, so you get its full quality
  and processing.
- An accessibility service, limited to Google Camera, takes screenshots of
  the viewfinder about 3 times a second and presses the shutter when the
  watch asks.
- Each frame is cropped, turned upright for how the phone is held (144 × 192
  in portrait, 192 × 144 in landscape), shrunk by averaging so every screen
  pixel counts, lightly sharpened, and encoded in the watch's own image
  format, so the watch can show it without conversion.
- A small HTTP server serves the frames. It listens on 127.0.0.1 only and
  needs a shared token, so other devices and apps cannot use it.
- Frames stay in memory on the phone. Nothing is sent to the internet.

The frame size favours detail over smoothness: the preview runs at about
1.4 frames per second, set by the Bluetooth link to the watch. Smaller
frames (96 × 128) reach about 2.7 frames per second but look much softer.

## Requirements

- A Google Pixel with Google Camera (developed on a Pixel 9 Pro XL, Android
  17, Google Camera 11.3). Other phones or camera apps will not work: the
  app looks for Google Camera's own viewfinder and shutter.
- An Amazfit Active Max paired with the Zepp app on the same phone.
- A computer with [Android Studio](https://developer.android.com/studio) (or
  a JDK 17+ and the Android SDK) to build the app.

## Install the phone app

1. **Get the code.**

   ```sh
   git clone https://github.com/sbabashahi/akasBashiAndroid.git
   cd akasBashiAndroid
   ```

2. **Create the shared token.** The phone app and the watch app use the same
   secret token. Make one and store it in `secrets.properties` in the project
   folder. This file is git-ignored; never commit it.

   ```sh
   echo "akasBashiToken=$(openssl rand -hex 32)" > secrets.properties
   ```

   Keep this value: the watch app needs it too.

3. **Point the build at your Android SDK.** Android Studio does this when you
   open the project. From the command line, create `local.properties` with
   the SDK path, for example:

   ```sh
   echo "sdk.dir=$HOME/Android/Sdk" > local.properties
   ```

4. **Turn on USB debugging on the phone.** Open Settings → About phone and tap
   Build number 7 times. Then open Settings → System → Developer options, turn
   on USB debugging, and connect the phone to the computer with a cable.

5. **Build and install.**

   ```sh
   ./gradlew installDebug
   ```

   Or open the project in Android Studio and press Run. To install the APK
   from a file instead, build it with `./gradlew assembleDebug`; it is
   written to `app/build/outputs/apk/debug/app-debug.apk`.

6. **Turn on camera access.** Open Akas Bashi on the phone and tap **Open
   Accessibility settings**. Turn on **Akas Bashi camera access**.

   If Android says the setting is restricted (this happens when the APK was
   installed from a file), open Settings → Apps → Akas Bashi, tap the ⋮ menu,
   choose **Allow restricted settings**, and try again.

7. **Check the server starts.** Open Google Camera: the server starts by
   itself and a notification shows while it runs. Leave the camera and the
   server stops 5 seconds later.

Then install the [watch app](https://github.com/sbabashahi/akasBashiWatch).

## Use it

1. Open Google Camera in Photo mode and leave it on screen. This also starts
   the server; leaving the camera stops it after 5 seconds. The app stays
   idle in the background in between, because Android keeps its camera
   access service running to notice the camera opening.
2. Open Akas Bashi on the watch. The live preview appears within a few
   seconds and follows the phone between portrait and landscape.
3. Press the round white button on the watch to take a photo.

If the watch shows a message instead of the preview, it tells you what to do
on the phone: open the camera, unlock the phone, or turn on camera access.

## HTTP API (version 1)

Every request needs the header `X-AkasBashi-Token`; a wrong or missing token
returns 401.

| Call | Returns |
| --- | --- |
| `GET /v1/status` | `{"api":1,"state":"<state>","frameSeq":123}`; state is `ready`, `streaming`, `camera_not_open`, `phone_locked` or `service_off` |
| `GET /v1/frame.tga` | Newest frame in the watch image format, or 204 if there is none |
| `GET /v1/frame.png` | Newest frame as PNG, or 204 |
| `POST /v1/capture` with `{"requestId":"<id>","timerSec":0}` | 202 and `{"state":"done"}` once the shutter is pressed; a repeated `requestId` never takes a second photo |
| `GET /v1/capture/<requestId>` | State of an earlier capture |

Asking for frames starts the screenshots; they stop after 60 seconds without
a request.

## Not done yet

- Waiting for Google Camera to save the photo, and showing it on the watch.
- The 3 s and 10 s self-timer.
- A calibration fallback when Google Camera's layout changes.

## Development

Run the unit tests with:

```sh
./gradlew testDebugUnitTest
```

## License

[MIT](LICENSE)
