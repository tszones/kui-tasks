# 0.2.0 visual review

Reviewed on 2026-12-24 against the live [Kui homepage](https://kui.tszones.com/) and Kui's checked-in mobile settings and desktop showcase captures (`apps/docs/public/images/android-settings-{light,dark}.webp`, `showcase-light.webp`, and `showcase-dark-narrow.webp` in the Kui repository). The homepage was opened and captured with BrowserOS neo. The reference source included `apps/mobile/.../Rows.kt`, `screens/HomeScreen.kt`, and `apps/showcase/.../Forms.kt`; no changes were made to the Kui repository.

## Ten observed problems and the corresponding changes

| Before, observed in the existing captures | Change in 0.2.0 |
| --- | --- |
| Today repeated its title in the first section, with little separation between page and group hierarchy. | Date, page title, and pending count have distinct typography roles; the group is named `待办事项`. |
| Full-width lines boxed every row and made the phone list look like a test fixture. | Quieter inset dividers, consistent 44dp completion targets, 76dp phone rows and 64dp wide rows. |
| A flag, priority word, and overflow button competed with each task title. | One semantic flag conveys priority; its accessible name includes the level. Red is reserved for high priority and overdue work. |
| List, tag, and date metadata ran together; subtasks had no row-level progress. | A separate caption line, restrained separators, at most two tags, and completed/total subtask progress. All tags remain editable in details. |
| Quick-add placeholder text was an instruction manual squeezed into one field. | A short date/time example; the same parser, keyboard behavior, and inline composer remain available. |
| The list overview was visually indistinguishable from the sidebar. | Kui surfaces with an icon, name, pending count and chevron; two columns when the content area reaches 700dp. Sidebar list color moves onto the icon, removing the decorative color dot. |
| Desktop calendar dates spread across nearly the full page, while the phone calendar lacked strong month/date hierarchy. | Bounded month surface, year/month heading, 44dp day cells, an outline for today, filled selection, task markers and overdue dates; desktop month and agenda become two columns from 800dp of content width. |
| Task detail fields, labels, and four equally heavy priority buttons felt crowded. | Named fields, an auto-save hint, grouped arrangement/tags/subtasks, quiet priority choices, proportional date/time widths and a persistent footer. The form scrolls. |
| Settings was a long sheet of text and separators with no grouping. | Appearance, desktop capabilities and sync use consistent Kui surfaces, spacing and descriptions; appearance options are visible directly. |
| Dark sidebar selection had weak separation; Android system bars did not follow the app's explicit dark choice. | Semantic `accent` selection, Kui card/background contrast, and Android system-bar appearance synchronized with the chosen theme. Page changes use the Kui motion duration. |

## Screenshot review and iteration

The previous captures are retained in [`screenshots/before-0.2.0/`](screenshots/before-0.2.0/) for comparison. The current captures use deliberate Chinese sample tasks, with no sync code or personal task data.

The first 390dp phone pass at 1080×1920 showed that the month view pushed the agenda below the fold. The month header and row spacing were reduced and the generic page header tightened. The final phone captures use 1080×2340 at density 443 (about 390dp wide); 360dp and 430dp variants were also inspected. The first dark settings pass exposed black status-bar icons; this was corrected in `MainActivity.kt` and dark captures were repeated.

Key current captures:

- Phone: `android-today.png`, `android-task-details.png`, `android-calendar.png`, `android-lists.png`, `android-settings.png`, `android-empty.png`.
- Additional light screens: `android-upcoming.png`, `android-search.png`, `android-completed.png`, `android-reminder-form.png`.
- Dark: the matching `*-dark.png` screens, including today, upcoming, calendar, lists, search, completed, details, reminder form and settings.
- Width checks: `android-details-360-dark.png`, `android-details-360-reminder-dark.png`, `android-calendar-360-dark.png`, `android-settings-430.png`, `android-today-430.png`.
- Tablet: `android-tablet-upcoming.png`, `android-tablet-task-details.png`, `android-tablet-calendar.png` are API 35 emulator captures at 720dp; the old MatePad captures are archived.
- Desktop: today, task details, calendar, lists, settings and dark equivalents; `desktop-narrow-dark.png` and `desktop-settings-narrow-{light,dark}.png` cover a 480dp window.

## Honest assessment

The list overview, calendar, settings, detail groups, and dark mode now follow the same restrained surface and type hierarchy as Kui's examples. The desktop calendar has its own composition and desktop controls are denser, while phones retain generous rows and a persistent composer. There are no decorative badges, gradients, illustration dependencies or Material icons.

The Today screen intentionally remains a plain task list, so the difference is most visible in hierarchy, metadata, spacing and consistency rather than a dramatic hero treatment. The long task detail form still requires scrolling, especially when reminders and subtasks are present. Font fallback on Linux and Android is platform-specific; no font files were added. This is a coherent Kui application now, but Windows/macOS rendering and physical Android devices still need direct review before claiming universal visual polish.
