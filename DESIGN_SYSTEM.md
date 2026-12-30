# LiftLogic native design system

The dark graphite look is kept; one home for every function and fast use come first. Real routes and persisted fields are listed in NAVIGATION_MAP.md.

## Foundation and actual scope

Full native Java/XML app, version 1.0 (1), minimum Android 26, compile SDK 36, target 34. Appcompat and Material Components Views remain; no Compose, WebView or cross-platform rewrite. Firebase application/project identity is unchanged. Existing training, nutrition, readiness, AI and functional Group modules are retained.

No six new screenshot attachments were accessible in this turn. The user's seven concrete concerns were checked against code and native renders. Screenshots supplied with delivery are genuine emulator captures; Local QA fixtures live only in the Firebase emulators.

## December 2026: simple screens (current)

Where this section differs from the text below, this section is correct. Screens and owners of the data: `NAVIGATION_MAP.md`. Words: `docs/WORDS.md`.

**Laws of a screen**

1. One main button. Everything rare is under `More`, in the same place on every screen.
2. At most one row of choices. Another choice is a row that opens a sheet (`ChoiceSheet`).
3. One name everywhere: the title of a screen is the name of the row that opened it.
4. A change is saved at once and can be taken back with `Undo` (`Feedback.undo`). A question before an action is asked only when it can not be undone.
5. An empty screen says what will be here and gives one button (`EmptyState`).
6. What is missing is said in words, never shown as 0.

**Parts**

| Part | Class | Used for |
|---|---|---|
| Plain page | `PageActivity`, `ProfilePage` | a back arrow, a title, rows that are drawn again on every return |
| Section, group, row | `Rows` | every list of settings and facts |
| Row with a switch | `SwitchRow` | a setting that is on or off, with a note under it |
| Row with minus and plus | `StepRow` | sets, reps, rest: TalkBack hears the new value on both buttons |
| Row of an exercise | `ExerciseRows` | picture, name, one line |
| Two buttons | `ButtonRow` | side by side, one under the other on narrow screens and with large text |
| One of several | `ChoiceSheet` | goal, period, source |
| One number | `NumberDialog`, `ProfileRows` | the profile, with the allowed range in words |
| Message | `Feedback` | above the tabs, never over a button |
| State of a connection | `ConnectionWords`, `SourceActivity` | `Working` only when data arrived |

**Pictures.** 85 exercises, two pictures each, one style, on the graphite background. They come from RepDB, may be shown in the app and may not be published as a set, so the files are not in git (`tools/exercise_media`). Without them the icon of the equipment is shown. The drawn mannequins are gone. The video player stays in the code for clips of the future.

**Navigation.** Four tabs: Today, Plan, Progress, Coach. Friends, settings and connections are behind the round photo.

## November 2026 redesign

Where this section differs from the older text below, this section is correct.

- **Surfaces:** page, grouped surface, open sheet. Related rows share one surface through `Rows`. Individual cards are kept for the next workout and charts.
- **Navigation:** `GlassTabBar` is one floating bar with labeled tabs (four since December). It blurs the content behind it on Android 12+ and draws an opaque surface of the same size in battery saver, with high-contrast text, with blurs disabled, and on older Android.
- **Motion:** `Motion` follows the system animation setting. Sheets open through `Sheets`, so swipe, controls and Back behave the same.
- **Progress data:** `core/engine/ProgressAnalytics` is the only source for charts, totals, records and the workout record sheet. It reads finished workouts only.
- **Tonnage convention:** logged weight × reps. Dumbbell exercises log the weight of one dumbbell, and tonnage uses that number even for a pair. This keeps older records, progression steps, e1RM and leaderboards comparable without rewriting history. Sets with no load stay in the set count and mark tonnage as partial.
- **Records:** a PR must beat an earlier comparable result. The first result is a baseline, a tie is not a record, and PR labels are withheld when the 300-workout local limit may hide older results.
- **Session names:** `Formats.dayName` / `Formats.sessionName` give one name, such as "Day 3 · Upper B", to Plan, Today, the Resume row and the workout screen. In Plan, *In progress* marks the day of the unfinished workout and *Up next* marks the next day of the cycle.
- **Header:** the title keeps one position on every tab (`header_title_offset`); the date or range sits under it. Coach is one transparent 48dp icon button on all tabs.

