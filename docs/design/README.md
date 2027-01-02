# Approved screens

The founder approved the layout of these screens on December 25, 2026, “I approve the screens.”, and the Sunflower color the same day: “I love "1".” They show made-up memos. New captures are compared with them, and a change to an approved screen needs a new approval.

| File | Screen | Size |
| --- | --- | --- |
| [computer-light.png](approved/computer-light.png) | Board on a computer | 1440 × 900 |
| [phone-light.png](approved/phone-light.png) | Board on a phone | 390 × 844, at 2× |
| [phone-dark.png](approved/phone-dark.png) | Board on a phone, dark | 390 × 844, at 2× |
| [phone-editor.png](approved/phone-editor.png) | Editor with a checklist | 390 × 844, at 2× |
| [phone-link.png](approved/phone-link.png) | Linking a memo by its name | 390 × 844, at 2× |
| [computer-link.png](approved/computer-link.png) | The same on a computer | 1100 × 760, at 1.5× |
| [phone-find.png](approved/phone-find.png) | Find in a memo | 390 × 844, at 2× |
| [computer-find.png](approved/computer-find.png) | The same on a computer, dark | 1100 × 760, at 1.5× |
| [phone-label-menu.png](approved/phone-label-menu.png) | Menu of a label | 390 × 844, at 2× |
| [phone-label-rename.png](approved/phone-label-rename.png) | Renaming a label | 390 × 844, at 2× |
| [computer-label-merge.png](approved/computer-label-merge.png) | Merging two labels | 1100 × 760, at 1.5× |
| [phone-export.png](approved/phone-export.png) | Exporting, dark | 390 × 844, at 2× |
| [exported-page.png](approved/exported-page.png) | An exported web page | 1100 × 760, at 1.5× |
| [phone-setup-1.png](approved/phone-setup-1.png) | Setup, first step | 390 × 844, at 2× |
| [phone-setup-2.png](approved/phone-setup-2.png) | Setup, theme and memo width | 390 × 844, at 2× |
| [phone-setup-3.png](approved/phone-setup-3.png) | Setup, where memos are kept | 390 × 844, at 2× |
| [computer-setup.png](approved/computer-setup.png) | Setup on a computer | 1200 × 760, at 1.5× |
| [phone-tip-checklist.png](approved/phone-tip-checklist.png) | Tip: checklist | 390 × 844, at 2× |
| [phone-tip-pin.png](approved/phone-tip-pin.png) | Tip: pin | 390 × 844, at 2× |
| [phone-tip-search.png](approved/phone-tip-search.png) | Tip: search, dark | 390 × 844, at 2× |
| [computer-tip-link.png](approved/computer-tip-link.png) | Tip: links, on a computer | 1200 × 760, at 1.5× |
| [phone-analytics-off.png](approved/phone-analytics-off.png) | Analytics in Settings, off | 390 × 844, at 2× |
| [phone-analytics.png](approved/phone-analytics.png) | Analytics page | 390 × 844, at 2× |
| [phone-analytics-dark.png](approved/phone-analytics-dark.png) | The rest of that page, dark | 390 × 844, at 2× |
| [computer-analytics.png](approved/computer-analytics.png) | Analytics page on a computer | 1200 × 800, at 1.5× |

The label and export screens were approved as drawings on December 25, 2026: “Yes, I love it!”

The link and find screens, and the search button in the editor, were approved as drawings on December 25, 2026: “Yes to all”. All pictures show the built app, compared with the drawings.

Screens that are not listed have not been shown to the founder.

## Color

Sunflower is the yellow of the icon. It replaced berry, which the founder did not like. The layout did not change.

- **Yellow is only a fill,** with dark text on it: the main button, the selected label and the selected page.
- **Marks are dark gold in light mode,** because yellow cannot be seen well on white: pins, ticks, links, switches and outlines. In dark mode they are yellow.
- `core/colors.test.ts` reads the style sheet and fails when text or a mark falls below a contrast of 4.5 to 1 on any background, or when yellow is used for a mark.
- Single memos and labels have twenty colors and a free one since January 2, 2027. The [approved drawings](approved/colors/README.md) replace the six paper colors in the older pictures.

## Setup and tips

The founder approved both drawings on December 25, 2026: “Yes to all”. That includes tips for people who already use Memos, but only for things they have not done yet.

- **Setup fills the whole screen.** It is never a box or a card. The board beside it changes with each choice, and a closed tab goes on at the same step.
- **It fits with other fonts too.** Every step is tested at five sizes, also with wider letters.
- **A tip points at the real control** with a ring and a thread. It never covers that control, the text being written or the Done button, and it gives way when there is no room.
- **One tip at a time.** Doing the thing ends it for good. “Later” waits until the next visit, and “No more tips” ends them all. Settings, Help brings setup and tips back.
- Different from the drawing: on a computer the link tip stands below the toolbar when it would otherwise cover the text.

## Analytics

The founder approved the drawings on December 25, 2026: “Yes to all”. That includes keeping the numbers for one year and leaving them out of backups. The numbers in the pictures are made up.

- **Off until someone turns it on,** in Settings under Privacy. Before that, the section says what is counted and what is never kept. Nothing else in the app asks for it.
- **The yellow field carries the main number,** with dark columns on it. All other bars are the dark gold of marks.
- **No scores, streaks or goals.** The page shows use. It does not try to increase it.
- Every column can be read by pointer, finger or arrow keys, and as a table by a screen reader.

## Icon

The founder approved the standard icon on December 25, 2026: “Y1”. The original is in [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/main/products/memos), and `public/` holds exact copies of `favicon.svg`, `favicon.ico`, `icon-192.png` and `icon-512.png`. `apple-touch-icon.png` and `icon-maskable-512.png` show the same drawing on a full square, because phones cut the corners themselves. In the maskable one the drawing is 80 percent of its size, so nothing is cut off.

The dark, light and one-color versions were approved the same day: “I approve it”. `icon-monochrome-512.png` is the one-color version for phones that tint their icons.
