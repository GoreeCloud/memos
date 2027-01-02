# Architecture

Internal revision rev.2 · External edition unassigned · Last edited 2027-01-02T08:48:27+00:00

## Now

The app runs entirely in the browser. There is no server.

| Part | Responsibility |
| --- | --- |
| `core/model.ts` | What a memo is, its limits, and how a change creates the next revision |
| `core/masonry.ts` | Column count, tile placement and which tiles are near the screen |
| `core/markdown.ts` | Reads memo text into plain data, never HTML |
| `core/checklist.ts`, `core/preferences.ts` | Checklist conversion and validated settings |
| `core/keep-import.ts` | Google Keep files into memos |
| `core/links.ts`, `core/bulk.ts`, `core/board.ts`, `core/capture.ts` | Links, group changes, pinned groups and drafts |
| `core/recovery*.ts`, `core/partition.ts`, `core/encrypted-*.ts` | Backup formats |
| `apps/web/store.ts` | The only code that writes to IndexedDB |
| `apps/web/service-worker.js`, `scripts/offline.js` | The copy of the app that opens offline |
| `public/reader/`, `apps/web/photo-reader.ts` | Reads the words in a photo. The Android app uses the same engine and the same `reader.js` |
| `apps/web/offline.ts` | Tells the interface about that copy and about new versions |
| `apps/web/*.tsx` | Interface |

## Decisions

**Masonry is calculated, not left to CSS.** CSS columns read top to bottom and move memos between columns when a height changes. `placeTiles` puts each memo in the shortest column in reading order, then remembers that column while the list and the width stay the same. Tiles are positioned with transforms, and only those near the screen are drawn. New tiles are measured before the browser paints. If someone jumps far down a long board, heights above are estimates until they are seen, so the scroll position can shift a little.

**The first screen does not wait for the whole board.** Reading 50,000 memos takes the browser seconds. So the ids of the first 120 memos on the board are kept in local storage, and one with a label, since labels take up space on a phone. Opening reads those memos and what they link to, shows them, and then reads everything in parts of 2,000 within one transaction. The ids are only a hint: missing, damaged or old ones mean the usual way of opening. Whatever is saved in the meantime is applied to the finished read.

**Only rewriting a memo changes its date.** Pins, colors, labels, ticks and filing create a new revision but keep the date. Otherwise ticking an item would send the memo to the top of the board.

**Every write is one transaction with a revision check.** A memo and its history row are saved together. A change based on an old revision is refused, and the editor offers to save the text as a new memo. Changes in one tab run one after another.

**Memo text stays data.** The Markdown reader returns a small tree and React draws it as text. Glyphs are the only markup inserted directly, and they are constants.

**Offline means a complete, checked copy.** The build lists every file with its SHA-256 hash. The service worker fetches them all and keeps them only if every hash matches. If one file is missing or different, the update is dropped and the version in use carries on. The worker answers only for those files, and it never sees a memo. The part that reads photos is large and not everybody needs it. It is kept with the same check the first time it is used, and stays through new versions until it changes itself.

**A new version waits.** It starts when the person presses Reload. Other open tabs keep running with whatever is being written in them, and say that they can be reloaded. Going back to an earlier version works the same way as going forward. A host must deliver the files unchanged, because an altered page does not match its hash and then offline opening stays off.

**Discrete memos on an open canvas.** Each tile is one memo that can be opened, moved and filed. That is the documented reason for separate surfaces under the content-first design rule. Navigation and settings do not use cards.

## Storage

IndexedDB database `goreecloud-memos-development`, version 4 stores `memos` by `id`, `history` by `id` and `revision`, `drafts` by `id` and `labelLooks` by name. The upgrade adds a store without rewriting notes. Older builds that explicitly open version 3 cannot reopen an upgraded database. Back up before upgrading. To go back, verify a full export and restore it in a separate clean profile. Keep the upgraded profile because older builds omit label appearances. Preferences are one validated entry in local storage.

Analytics are kept apart from the memos, so no backup can carry them: one entry in local storage for the consent, and one per day with totals. The consent is read again for every number, so a no in one tab stops all of them. Fields that are not known are dropped when a day is read. `core/analytics.ts` holds the rules.

## Later

A self-hosted service with its own versioned API, PostgreSQL, and sign-in through GoreeCloud Identity. The device copy stays complete, and the network only carries changes.

The rules for keeping devices the same are written and tested in `core/merge.ts` and `core/sync.ts`, and explained in [SYNC](docs/SYNC.md). No app uses them yet.

- The Memos service owns memos and their sync. Open Sync carries only settings.

The [Codi sync core](service/README.md) implements state, reads and conditional writes with SQLite in local tests. A network service, Identity and the hosted database adapter are still planned. No Use Memos engine will be imported. Its archive format will be read with our own code. The earlier review stays in [IMPORTS](IMPORTS.md).

**Language.** GoreeCloud Codi is the default for code beneath the interface and becomes required for Stable once Codi reaches Candidate. `core/` is TypeScript today and has no interface or browser storage code, so it can move to Codi in parts. No engine is imported, so there is no engine to assess.

## The Android app

**It is a second app on the same rules, not the web page in a frame.** `android/` is written in Kotlin with Jetpack Compose. Its `core` package repeats the rules of `core/` here, and each side is tested with a backup file from the other one.

**Every version of a memo is one record in one SQLite file,** in the form of the backup file. A change writes the memo and its history in one transaction and counts as saved when it is on the disk. All changes go through one thread.

**Restoring is a plan before it is a change.** The app compares the backup with what is there. Unknown memos are added, older ones are brought up to date when the backup knows the version on the phone, and a memo that changed in both places is kept twice. The web app still refuses a backup when one of its memos already exists.

**Widgets, the small sheet and the board share one store and one lane.** The store counts what was saved. When a widget ticks an item, the open board reads again, and an editor that shows the same list takes over the tick without losing what was typed. A tap on an old picture of a widget names the state it wants, so a second tap changes nothing.

**Other apps can open the small sheet, but not save with it.** Shared text is cleaned, cut to the size of a memo and shown first. The taps of a widget go to a receiver that no other app can reach.

**Words from a photo are read on the phone.** The engine is WebAssembly, so a web view without a screen of its own runs it. Memos hands it every file and the gray dots of the photo itself, and nothing in it can reach the internet. The camera and the gallery are other apps, so no permission is needed. The photo from the camera is deleted once it was read.

**The app has no internet permission,** and Android is told not to copy its data to a cloud or a new phone.
