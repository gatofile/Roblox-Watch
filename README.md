# Roblox Watch

Roblox Watch is an Android app that monitors a Roblox player's presence and alerts you when Roblox reports that the player leaves a game.

## Version 1.2.1 — version label\n\nVersion 1.2.1 adds a version label at the bottom of the app screen so users can easily identify which version is installed. It also includes the account sign-in and monitoring improvements introduced in version 1.2.

Starting with version 1.2, Roblox requires authentication for the Presence API. Roblox Watch therefore asks each user to sign in to Roblox inside the app before monitoring.

### How sign-in works

1. Tap **Sign in with Roblox**.
2. The app opens Roblox's own website login page inside an embedded browser.
3. Sign in to the Roblox account you want to use for this installation.
4. Tap **I've signed in — connect account**. Roblox Watch verifies the session using Roblox's authenticated-user endpoint.
5. The app stores the session locally, encrypted with a key held by Android Keystore.

**Every installation has its own sign-in.** Your Roblox session is not shared with friends or other app users. The app does not send your password or session cookie to a Roblox Watch server; presence requests go directly from your phone to Roblox.

The app uses Roblox's Users and Presence web API endpoints with the signed-in session. Roblox may change these endpoints or their authentication requirements, so compatibility is not guaranteed indefinitely. This is a direct client integration, not an official Roblox-endorsed app or OAuth integration.

### Session security

- Treat your Roblox session as a password. Never send your `.ROBLOSECURITY` cookie to anyone, including the app developer.
- Only sign in through the Roblox login page shown inside the app.
- Session data is encrypted locally with Android Keystore; it is not uploaded to a shared server.
- Tap **Sign out** to stop monitoring and clear the saved app session and Roblox WebView cookies.
- If Roblox expires or rejects the session, sign in again.
- Only install APKs from a source you trust.

## Setup and monitoring

1. Install Roblox Watch and open it.
2. Tap **Sign in with Roblox** and connect your own Roblox account.
3. Keep the username field set to the player you want to monitor. It is pre-filled with the signed-in account; you can change it to another username if you want to monitor someone else.
4. Allow notifications and start monitoring.
5. In Roblox privacy settings, make sure **Online Status** and **Show current experience** allow the relevant audience to see your presence. If a player hides their status, Roblox may not return an in-game state.
6. For reliable screen-off monitoring, set Roblox Watch battery use to **Unrestricted** / **Don't optimize** in Android settings.
7. Set the phone's **Alarm volume** to an audible level. Test sound and vibration with the phone locked, and allow alarms in Do Not Disturb if you use it.

Roblox Watch polls approximately once per minute. Your phone needs an internet connection. Roblox can take time to update presence, and Android battery restrictions or network interruptions can delay alerts. No app can guarantee instant detection or uninterrupted overnight monitoring on every phone.

## Build from source

- Android Studio or Gradle 8.9
- JDK 17
- Android SDK Platform 35 and Build Tools 35.0.0

From the repository root:

```bash
gradle --no-daemon :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug builds use a debug signing key and cannot update an installation signed with the original release key.

## Releases

Published releases are attached to the GitHub Releases page. Install the signed `Roblox-Watch.apk` asset. Keep the existing app installed when updating so Android can apply the update in place. If Android reports a signature mismatch, uninstalling first may remove local settings and the saved session.

The release pipeline signs APKs with the project's original release certificate. Never commit signing keys, passwords, session cookies, or other credentials to the repository.
