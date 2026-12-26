# Implemented features

Version 0.1.0, development. Web only. Nothing is released or deployed.

| Capability | What works | Checked by |
| --- | --- | --- |
| Masonry board | Two to eight columns by width, one with wide memos on a phone. Stable columns, pinned group, drawing only near the screen | `core/masonry.test.ts`, browser tests at five widths and with 5,000 memos |
| Offline | Opens and saves without a connection after one visit. New versions wait for the person, damaged ones are refused | `e2e/offline.e2e.mjs`, with the server switched off |
| Capture | New memo, new checklist, paste onto the board, automatic drafts, resume after a closed tab | `core/capture.test.ts`, storage and browser tests |
| Editor | Title, Markdown, preview, toolbar, checklist with keyboard control, labels, six colors | Browser tests |
| Markdown | Headings, nested bullets and numbers, quotes, code, rules, links, bold, italic, strikethrough | `core/markdown.test.ts`, including hostile input |
| Organizing | Pin, color, label, archive, trash, restore, undo, permanent deletion | Storage and browser tests |
| Several at once | Up to 200 memos: label, color, pin, archive, restore, trash, export, delete | `core/bulk.test.ts`, storage and browser tests |
| Finding | Search in titles, text, checklists and labels with highlights, and label filters. Find inside a memo, with a count, next and previous. A memo opened from a search shows the words at once | Core and browser tests |
| Links | `[[` offers memos by name. Names are shown and fixed codes are stored, so a new title never breaks a link. Backlinks, and memos with shared labels | `core/names.test.ts`, `core/links.test.ts`, browser tests |
| Version history | See and restore earlier versions | Storage and browser tests |
| Two tabs | A stale change is refused and can be saved as a new memo | Storage and browser tests |
| Backup | Encrypted file or set, readable file or set, drafts only, selected memos | Recovery and storage tests. The encrypted file is also tested in the browser |
| Labels | Rename, merge and remove on every memo and kept draft in one step, with undo. Archived memos and the trash are included | `core/labels.test.ts`, storage and browser tests |
| Export | Markdown, one file per memo in a zip, or one web page without scripts, for a selection, a label or everything. Archived memos have their own section | `core/export.test.ts`, browser tests that open the files again |
| Google Keep import | Text, checklists, labels, colors, pins, archive, trash and dates. Repeating an import adds nothing | `core/keep-import.test.ts`, browser test |
| Settings and help | Searchable groups, theme, board options, storage protection, shortcuts, answers, feedback links, About | Browser accessibility checks |
| First run | Three steps that fill the screen, with a sample board that changes with theme and memo width. Goes on where it stopped | Browser tests at five sizes, also with wider letters, and accessibility checks |
| Tips | Checklist, pin, links and search, each pointing at the real control. Can wait, stop for good and come back. Kept only in this browser | `core/guide.test.ts`, browser tests |
| Icon | Favicon as ICO and SVG, home-screen icons and a web manifest. Not yet seen on a real phone or in a password manager | Browser test |
| Accessibility | Full keyboard use, reduced motion and transparency, high contrast, light and dark | WCAG 2.2 AA rule checks in CI, both themes |
| Analytics | Off by default. Daily totals of features used, typical times and kinds of problems, kept in this browser for one year. Never text, names, labels, search words, memo ids or the time of day. Saved as a table, deleted at once, and never part of a backup | `core/analytics.test.ts`, browser tests that nothing is kept before a yes or after a no |
| Privacy | No ads, tracking or outside requests | The browser tests fail if the page contacts another site |

## Limits

- Automatic checks find only part of accessibility problems. No screen reader has been tried. On one real phone, setup, writing, colors, pinning, a tip and Settings were used on December 25. Installing the app and opening it offline there are not confirmed yet. Firefox and WebKit, the engine of Safari, pass every browser test on Linux. Safari itself, on a Mac or an iPhone, has not been tried.
- The Keep import was tested with made-up files in Google's format, not with a real export. Pictures, drawings, recordings, reminders and people are not imported.
- Backups hold links as codes. Markdown and web page exports use names.
- An exported web page fills its columns from top to bottom, so the order differs from the board.
- Exports are not encrypted, and the export window says so.
- On an iPhone the link list should stay above the keyboard. That has not been tried on a real one.
- Offline opening needs HTTPS and a host that does not alter the files. It has been tested in Chrome only.
- **Speed,** measured on December 25, 2026 with `e2e/speed.mjs`, 50,000 made-up memos and 40 samples in Chrome 159 on two cores of a 2.1 GHz Xeon, until the change is on the screen, 95th percentile: save 50 ms, search 65 ms. The targets are 100 and 200 ms. With the processor slowed four times, which misses the targets: save 161 ms, search 208 ms. With 5,000 memos, slowed four times: save 89 ms, search 83 ms. No real phone has been measured.
- **Opening 50,000 memos takes about 2.4 seconds.** Nearly all of it is the browser reading its database. 5,000 memos open in about 1.1 seconds on the slowed processor.
