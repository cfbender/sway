# Sway

Manual motion cues for forward-facing passengers on Android 8 or later. Start a ride, choose Sway under **Display over other apps**, allow it, and return. Allow notifications for a stop shortcut, or stop from Sway. Some apps and sensitive Android screens hide overlays. Never use while driving.

Hold the phone in front of you, top edge up or pointing forward. The phone needs gravity and linear acceleration sensors. A gyroscope, when present, suppresses cues during fast rotations. Gentle reduces sensitivity at the cost of more delay. Slow hand movements can still look like vehicle motion. No location, screen capture, or network access is used.

## Build a test APK

Install JDK 21, Android SDK platform 35 and build tools 35.0.0. Set `ANDROID_HOME` to the SDK directory and run `./build.sh` from this directory. It runs the synthetic motion tests, generates preview traces, builds `build/Sway.apk`, then verifies the signature. Keep `build/debug.jks` locally for compatible test updates. This debug key is unsuitable for distribution.

After building, serve `assets/` with a static HTTP server to try the controls and simulated sensor inputs in a browser. Only the Android app runs the overlay service. Test touch pass-through, rotation, stopping from the notification, and a passenger ride on hardware before relying on it.
