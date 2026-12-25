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
| First run | Three short steps with theme and memo width | Browser accessibility checks |
| Icon | Favicon as ICO and SVG, home-screen icons and a web manifest. Not yet seen on a real phone or in a password manager | Browser test |
| Accessibility | Full keyboard use, reduced motion and transparency, high contrast, light and dark | WCAG 2.2 AA rule checks in CI, both themes |
| Privacy | No analytics, tracking or outside requests | The browser tests fail if the page contacts another site |

## Limits

- Automatic checks find only part of accessibility problems. No screen reader, real phone, Firefox or Safari has been tried.
- The Keep import was tested with made-up files in Google's format, not with a real export. Pictures, drawings, recordings, reminders and people are not imported.
- Backups hold links as codes. Markdown and web page exports use names.
- An exported web page fills its columns from top to bottom, so the order differs from the board.
- Exports are not encrypted, and the export window says so.
- On an iPhone the link list should stay above the keyboard. That has not been tried on a real one.
- Offline opening needs HTTPS and a host that does not alter the files. It has been tested in Chrome only.
- Search in memory was measured in December at 13 ms for targeted and 18 ms for broad queries (95th percentile, 50,000 made-up memos, Node.js). Save and search times in a browser have not been measured.
