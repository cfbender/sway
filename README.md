# Sway

Motion cues for forward-facing passengers on Android 8 or later. Start a ride, choose Sway under **Display over other apps**, allow it, and return. Never use while driving.

Allow notifications to hide, show or stop the dots from the notification shade. Sway uses two narrow edge windows. Some apps reject touches even when an overlay only covers part of the screen. Use **Hide dots** before interacting with those apps and **Show dots** afterward.

For optional automatic rides, tap **Choose car**, grant Nearby devices access if asked, and choose a paired Bluetooth device. From the next connection, Sway starts when that device connects and stops on disconnect. Manual rides stay manual. This detects a connection, not movement or who is driving. Only enable it for cars where you ride as a passenger. Background restrictions may prevent automatic starts.

Hold the phone in front of you, top edge up or pointing forward. The phone needs gravity and linear acceleration sensors. A gyroscope, when present, suppresses cues during fast rotations. Slow hand movements can still look like vehicle motion. The sensitivity slider preserves the previous Gentle, Balanced and Strong settings at 0%, 50% and 100%. Lower settings add smoothing and delay.

Above 100%, Boost picks up smaller changes in motion and moves the dots faster. At 200%, the speed limit doubles while smoothing stays at the Strong setting. Start at 150% and adjust down if hand movements show up.

Choose a dot color, size and opacity. During turns and speed changes the whole pattern moves, fading at the edges. The preview uses synthetic motion, starting with a short right turn, a long left turn and acceleration.

**Live contrast is optional.** After starting a ride, tap **Live contrast** and approve Android's full-screen sharing prompt. Sway samples brightness around each dot from reduced-resolution screen frames and switches between black and white. Frames are processed locally, never saved or transmitted. Protected surfaces may appear blank. Tap **Stop sharing**, hide the dots or end the ride to stop capture. Automatic rides never enable sharing. Sway needs no location or network access.

## Build a test APK

Install JDK 21, Android SDK platform 35 and build tools 35.0.0. Set `ANDROID_HOME` to the SDK directory and run `./build.sh` from this directory. It runs the synthetic motion tests, generates preview traces, builds `build/Sway.apk`, then verifies the signature. Keep `build/debug.jks` locally for compatible test updates. This debug key is unsuitable for distribution.

After building, serve `assets/` with a static HTTP server to try the controls and simulated sensor inputs in a browser. Only the Android app runs the overlay service. Test touch pass-through, rotation, stopping from the notification, and a passenger ride on hardware before relying on it.
