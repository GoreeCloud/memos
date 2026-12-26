# Competitive objectives

Reviewed on December 25, 2026. Reviews and issue lists are leads, not proof of a current defect.

| Product | What people report | What Memos does or aims for | Status |
| --- | --- | --- | --- |
| Google Keep | [An older version replacing a newer one after sync](https://justuseapp.com/en/app/1029207872/google-keep-notizen-listen/reviews) | A stale change is refused and the text is kept | Works between tabs. Sync is planned |
| Google Keep | [No links between notes](https://tech.yahoo.com/general/articles/google-keep-missing-6-basic-163023640.html) | Links by name, backlinks and shared labels | Works |
| Google Keep | [No import or export in the app, and limited formatting](https://www.capterra.com/p/233847/Google-Keep/reviews/) | Backup, Keep import, Markdown | Works |
| Google Keep | [Search opens a note without showing the match](https://9to5google.com/2024/11/09/google-keep-features/) | Matches are highlighted on the board and inside the memo that opens | Works |
| Google Keep | [Place reminders lost in the move to Google Tasks](https://android.gadgethacks.com/news/google-keep-loses-key-reminder-features-in-tasks-migration/) | Reminders owned by Memos | Planned |
| Use Memos | [Offline use named as a roadmap item](https://www.github.com/usememos/memos/discussions/2064) | Local first, sync second | Works, tested in Chrome |
| Use Memos | [Requests to turn off collapsed memos](https://git.tdem.in/usememos/memos/issues) | The reader chooses how much to show | Works |
| Use Memos | [Slow queries reported](https://WWW.GITHUB.COM/usememos/memos/issues) | 50,000 memos, search within 200 ms | Met on one computer (65 ms), missed on another (about 300 ms), not measured on a phone |

**What sets Memos apart:** a board where nothing jumps, writing that survives a closed tab, history for every memo, and a page that cannot send memo text anywhere.

**Targets not yet measured:** a text save within 100 ms and a search within 200 ms, both at the 95th percentile, on a real phone. With 50,000 memos a save took 50 to 70 ms on two computers. A search took 65 ms on one and about 300 ms on the other.
