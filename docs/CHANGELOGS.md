# Changelogs

Internal revision rev.13 · External edition unassigned · Last edited 2027-01-02T13:41:27+00:00

## Text from a photo, development

- 2027-01-02 — A photo with words becomes text in a memo, in both apps. Take one or choose one, or drop or paste one on a computer. What was found is shown first: correct a word, leave a line out, and keep it as a list or as text. It goes behind what is there already, as one step for Undo. Only the words go into the memo, never the photo.
- The phone or the computer reads the photo by itself. Nothing is sent anywhere. The [engine](../IMPORTS.md#january-2-2027-text-from-a-photo) is Tesseract. Shadows are evened out, and a page on its side is turned.
- It reads printed English. Handwriting, blurred photos and other languages are not reliable. On a phone it needs Android System WebView 97 or newer.

## Navigation on Android, development

- 2027-01-02 — The bar has Dashboard, Memos, New memo, Labels and Menu. Memos has tools instead of a search: what shows, the order, the size, one color, and selecting several. The search stays at the top of the new Dashboard, with filters for a label, a color, lists and the archive. It shows the line in which a word was found.
- 2027-01-02 — Labels has its own page, and a label can be made before a memo has it. Menu has the unfinished memos, the archive, the trash, the backup, Settings, setup and tips, and About. Analytics is in Settings.
- The approved drawing of Menu also has “All your devices”. It follows with the sync, because nothing may look available that does not work yet.
- Unfinished memos are no longer above the board. They are first under “Carry on writing” and in Menu.

## Undo and See more, development

- 2027-01-02 — Undo and Redo in the editor of both apps. They take back words, ticks, lists, labels and colors, one step at a time. Ctrl+Z, Ctrl+Y and the browser's own undo do the same. When everything is taken back, no unfinished memo stays behind.
- 2027-01-02 — A long memo stops on the board and shows “See more”. It opens in place, and every memo stays in its column. Text stops after as many lines as chosen in Settings, twelve by default, and a list after eight items. One or two more are simply shown. Before, several long paragraphs could take far more room on Android than the setting said.
- The new navigation and text from a photo are approved. Their [drawings](design/approved/next/README.md) are kept with the others.

## Pictures and video

- 2027-01-02 — The README shows the web app in 28 pictures and a short video, in the founder’s approved style. They show real screens with invented memos. The app itself is unchanged.

## Colors, development

- 2027-01-02 — Fixed the two Android illustrations that still referred to the old Moss and Iris resource names. They use the same Green and Lavender replacements as the palette in light and dark. Stored color IDs are unchanged.

- 2027-01-02 — Twenty colors and a color of your own in the web app and the Android app. Six circles stay where they were: the color of the memo, the ones used last, and a plus for all others. A color can be dragged or written as HEX, RGB or HSL. Each one gets a calm shade for memos and a stronger one for labels, in light and dark, so that words stay readable. Memos that were Iris are shown as Lavender, and Moss as Green. Google Keep colors are imported as the color of the same name where there is one. Both apps make the same shades, which shared examples check. On the home screen, a color of your own needs Android 12. Older versions show the nearest of the twenty there. The [approved drawings](design/approved/colors/README.md) are kept with the others.

## Web backup compatibility, development

The web app now keeps Android label colors and timestamps through a full backup and restore. Selected exports exclude unrelated appearances. This change preserves backup data and adds no color editor. The browser database advances to version 4. See [storage and rollback](../ARCHITECTURE.md#storage).

## Sync rules, development

- 2027-01-02 — A color that only a newer app knows no longer stops an older one. The web app, the Android app and the storage core keep it, in memos, versions, unfinished memos, labels and backups, and show it plain. Before, a whole page of news or a whole backup was refused.
- 2027-01-02 — The tests of the storage core run at GitHub on every change, with the pinned Codi version.

- 2027-01-02 — Fixed in that client before it was merged: a memo too long to send stopped every other memo behind it. Now it stays on the device, is reported, and the rest goes on. The storage core counted long memos in other scripts as larger than the client did, and refused the whole batch. Both now count the same.

- 2026-12-30 — Added a Codi storage core and SQLite integration tests for merging two offline collections, isolating owners, handling races and recovering after a restore. No live service.

- 2026-12-30 — Added a draft sync contract and a client that checks a page or batch before applying it. Tests run against a server in memory. No app connects to a service.

- 2026-12-30 — Fixed a restore case on Android and the web. A device that first saw a deletion could bring back the old memo after a server restore. Both clients now remember the deletion without keeping the text.

- The rules for the same memos on every device, as tested code and as an [agreement](SYNC.md) for the service and the apps. No service exists yet, and no app uses them.
- The same rules for the Android app, kept equal by shared examples.
- Fixed in the rules: a memo that both devices put in the trash stays there, also when one of them changed its color. A date that does not exist is refused, as on the phone.

## Android 0.3.0-dev, development

Not released.

- Several memos at once: hold a memo and it is selected. A bar below pins, labels, archives or deletes all that are selected, each with one Undo. In the archive and the trash it restores them, and the trash asks before it deletes for good.
- One sheet labels all of them. It shows which labels only some of them have.
- The menu of a single memo opens from its three dots.

## Android 0.2.0-dev, development

Signed for the founder's own phone. Not released.

- Memos opens on Dashboard: what is still to do, with ticks right there, unfinished and recent memos, and all labels.
- The bar has Dashboard, Memos, the plus, Analytics and Settings. Archive and Trash are the first two rows of Settings.
- Labels have the six colors of memos, a little stronger. Their color can be changed while labeling a memo or in Settings, where labels can also be renamed, joined and removed, with undo.
- Analytics, off until somebody turns it on. The same numbers and rules as in the web app, kept on the phone for one year and never sent.
- No title above the board.
- The database is version 2 and keeps the colors of labels. An update from 0.1.0 keeps every memo, but 0.1.0 cannot be installed over it again.
- Backups carry the colors of labels. Other versions read the same file and leave them out.

## Android 0.1.0-dev, development

Signed for the founder's own phone on December 26, 2026. Not released.

- The first part of the native Android app: board, editor, search, labels, archive, trash, earlier versions, backup and restore, and settings.
- Three widgets: quick capture, a checklist to tick on the home screen, and a board. A widget shows no memo until somebody chooses which.
- A small sheet for writing above the home screen, from the widget, a shortcut or the quick settings. Text and pages from other apps arrive in the same way.
- Two movements of its own: a finished memo flies to its place and gets the red pin, and a pencil writes on the empty board. They stay still when the phone is set to remove animations.
- The board keeps its place, its search and its label while a memo is open.
- Setup in four steps, one of them for the widgets, and four tips that point at the real buttons. Settings brings both back.
- It asks for no permission. The row of labels above the board is off by default.
- Restoring a backup adds what is missing, brings older memos up to date, and keeps both when a memo changed in both places.

## 0.1.0, development, December 25, 2026

Not released.

**New**
- A masonry board with stable columns, two on a phone, that draws only what is near the screen.
- A finished interface in light and dark for phone and desktop, on GoreeCloud UI 1.3.0: board, editor, settings, first-run steps, help, feedback links and About.
- Markdown in memos, highlighted search, checklists that turn into text and back, paste onto the board, memo menus and keyboard shortcuts.
- Import from Google Keep.
- Permanent deletion from the trash, with the history of those memos.
- The approved icon in the browser tab, on home screens and under About, with a web manifest and a one-color version for tinted icons.
- Opening without a connection after the first visit, with new versions that wait for a Reload, and a check for a new version under About.
- Links by name: `[[` offers memos, and codes no longer show anywhere on screen, in copied text or in searches. Links in checklists count too.
- Find in a memo, with the button beside the title or Ctrl+F. A memo opened from a board search shows the words at once.
- Rename, merge and remove labels from the menu beside a label, on every memo at once and with undo. Unfinished drafts follow.
- Export as Markdown files or as one web page, for a selection, a label or everything, with archived memos in their own section. Selections can still be saved as a Memos backup.
- Setup in three steps that fills the screen, with a sample board that changes as you choose. It goes on where it stopped and is asked only once.
- Four tips that point at the real controls: checklist, pin, links and search. Each leaves once it is done, and none comes for what is already in use.
- Optional analytics, off until you turn them on: memos written, features used, typical times and problems, for a week, four weeks or a year. Only daily totals are kept, in this browser and for one year. They can be saved as a table and deleted.
- Browser tests of the built app, with WCAG AA rule checks.

**Changed**
- Large boards are quick. With 50,000 memos a save took 2.7 seconds and now takes 50 ms, because only what a change touches is shown anew instead of reading every memo again.
- Boards open sooner. With 50,000 memos the newest ones are there after about 0.2 seconds instead of 3, and the rest follows without moving anything. For this the browser keeps the ids of the first memos, never their words.
- Memos below a large pinned group show at once. The space under "Everything else" stayed empty until the first scroll.
- The button for light and dark shows the right picture at once. After the device changed to dark by itself, the first tap did nothing.
- Another open tab shows a change by itself.
- In Settings, the buttons to report a problem and suggest a feature fit on a phone. The second one ran past the edge.
- On a touch screen, a tapped button keeps its color, and the words of a memo keep clear of its pin. Both were found on a real phone.
- The bars stay easy to read in browsers and on devices that do not blur what is behind them.
- Every change is now tested in Firefox and in WebKit, the engine of Safari, as well as in Chrome.
- Undo in a memo takes back whole steps. It went letter by letter, because the starting text of the box and every icon were rewritten on each key.
- Fast typing right after picking a link, using a format button or opening find stays in order. The cursor used to move one frame late.
- On a phone, Done stays beside Discard.
- Ticking, pinning, coloring, labeling or filing a memo keeps its date. Before, any of these moved it to the top.
- The work described in the December 15 entries below is now in the repository. It had been kept only on a development computer.

- The app is Sunflower yellow with dark text, instead of berry. Pins, ticks and links are dark gold in light mode so that they can be seen. A test keeps it that way.

**Security**
- The built page may load only its own files and may not open connections.

**Decisions**
- The screens and the icon in four versions are approved and recorded in [docs/design](design/README.md). The app color is Sunflower, the yellow of the icon. It replaced berry.
- The roadmap puts Android first, then the self-hosted service with sync, then Linux. The service will be written in Codi, and no Use Memos engine will be imported.

## Earlier development
2026-12-15 — original development baseline source and domain tests, upstream audit initiated; no versioned release or deployment.

2026-12-15 — CI remediation: initial run 49495727476 passed install, audit and domain tests, but TypeScript 7 rejected the CSS side-effect import (TS2882); build was skipped. Added the official Vite client ambient declarations so TypeScript can resolve CSS imports. Re-run typecheck and build in PR; rollback is a revert of this small change. Browser-runtime testing remains separate.

## Local recovery development checkpoint

2026-12-15 — local recovery workspace: note/history recovery bundle, backward-compatible current-note snapshots, revision consistency validation, transaction rollback and five new tests. 22/22 local tests pass. Not merged or released.

## MemoLinks development checkpoint

2026-12-15 — local MemoLinks candidate: reference syntax, deduplication, outgoing/incoming indexes, shared-label suggestions, editor reference picker and connections interface. Five additional tests pass, bringing local tests to 27/27. Browser build and publication remain outstanding.

## Bulk organization development checkpoint

2026-12-15 — local bulk organization candidate: four domain tests and four simulated storage integration tests added; 35/35 local tests passed. Source and local documentation only; no merge or release.

## InstantCapture development checkpoint

2026-12-15 — InstantCapture local candidate adds three domain tests and four simulated storage tests; 42/42 local tests pass. IndexedDB v3 introduces independent draft checkpoints without changing existing memo or history stores. Source and local documents only; no publication or release.

## Automatic draft preservation checkpoint

2026-12-15 — InstantCapture automatic checkpoint candidate supersedes the earlier manual-only checkpoint. Added generation-checked writes, capacity-safe updates, stale/deleted record rejection, and debounced editor status. Four new tests pass; 46/46 total local tests. No browser-runtime or publication claim.

## Draft-inclusive recovery checkpoint

2026-12-15 — recovery format v2 adds draft checkpoints and atomic three-store restoration. Six additional tests pass; 52/52 local tests. No build, runtime, merge or release claim.

## Qualification and benchmark checkpoint

2026-12-15 — qualification checkpoint: aligned memo identity, UTC timestamp and checklist identity validation with draft and recovery acceptance. Two new regression tests passed (54/54 total). Added a repeatable synthetic 50,000-memo benchmark; post-change targeted search p95 13.45 ms, broad search 17.76 ms, related discovery 2.11 ms and link index construction 134.99 ms on Node 24.19.0. No browser or publication claim.

## Import compatibility assessment checkpoint

2026-12-15 — local import compatibility assessment and five synthetic domain tests added; 59/59 local tests pass. Candidate archive schema and exact-tag dependency license metadata reviewed. No upstream engine, archive import, build or publication claim.

## Issue remediation checkpoint

2026-12-15 — remediation: shared explicit mutation guard, committed outcome handling, stale backup preview rejection and lossless recovery validation; four additional regression tests, 63/63 passing. Candidate archive tests and dependency verification pass on authorized existing VPS Go 1.27.5. No publication, browser build, deployment or release.

## Storage and dependency qualification checkpoint

2026-12-15 — storage upgrade retry remediation and simulated regression, 64/64 local tests passing. Corrected upstream candidate package/dependency classification, OSV lookup and coverage assessment completed. No publication, deployment or release.

## Candidate provenance verification checkpoint

2026-12-15 — isolated upstream candidate file inventory verified against the exact Git revision, missing objx license obtained and five dependency license/notice files preserved. Go tests and vet passed; local regression suite unchanged at 64 tests. No engine admitted or published.

## Concurrent storage and chronological ordering checkpoint

2026-12-15 — fixed stale checkpoint deletion, mutable asynchronous update inputs and mixed-precision UTC chronological ordering. Memoized collection filtering and label discovery in the interface. Four new regression tests pass; 68/68 total including 24 simulated storage tests. Synthetic 50,000-memo post-change p95: targeted search 13.27 ms, broad search 17.93 ms, related discovery 2.17 ms, full link-index construction 130.65 ms. No build, publication or release claim.

## Bounded recovery export checkpoint

2026-12-15 — replaced recovery export getAll calls with bounded cursor serialization and exact UTF-8 accounting. Four regression tests cover Unicode byte budgets, draft record limits, inconsistent snapshots and oversized export without mutation. All 72 local tests pass, including 25 simulated storage tests. No new dependency, build, publication or release.

## Selective recovery checkpoint

2026-12-15 — added scoped recovery exports, selected revision validation and shared bounded export reader. Four new simulated IndexedDB tests pass, including restoration of an oversized 170-note collection using two disjoint 85-note bundles. Total 76/76 local tests. No build, publication or release claim.

## Automatic multipart recovery checkpoint

2026-12-15 — automatic multipart recovery writer, consistent cursor-based snapshot, orphan history rejection and explicit numbered download interface. Five additional regression tests pass; 81/81 total, including 31 simulated storage tests. Oversized synthetic collection restored with all 170 memos, 171 revisions and one draft independently compared. No release, publication or browser qualification.

## Verified recovery-set checkpoint

2026-12-15 — added recovery-set manifests, SHA-256 integrity verification, cross-part identity validation and atomic multipart restore. Six additional tests pass, 87/87 total including 33 simulated storage tests. Verified later-part collision rolls back earlier records. No publication, browser build or release.

## Authenticated recovery encryption checkpoint

2026-12-15 — implemented Web Crypto authenticated single-bundle recovery and strict UTF-8 file decoding, with explicit export/import controls. Six additional tests passed; 93/93 total including 34 simulated storage tests. npm lockfile audit zero known vulnerabilities; diff check clean. No actual browser build, source publication or release.

## Encrypted multipart recovery checkpoint

2026-12-15 — extended authenticated recovery encryption to multipart sets; distinct encrypted manifest format, validation before persistence and explicit application controls. Four new tests pass, 97/97 total including 35 simulated storage tests. Damaged final part causes no writes; late collision rolls back prior writes; successful restore compares original notes, history and drafts. No publication, browser build or release.

## Atomic capture commit checkpoint

2026-12-15 — atomic editor commit and conditional automatic checkpoint retirement. Four additional simulated storage tests passed: successful capture, newer/manual checkpoint preservation, stale edit rollback and successful edit history preservation. Total 101/101 local tests; no dependency or schema change. Browser build and runtime remain outstanding.

## Recovery interface refactoring checkpoint

2026-12-15 — extracted recovery controller and panels, centralized validated preview data, corrected stale preview and postcommit refresh handling. Two new pure preview tests pass; 103/103 total including 39 simulated IndexedDB tests. npm audit zero reported vulnerabilities; diff check clean. No new dependency or schema migration. Browser and TypeScript build outstanding.

## Memo board modularity checkpoint

2026-12-15 — extracted typed MemoCard presentation, centralized board grouping and selection, guarded history response order, corrected checkpoint help text and added three board-domain regression tests. 106/106 local tests passed including 39 simulated IndexedDB tests. npm lockfile audit zero reported vulnerabilities; git diff check clean. No browser compilation, publication or release.