## Seven concerns → implemented structure (history, before the four tabs)

1. **Long Profile:** identity, Personal details, one read-only training summary and a labeled gear Settings action. Photo editing reaches the same Personal details destination. About/sign-out/preferences/connections leave Profile.
2. **Out-of-place Google CTA:** provider status and linking now live inside Settings → Account & security → Sign-in methods. The Google mark remains unmodified. Login/Register retain their branded Continue with Google button.
3. **Global history:** the shared main header no longer has a history action. Progress → Sessions is the canonical completed log. Today’s completed summary may open that same record, never a duplicate database.
4. **Explanations crowd analytics:** counting rules, reference definitions and estimate basis are in contextual sheets. Cards retain metric, unit, date/value and concise baseline/empty/conflict state.
5. **Filters disappear:** aggregation and selected range are fixed above the Progress scroll body. They remain usable after scrolling and persist in one account-scoped filter source. Large-font summary cards stack rather than splitting digits in narrow columns.
6. **Training/gym editors in Profile:** Plan owns Program / Training strategy, the exact day/exercise prescription, exclusions and Gyms. Selection and equipment editing are distinct actions. Template edits preserve active snapshots and lock the explicitly edited custom plan.
7. **Today exercise list dominates:** readiness and nutrition precede the workout hero; daily statistics and at most two preview exercises follow. Active quick logging opens the same set sheet/session in Workout. Completed Today offers View summary, with Start another workout separate and explicit.

## Tokens, type and spacing

Canonical resources: `values/colors.xml`, `dimens.xml`, `styles.xml`, state lists in `res/color`, and product copy in `values/structure.xml` plus existing strings/plurals.

| Role | Value |
|---|---|
| Background | #101214 |
| Surface / sheets | #191C20 / #23272C |
| Main / supporting / muted | #F3F4F2 / #A7ACB1 / #969CA2 |
| Muted lime / text on lime | #BCDD62 / #141A06 |
| Info / warning / error | #8ABEFF / #F2C66D / #FF8A8A |
| Meaningful input outline | #75828C |

16dp gutters, 16dp card padding, 28dp section gaps and a 4dp scale. Controls approximately 10dp corners, groups 16dp and hero 20dp. Primary buttons have approximately 52dp minimum height; secondary/icon/step controls at least 48dp. Content can grow; sheets scroll with the IME. No fake status bar or phone frame is drawn.

Geist 1.200 (Vercel / basement.studio, SIL OFL; license: docs/GEIST-OFL.txt) replaced Inter, as static 400/500/600/700 files in res/font/geist_*.ttf. Weight scale: screen heading 26sp/700, hero title and workout name 24sp/700, timer and big numbers 36sp/700, chart value 30sp/700, section 18sp/600, card title 17sp/600, row label 16sp/500, button 15sp/600, body 15sp/400, secondary 14sp/400, status label 13sp/600, tab labels 12sp/500–600. Geist has no Hebrew glyphs, so Hebrew falls back to the system font; ×, en/em dash, minus and tabular figures (tnum) are in the font. Tabular numerals are requested for metrics. Google Sans is used for Google entry, with docs/GOOGLE-SANS-OFL.txt. No Hebrew or other new translation is claimed; English resources are supplied and the app follows system language fallback.

Use lime for primary action, selected state and restrained structural accents. Secondary/rest utility controls use neutral surfaces. A slim rail is decorative, not a fabricated completion measurement. Disabled, focused and pressed controls use the existing state lists/native feedback. Errors and missing data are expressed in text, not color alone. Normal text must exceed 4.5:1 and meaningful input outlines 3:1.

## Reusable components and behavior

