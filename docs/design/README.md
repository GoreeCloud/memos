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

The label and export screens were approved as drawings on December 25, 2026: “Yes, I love it!”

The link and find screens, and the search button in the editor, were approved as drawings on December 25, 2026: “Yes to all”. All pictures show the built app, compared with the drawings.

Screens that are not listed have not been shown to the founder.

## Color

Sunflower is the yellow of the icon. It replaced berry, which the founder did not like. The layout did not change.

- **Yellow is only a fill,** with dark text on it: the main button, the selected label and the selected page.
- **Marks are dark gold in light mode,** because yellow cannot be seen well on white: pins, ticks, links, switches and outlines. In dark mode they are yellow.
- `core/colors.test.ts` reads the style sheet and fails when text or a mark falls below a contrast of 4.5 to 1 on any background, or when yellow is used for a mark.
- The six paper colors for single memos stayed the same.

## Icon

The founder approved the standard icon on December 25, 2026: “Y1”. The original is in [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/main/products/memos), and `public/` holds exact copies of `favicon.svg`, `favicon.ico`, `icon-192.png` and `icon-512.png`. `apple-touch-icon.png` and `icon-maskable-512.png` show the same drawing on a full square, because phones cut the corners themselves. In the maskable one the drawing is 80 percent of its size, so nothing is cut off.

The dark, light and one-color versions were approved the same day: “I approve it”. `icon-monochrome-512.png` is the one-color version for phones that tint their icons.
