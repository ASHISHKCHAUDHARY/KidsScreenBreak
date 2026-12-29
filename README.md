# KidsScreenBreak

KidsScreenBreak is a screen-break timer for Android TV. It runs on the TV itself. After a child has watched for the set time, the TV locks for a break. No phone approval is needed for that lock.

This project is free and open source. There are no ads.

## What it does

- Kids Mode: default watch limit 60 minutes, then a 45 minute eye break
- Only time with the screen on counts
- If the TV is off or on standby for a full break, the watch timer resets
- Parent Mode pauses the timers for the rest of that day
- Today's Report lists apps that were actually watched
- Optional phone alerts and messages through [ntfy](https://ntfy.sh)
- Parent to TV: a message stays on screen until OK is pressed
- Kid to parent: Message Parents, including from the lock screen. The message box clears after a message is sent
- After 5 wrong PIN attempts, PIN entry is paused for 5 minutes

Works on Android TV, Google TV, and similar boxes. It does not run on LG webOS or Samsung Tizen.

## Download

1. Open the **Releases** page of this repository.
2. Download `kidsscreenbreak.apk`.
3. Sideload it onto the TV.

Sideload steps and permission commands: [INSTALL_ADB.md](INSTALL_ADB.md)

Default parent PIN: `1234`. Change it in Settings after install.

## First setup on the TV

1. Install and open KidsScreenBreak.
2. Allow Overlay, Accessibility, and Usage Access.
3. Open Settings with the PIN and set watch time, break time, and active hours.
4. Change the PIN.
5. Optional: turn on Phone Alerts, generate a private ntfy topic, and subscribe to that same topic in the ntfy phone app. Do not share the topic.

Device Admin is not supported on every TV. On those sets, Accessibility is used to PIN-lock Settings, Package Installer, and Play Store.

## Phone messages

Install the ntfy app on the phone. Use the private topic shown in TV Settings.

- Phone to TV: type in the message field and send it to that topic. The TV shows it until OK. An empty ntfy post arrives as `triggered`, and the TV ignores that.
- TV to phone: Message Parents sends `Kid Reply`. Emergency sends `URGENT: Kid Reply`. Pick a preset, type a message, or use the microphone on the TV keyboard.

## Support

If this app helps your family, you can support the work on [GitHub Sponsors](https://github.com/sponsors/ASHISHKCHAUDHARY).

## Build from source

Needs JDK 17 and Android SDK 34.

```bash
./gradlew test
./gradlew assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy

The public source has no saved ntfy topic. Phone alerts stay off until a parent turns them on and creates a topic on that TV.
