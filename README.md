# Sway

The car turns right. The dots drift left. You keep reading.

![White dots drift along both edges through a right turn and a sweeping left turn in Sway’s simulated ride.](docs/turns.gif)

Sway adds motion cues to the edges of whatever you're looking at on Android. Tap **Preview motion** to try those turns from your couch. Stick around for the acceleration and watch more dots join in. After a little nudge, the dots glide back into line. After a hard stop, they fade out in place and two steady rows fade back in.

## On your next ride

**Passengers only. Never use Sway while driving.** Face forward and hold your phone in front of you, with the top edge up or pointing forward.

1. Tap **Start ride**. In Android's **Display over other apps** settings, allow Sway, then head back.
2. Allow notifications so you can hide the dots or stop the ride without leaving your app.
3. Open something to read. If the dots follow every little tilt of your hand, slide **Motion sensitivity** toward **More filtering**. Missing gentle turns? Slide it the other way. That lets smaller movements through without speeding up the dots.

If an app stops responding to taps, pull down the notification shade and tap **Hide dots**. Some apps block taps whenever another app draws over them, even just at the edges. Tap **Show dots** when you're done.

## Dark mode at night, white pages by day

Try **Snow** on a dark background or **Ink** on a light one. You can adjust the size and opacity, too.

To switch between black and white as you scroll, tap **Live contrast** during a ride. Android will ask to share your full screen. Sway checks the brightness around each dot on your phone. It never saves or sends frames, and it needs no internet or location access. Protected content can appear blank to Sway.

Tap **Stop sharing**, hide the dots or end the ride to stop capture. Automatic rides never start screen sharing.

## Let the car start the ride

Tap **Choose car**, allow **Nearby devices** if asked, and pick a paired Bluetooth device. Next time your phone connects, the dots appear. Disconnect and they go away. If you started the ride yourself, you stop it yourself.

Pick a car you ride in as a passenger. Sway only knows whether Bluetooth is connected. It can't tell who's driving. Android's background restrictions can also prevent an automatic start.

## Build a test APK

You'll need Android 8 or newer and a phone with gravity and linear acceleration sensors. If the phone has a gyroscope, Sway also uses it to filter out quick rotations.

Open the project in Android Studio or install JDK 21, Android SDK Platform 35 and Build Tools 35.0.0. For the command line, set `ANDROID_HOME` to your SDK directory and run:

```sh
./gradlew :core:test :app:assembleDebug
```

Grab `app/build/outputs/apk/debug/app-debug.apk`. Gradle signs it with your local Android debug key. If you built an earlier version with `build.sh`, keep a copy of `build/debug.jks` outside the build directory. Android needs the same signing key to install an update over an existing app.

## Try it in a browser

```sh
./gradlew :app:preview
python3 -m http.server --bind 127.0.0.1 --directory app/build/preview
```

Open the address Python prints and click **Simulate ride**. Gradle generates the preview using the same Kotlin motion filter as the app. You'll need a real phone to check taps in other apps, rotation, notification controls and how the dots feel on a ride.
