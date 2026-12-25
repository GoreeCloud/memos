# Architecture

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
| `apps/web/*.tsx` | Interface |

## Decisions

**Masonry is calculated, not left to CSS.** CSS columns read top to bottom and move memos between columns when a height changes. `placeTiles` puts each memo in the shortest column in reading order, then remembers that column while the list and the width stay the same. Tiles are positioned with transforms, and only those near the screen are drawn. New tiles are measured before the browser paints. If someone jumps far down a long board, heights above are estimates until they are seen, so the scroll position can shift a little.

**Only rewriting a memo changes its date.** Pins, colors, labels, ticks and filing create a new revision but keep the date. Otherwise ticking an item would send the memo to the top of the board.

**Every write is one transaction with a revision check.** A memo and its history row are saved together. A change based on an old revision is refused, and the editor offers to save the text as a new memo. Changes in one tab run one after another.

**Memo text stays data.** The Markdown reader returns a small tree and React draws it as text. Glyphs are the only markup inserted directly, and they are constants.

**Discrete memos on an open canvas.** Each tile is one memo that can be opened, moved and filed. That is the documented reason for separate surfaces under the content-first design rule. Navigation and settings do not use cards.

## Storage

IndexedDB database `goreecloud-memos-development`, version 3: `memos` by `id`, `history` by `id` and `revision`, `drafts` by `id`. Preferences are one validated entry in local storage.

## Later

A self-hosted service with its own versioned API, PostgreSQL, and sign-in through GoreeCloud Identity. The device copy stays complete, and the network only carries changes.

- Each change names the revision it was based on. The server numbers accepted changes, and a device asks for everything after the last number it saw.
- Changes to separate parts of a memo are combined. If two devices changed the same words, both versions are kept and shown.
- Deleting forever leaves a marker without content, so an old device cannot bring a memo back.
- The Memos service owns memos and their sync. Open Sync carries only settings.

The service will be written in Codi, which already runs web services, databases and Identity sign-in in its own tests. No Use Memos engine will be imported. Its archive format will be read with our own code. The earlier review stays in [IMPORTS](IMPORTS.md).

**Language.** GoreeCloud Codi is the default for code beneath the interface and becomes required for Stable once Codi reaches Candidate. `core/` is TypeScript today and has no interface or browser storage code, so it can move to Codi in parts. No engine is imported, so there is no engine to assess.