| Component | Native mapping | Behavior |
|---|---|---|
| Primary/secondary actions | Button.Primary / Secondary + PageUi.action | Stable width, native press/focus feedback, explicit primary role; 48dp+ targets |
| Navigation/settings row | Rows.add | One destination/action; separate gym-select and edit-equipment controls |
| Icon button | Button.Icon | 48dp target, 20–24dp art, action-specific accessible name |
| Auth fields/errors/progress | Input + TextInputEditText, authNotice / authProgress | Autofill, password toggle, reserved error support, stable button footprint, shared busy guard |
| Google entry | Button.Google / official G / Google Sans | White branded surface, no lime logo or brand recoloring; cancellation restores form |
| Workout hero | Card.Hero | Actual ready/active/completed state, one primary action, compact selected-gym/set context |
| Daily summaries | Compact stacked cards | Score/status rather than fake zero; full diary/check-in/details on demand |
| Day of the plan | `PlanFragment`, `PlanDayActivity` | NEXT indicates program order, not calendar advancement. Reorder has button alternatives. |
| Set editor | Existing sheet_set, shared WorkoutActivity path | Same session and editor from Today/full Workout, numeric inputs/IME, explicit Save, guarded stable operation ID |
| Current rest | RestEditor | Remaining time, scope, ±15, Pause/Resume, exact total, optional session override, explicit template save |
| Metric explanation | MetricSheet | Solid surface, title/body/relevant action/Close, bounded width, native Back/swipe dismissal and lifecycle cleanup |
| Progress controls | Fixed vertical control area above NestedScrollView | Independent Daily/Weekly and range, no translationY tricks or scroll-driven selection |
| Strength/baseline | LineChartView / dated textual baseline | Actual date spacing, no chart for zero/one observation, no smoothing of sparse data |
| Recorded muscle volume | MuscleBarsView | Textual values, scaled/stacked at large fonts; no confident reference band without a configured target |
| Mini-player | Main layout child above bottom navigation | Reads the same rest/session state, no overlay over Save and no duplicate on full Workout |
| Session record | `HistoryPanel`, `SessionSheet` | Completed only, inherited period, existing record and delete behavior; filter/scroll state preserved |
| Sync review | SetConflictDialog | One logical set ID; prior/conflicting values are audit history, not extra performed sets |

## Rest model and scopes

Template precedence: explicit exercise override → old positive exercise rest → nullable day default → nullable program default → preserved device default, falling back to 120s if never configured. Null means inherit; zero is explicitly No rest. No per-set transition editor was invented where the model has none.

Program settings apply to future sessions. An active Workout owns a detached gym snapshot and resolved prescriptions. Current rest changes do not rewrite templates. The explicit today checkbox changes only future rests for that exercise in this session. Save to plan is separately confirmed and guarded against a changed source revision/day.

RestClock persists owner session/set/exercise, remaining-at-anchor, total, pause state, elapsed history, monotonic anchor, wall anchor and boot count. ±15 adjusts remaining. Exact total preserves all elapsed rest, including time beyond the prior deadline. Pause does not pause the workout. Reboot recovery uses wall time; an ambiguous backward clock completes rest conservatively. UI polls projections, not a decrementing UI counter. One alert host may run for a user-started rest; opening Today itself starts no timer or provider read. Notification denial does not invalidate the saved set/deadline. Android may suppress/delay alerts; they are not guaranteed.

Undo stops only the newest set’s owned interval. An older replaced interval is never revived. Editing old sets does not start rest. Completion/discard clears timer state and notifications.

## Data, retries and conflicts

AppData is the screen projection. A UID-scoped local journal synchronously acknowledges a session write before Set saved on this device. Firestore synchronization uses transactions merging stable set IDs and value ancestry. Independent additions are retained once; deletion tombstones suppress stale replays. Earlier edit values are retained outside performed-set counts. Conflicting edits require explicit review; conflicting strength observations do not create a confident trend. A late acknowledgement cannot clear a newer queued local version or update another user’s journal. Pending writes retry on reconnect/foreground/load without a new periodic job.

