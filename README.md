# VR Screen

Shows apps from your phone, running on a virtual display, side by side (left eye / right eye) with lens
correction, for a Cardboard-style headset. Built for a Galaxy S5 on LineageOS 18.1 (Android 11).

This code has NOT been compiled or run on a device by its author. Expect to fix small things.

## Build (Android Studio, on a PC)
1. File > Open > select this `VrScreen` folder. Let it sync (it downloads Gradle and the Android SDK 34).
2. Build > Build Bundle(s) / APK(s) > Build APK(s). The file is `app/build/outputs/apk/debug/app-debug.apk`.
3. Copy it to the phone (e.g. through Google Drive) and open it from the Drive app to install.

Alternative: push this folder to a GitHub repository; the Actions workflow builds the APK and attaches it
as a downloadable artifact.

## Set up on the phone
1. Open VR Screen. Tap "Turn on the input service" and enable VR Screen in Accessibility.
2. Settings > System > Developer options > "Force activities to be resizable" ON, then reboot.
   Without this many apps refuse to open on the virtual display.
3. Adjust the three sliders if you like, tap "Enter VR", put the phone in the headset.

## Controls inside VR
- Phone screen = trackpad: drag = move cursor, tap = click, hold = long press, two-finger drag = scroll.
- Bluetooth mouse: left click / drag / wheel; right click = Back; middle click = app list.
- Bluetooth keyboard: types into the focused text field; Esc = Back; F1 = app list; PgUp/PgDn scroll.
- Volume keys: screen bigger / smaller.
- Phone Back button: leave VR.

## Known limits
- You see apps you open from the in-VR list, not your real home screen, notifications or status bar.
- Some apps refuse a secondary display (banking apps, some games, apps that block it).
- The phone's on-screen keyboard does not appear inside VR. Typing needs a Bluetooth/USB keyboard.
- Sound plays from the phone as usual.
- "Back" for apps on the virtual display uses Accessibility's Back action, which may act on the wrong
  display on some builds. If it does nothing, close the app and pick another from the list (F1 / middle click).
- Head tracking is not included (not needed for this design).
