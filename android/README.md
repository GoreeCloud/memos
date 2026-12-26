# Memos for Android

A native app in Kotlin and Jetpack Compose. **In development.** Nothing is signed or released.

| Works | Follows |
| --- | --- |
| Board, pins, colors, labels, archive, trash, undo, several memos at once | Widgets: quick capture, checklist and board |
| Editor with live formatting, checklists, links by name, find, earlier versions, drafts | Sharing into Memos from other apps |
| Search, light and dark, backup and restore, also encrypted | Setup and tips |

It asks for no permission, not even for the internet. The name under its icon is Memos.

## Build and test

You need JDK 17 or later, Gradle 9.4.1 and the Android SDK 37.1.

```sh
gradle -p android :app:assembleDebug        # the app
gradle -p android :app:testDebugUnitTest    # rules, backup files and the editor
gradle -p android :app:lintDebug
bash android/ci/device-tests.sh             # on a running emulator, never on a real phone
```

## How it is built

- `core/` holds the same rules as `core/` of the web app, without Android in it.
- `data/` keeps memos in one SQLite file and the choices from Settings.
- `ui/` draws the [approved drawings](../docs/design/approved/android/README.md) on GoreeCloud UI 1.3.0.

Both apps read each other's backup files. `app/src/test/resources/web-backup.json` was written by the web app and is read here. `phone-backup.json` is written here, byte for byte, and read by `core/android-backup.test.ts`.