An open configuration screen holds its loaded profile snapshot so an older asynchronous refresh cannot replace the objects being edited. Source readers reject results for a previous authenticated UID. No tokens, passwords or keys are written to logs.

Weights remain kg in storage. kg/lb is presentation/input conversion in the shared model. Merely switching units never changes a stored weight. Re-saving an unchanged rounded display value retains its original exact canonical weight. An open set draft retains the unit in which it was entered. Existing explicitly kg-labeled nutrition/body/plate details retain their stated units.

## Progress semantics

ProgressFilters stores range, aggregation and exercise in one account scope; default 4 weeks + Daily. Today can select its exact day. Summaries, charts, muscle counts and Sessions share completed-only local-date filtering. Daily/Weekly changes grouping, not timestamps or range. Locale supplies the existing week start; no hidden second calendar definition is introduced.

Sets and volume are additive. Strength uses the best valid result in a day/week, not a sum or an average with missing points as zeros. The partial current week is not presented as a confirmed decline. A one-point baseline is dated and labeled. Zero-weight records of weighted exercises are not mislabeled as kg strength estimates; their original logs remain. The inherited Epley formula and readiness/nutrition calculations are not rewritten. Reference origin and fractional muscle contributions are explained on demand; undefined target bands are omitted.

## Connections and identity

Watch, Scale and Food diary have pages of their own. Body and nutrition runtime permission arrays remain separate. Health Connect is the actual supported transport on Android 14+; registered selections alone do not prove connection. Nutrition permits manual entry or an actually received source. Imports replace manual totals for a selected day/source rather than summing sources. Permissions can be managed by the OS without silently revoking another category.

Only verified documented nutrition examples are advertised (Cronometer/MyFitnessPal); any genuinely received Health Connect source can still be selected. Official references: https://support.cronometer.com/hc/en-us/articles/22731903751316-Health-Connect and https://support.myfitnesspal.com/hc/en-us/articles/49553147148685-The-difference-between-Google-Health-Fitbit-and-Health-Connect . Their available fields vary; the app shows fields actually received. AI status comes from its existing connection-test state, not merely a saved key.

Google authenticates LiftLogic only. Linking uses currentUser.linkWithCredential and preserves UID. No email-based account merging or unrelated authorization scopes. Live OAuth remains dependent on the real console configuration described in the README.

## Research, resources and licensing

Foundation: https://developer.android.com/design/ui/mobile ; accessibility: https://developer.android.com/design/ui/mobile/guides/foundations/accessibility ; native sheets: https://developer.android.com/reference/com/google/android/material/bottomsheet/BottomSheetDialogFragment ; scrolling: https://developer.android.com/reference/com/google/android/material/appbar/AppBarLayout ; monotonic time: https://developer.android.com/reference/android/os/SystemClock ; disclosure: https://www.nngroup.com/articles/progressive-disclosure/ . Structural decisions follow this product request, not a claim of universal scientific validity.

Official Figma resources https://www.figma.com/@androiddesign and https://www.figma.com/community/file/1035203688168086460/material-3-design-kit were inaccessible in the available browsing environment. No Figma artifact or asset import is claimed; this is a Markdown implementation specification. No additional Figma resource or purchased kit was used.

Google mark: https://developers.google.com/static/identity/images/g-logo.png , used under https://developers.google.com/identity/branding-guidelines (brand usage rules, not unrestricted asset licensing). Fonts: Geist from the npm package geist@1.3.1 (dist/fonts/geist-sans) and Google Sans from google/fonts, both under SIL OFL, licenses included. Native Material widgets use the existing dependency. The settings vector is repository-native artwork; no stock fitness imagery was introduced.

## Verification boundary

What still has to be checked on a phone is in docs/TEST_PLAN.md. XML parsing or compilation is not counted as visual verification. Local emulator authentication is not proof of genuine Google OAuth. No claim of a completed translation, all-device accessibility audit or guaranteed background alerts is made.
