# Memos for Android

A native app in Kotlin and Jetpack Compose. **In development.** Not released.

| Works | Follows |
| --- | --- |
| Dashboard with a search, filters, and what is still to do | The same memos on all devices |
| Board with its own tools, pins, twenty colors and one of your own, labels in color, archive, trash, undo, several memos at once | |
| Words from a photo, read on the phone | |
| Editor with live formatting, checklists, links by name, find, earlier versions, drafts | |
| Search, light and dark, backup and restore, also encrypted | |
| Three widgets: quick capture, checklist and board | |
| A small sheet for writing above the home screen, also from a shortcut or the quick settings | |
| Sharing text and pages into Memos from other apps | |
| Two movements of its own, still when the phone removes animations | |
| Setup in four steps and four tips | |
| Analytics on the phone, off until somebody turns it on | |

A widget shows no memo until somebody chooses which. Nothing that another app shares is saved before a tap on Save.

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
- `data/` keeps memos in one SQLite file the choices from Settings, and the numbers of Analytics beside them, never among the memos.
- `widget/` draws the three widgets out of plain layouts, because the home screen shows them. `QuickActivity` is the small sheet above other apps.
- `ui/` draws the [approved drawings](../docs/design/approved/android/README.md) on GoreeCloud UI 1.3.0.

Both apps read each other's backup files. `app/src/test/resources/web-backup.json` was written by the web app and is read here. `phone-backup.json` is written here, byte for byte, and read by `core/android-backup.test.ts`.
