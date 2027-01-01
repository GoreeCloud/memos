# GoreeCloud Memos

Internal document revision: rev.1 | External document version: not assigned (existing unnumbered edition) | Last edited: 2027-01-01T11:25:41+00:00

**Capture everything. Remember effortlessly.**

Private quick notes on a masonry board. Memos keeps thoughts, checklists and links in your browser, without an account and without sending anything anywhere.

> **Status:** version 0.1.0, development. Nothing has been released or deployed. The [screens are approved](docs/design/README.md). So is the icon, in four versions.

![The Memos board on a computer, with memos of different heights in four columns](docs/design/approved/computer-light.png)

## What it does

- **A board that stays put.** Memos of any height pack into two to eight columns, with two on a phone. Ticking an item or changing a color never moves a memo to another column.
- **Works without a connection.** After the first visit the board opens offline. A new version waits until you ask for it.
- **Quick capture.** Press `C`, or paste onto the board. Unfinished writing is kept as a draft if the tab closes.
- **Formatting and checklists.** Markdown for headings, lists, quotes, code, links, bold, italic and strikethrough. Text turns into a checklist and back.
- **Finding things.** Search with highlighted matches, labels, pins, colors, archive and trash. Find inside a memo with a count, and a memo opened from a search shows the words at once.
- **Labels that stay tidy.** Rename a label, merge two or remove one, on every memo at once and with a way back.
- **Yours to take along.** Export a selection, a label or everything as Markdown files or as one web page that also prints well.
- **Links between memos.** Type `[[` and pick a memo by name. A new title never breaks a link. Each memo lists the memos that point back to it and those that share labels.
- **Version history.** Every saved change can be restored.
- **Many at once.** Label, color, pin, archive, export or delete up to 200 memos together.
- **A short start.** Three setup steps, then four tips that point at the real controls and leave once you have used them.
- **Numbers only if you want them.** Optional analytics show which features you use and how quick the app is. They are off by default, never contain text and never leave the browser.
- **Your data stays yours.** Encrypted or readable backups, and import from Google Keep.

The full list, with evidence and limits, is in [implemented features](docs/IMPLEMENTED%20FEATURES.md).

## What it does not do yet

There is no sync, server, sharing, attachments, reminders, AI or desktop app. An [Android app](android/README.md) is in development and not released. Memos in the browser are not encrypted, and clearing browser data removes them. Keep a backup. See [planned features](docs/PLANNED%20FEATURES.md) and the [roadmap](docs/ROADMAP.md).

## Run it

You need Node.js 24 or later.

```sh
npm ci --ignore-scripts
npm run build
npx vite preview
```

`npx vite` starts a development server instead.

| Check | Command |
| --- | --- |
| Unit and storage tests | `npm test` |
| Types | `npm run check` |
| Browser and accessibility tests, after a build, with Chrome installed | `npm run e2e` |
| The same in Firefox or WebKit, after `npx playwright-core install firefox webkit` | `MEMOS_BROWSER=firefox npm run e2e` |
| Speed with 50,000 made-up memos, after a build | `node e2e/speed.mjs` |

Offline opening needs HTTPS, or `localhost`, and a built app. The development server leaves it off.

Set `CHROME_PATH` to use another Chromium, and `MEMOS_SHOTS` to a folder to keep screenshots.

## How it is built

React and TypeScript on [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui), with IndexedDB for storage. [Architecture](ARCHITECTURE.md) explains the parts, and [security](SECURITY.md) the limits.

- `core/` holds the rules: memos, masonry, Markdown, links, drafts, backups and imports. It has no interface code.
- `apps/web/` holds the web app, with the service worker that keeps it available offline.
- `android/` holds the native Android app, which follows the same rules and reads the same backup files.
- `scripts/` holds the build step that lists and hashes the files for it.
- `e2e/` holds the browser tests.

## License and credits

[Apache-2.0](LICENSE). Memos uses React (MIT) and GoreeCloud UI (MIT). Google Keep, Use Memos, NotallyX and Pinterest inspired features and layout. No code or artwork from them is included, and Memos is not connected with them. The review of possible imports is in [IMPORTS](IMPORTS.md).

## Account-free demonstration (development)

The separate [demo](demo/README.md) is built with `npm run build:demo` into `dist-demo/`. It reuses the memo domain model, masonry board and app tokens with fictional, ephemeral state. No production store, Identity account, network API or analytics is used. The preview installs its own hash-pinned offline copy only on a dedicated loopback-root origin. Do not mix its files with the normal app build or host it publicly until the separate origin, security, accessibility and PWA acceptance gates are met.
