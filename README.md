# GoreeCloud Memos

**Capture everything. Remember effortlessly.**

Private, local-first quick notes with an original responsive masonry workspace. Rebranded Import initiative; this initial source is original development code, not an integrated upstream engine or release.

## Development scope
`apps/web` contains a React/TypeScript local-only development preview. `core` contains its typed memo domain and tests. No server, account login, sync, AI, attachment processing or production deployment is implemented. Browser storage is not encryption or a backup; use synthetic notes only. No network requests are made by application code. A future Go service integrates qualified selected Use Memos backend components behind a versioned API.

`npm test` runs the first-party domain tests using Node 24's native TypeScript support. After dependency and toolchain qualification, `npm ci --ignore-scripts`, `npm run check` and `npm run build` validate the browser client. Do not install or deploy before official icon, GC UI and platform acceptance. See [features](docs/FEATURES.md), [objectives](docs/OBJECTIVES.md), [roadmap](docs/ROADMAP.md), [imports](IMPORTS.md), [architecture](ARCHITECTURE.md), [security](SECURITY.md).

First-party code Apache-2.0; no upstream code incorporated in this revision. Use Memos is a separate MIT-licensed project; NotallyX and Google Keep are functional references, not copied implementations.

## Local recovery development checkpoint

Local recovery development adds revision history and a versioned JSON note-and-history recovery bundle. The legacy current-note-only JSON format remains readable. Import rejects collisions and does not overwrite existing notes. Attachments, actual browser recovery and encryption are not implemented or qualified.

## MemoLinks development checkpoint

The local MemoLinks development candidate adds explicit memo references, incoming backlinks and related-note discovery by shared labels. No external service, AI model or additional dependency is used. Source and domain tests exist; browser build, runtime and publication remain outstanding.

## Bulk organization development checkpoint

The local bulk-organization candidate supports selection, label add/remove, color changes, pin/unpin, archive, restore and recoverable trash. All changes within a batch are transactional and preserve revision history. Source and simulated storage tests pass; actual browser and publication qualification remain outstanding.

## InstantCapture development checkpoint

InstantCapture development candidate supports explicit durable draft checkpoints, reopening drafts, saving a conflicting edit as a new memo, and Ctrl/Command+Enter submission. Drafts remain local and separate from current-note/history backups. Automatic autosave, browser runtime and publication are outstanding.

## Automatic draft preservation checkpoint

InstantCapture now includes automatic draft checkpoints after a 700 ms typing pause, visible pending/saved/error state and manual checkpoints. Browser runtime is not qualified. Unsaved changes within the debounce window or during an interrupted transaction may be lost. Automatic and manual checkpoints remain local and excluded from note/history exports.

## Draft-inclusive recovery checkpoint

Recovery format v2 now includes saved manual and automatic draft checkpoints, in addition to current notes and available revision history. Earlier snapshots and history-only bundles remain readable. Pending editor changes and attachments are excluded. Browser runtime and publication remain outstanding.

## Qualification and benchmark checkpoint

Development qualification: run npm test for the 54-test local suite and node core/benchmark.ts for the repeatable synthetic 50,000-memo workload. In-memory performance is not end-to-end browser performance. Typecheck, build, browser and upstream import qualification remain outstanding.

## Issue remediation checkpoint

Remediation checkpoint: 63 local tests pass. Note and bulk writes distinguish committed changes from failed UI refresh; draft save/remove reports committed outcomes separately. Import rejects normalization of existing content and ignores stale backup previews. Browser runtime and publication remain unqualified.

## Bounded recovery export checkpoint

Recovery bundles retain existing v2 compatibility. Export now stops at the configured 32 MiB limit while reading records. Collections exceeding that budget cannot be exported as one bundle; segmented or streaming backup remains outstanding.

## Selective recovery checkpoint

Large-collection recovery: export selected notes and all available revisions as independent v2 bundles, and export saved drafts separately. Each bundle remains subject to the 32 MiB limit. Separate export operations do not constitute one atomic snapshot; select disjoint groups and preserve the complete set. A single memo whose history exceeds the limit still requires a future streaming or segmented format.

## Automatic multipart recovery checkpoint

Automatic multipart recovery prepares independently restorable v2 JSON parts from one consistent stored snapshot, including current memos, available history and saved drafts. Save every numbered file. Each part is limited to 32 MiB; the current preparation limit is 128 MiB total and 16 parts. A memo whose entire history exceeds one part cannot be exported through this mechanism. Parts are individually restored, not imported as an atomic set.

## Verified recovery-set checkpoint

Multipart recovery now prepares a version-1 recovery-set manifest alongside independently restorable v2 parts. Save the manifest and every numbered JSON file. Select all files together for checksum-verified atomic restoration; existing IDs are never overwritten. Individual v2 part restoration remains supported. Recovery sets are unencrypted; an unsigned manifest cannot establish authenticity.

## Authenticated recovery encryption checkpoint

Encrypted single-bundle recovery uses a versioned .gcmemo file and an explicitly entered, confirmed passphrase. Use a long unique passphrase and store it separately. Decryption validates the authenticated contents and previews before add-only restoration. Existing JSON and multipart files remain compatible and unencrypted. The underlying browser database is not encrypted; forgotten passphrases cannot be recovered by this format.

## Encrypted multipart recovery checkpoint

Encrypted multipart recovery prepares a .gcmset encrypted manifest and numbered .gcmemo parts from the existing consistent snapshot. Save every file with its original name and keep the long unique passphrase separately. Select the encrypted manifest and all parts together for atomic restoration. Ordinary JSON and single encrypted bundles remain compatible. Browser database storage is not encrypted.
