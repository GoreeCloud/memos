# GoreeCloud Memos

**Capture everything. Remember effortlessly.**

Private, local-first quick notes with an original responsive masonry workspace. Rebranded Import initiative; this initial source is original development code, not an integrated upstream engine or release.

## Development scope
`apps/web` contains a React/TypeScript local-only development preview. `core` contains its typed memo domain and tests. No server, account login, sync, AI, attachment processing or production deployment is implemented. Browser storage is not encryption or a backup; use synthetic notes only. No network requests are made by application code. A future Go service integrates qualified selected Use Memos backend components behind a versioned API.

`npm test` runs the first-party domain tests using Node 24's native TypeScript support. After dependency and toolchain qualification, `npm ci --ignore-scripts`, `npm run check` and `npm run build` validate the browser client. Do not install or deploy before official icon, GC UI and platform acceptance. See [features](docs/FEATURES.md), [objectives](docs/OBJECTIVES.md), [roadmap](docs/ROADMAP.md), [imports](IMPORTS.md), [architecture](ARCHITECTURE.md), [security](SECURITY.md).

First-party code Apache-2.0; no upstream code incorporated in this revision. Use Memos is a separate MIT-licensed project; NotallyX and Google Keep are functional references, not copied implementations.
