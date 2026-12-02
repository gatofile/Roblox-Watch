# Roblox Watch

Roblox Watch is an Android app that checks your Roblox account every minute.
Once it sees you in a game, it posts a notification and loops an alarm and
vibration if Roblox reports that you left the game. The notification shows
the last check time. Tap **Stop alarm** to silence it and continue monitoring.

## Setup

1. Enter your Roblox account username, allow notifications, and start monitoring.
2. In Roblox, set **Online Status** and **Show current experience** to **Everyone**.
3. Set the app's battery use to **Unrestricted** or **Don't optimize** for
   screen-off checks.
4. Raise the Android **Alarm volume** and test sound and vibration with the
   phone locked. Allow alarms in Do Not Disturb if you use it.

The phone needs internet access to check Roblox presence. The app needs only
the username. Roblox may take time to report a disconnect.

## Build

Open the repository folder in Android Studio and use JDK 17 and Android SDK
35. If building from a terminal, install Gradle 8.9 and run
`gradle :app:assembleDebug` from the repository root.
The debug build uses Android's debug signing key. Updating an existing
installation requires an APK signed with the same key as that installation.

## Sign a GitHub release

Increase `versionCode` and update `versionName` in `app/build.gradle`.
Build the unsigned release with `gradle :app:assembleRelease`. Create a
draft GitHub release with a matching tag such as `v1.2`, and upload the
build as `Roblox-Watch-unsigned.apk`.

Run **Sign Roblox Watch release** from GitHub Actions on `main` and enter
the draft tag. The workflow uses the original Roblox Watch signing key in
GitHub Actions secrets and attaches `Roblox-Watch.apk`. Publish the draft
after checking the signed asset. Run the workflow with the tag blank to
verify the saved key against the original release certificate.
