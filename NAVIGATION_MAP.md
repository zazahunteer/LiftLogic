# LiftLogic: screens and who owns the data

One rule: every function has one home, and the title of a screen is the name of the place that opened it.

`HubActivity` is gone. An old page name still works: `Places.of(context, page)` opens the new home of it, and a name nobody knows opens the account.

## Map

```
Sign in / Create account      Google first, email under it
First plan                    goal > days > time > the plan with pictures

Today                         one next step, this week, Food, How do you feel?, one tip at most
  workout card                > Workout > Result
    Choose another day        > a day of the plan, an empty workout, Pause the plan
    Less time today           > three shorter versions of the day
  a pause                     Train anyway, End the pause
  a day of this week          > Progress, History, on that day
  Food                        > Targets (top right) > Personal details; More
  How do you feel?            > Recovery

Plan
  a day                       > PlanDayActivity: order, sets, reps, rest, replace, remove, add
  This week by muscle, Strength records, Exercise library > an exercise
  Add to calendar             the calendar app of the phone
  Plan settings               goal, days, rest, Pause, who changes the plan
    More                      focus exercises, never suggest these, training block, plan history, new plan

Progress                      Strength | History | Body
  Strength                    > All exercises, Weeks and months, Records, Week and block review
  History                     month, list, activities of other apps
  Body                        Log weight, charts

Coach                         your week, three questions, the chat
  What is sent?               > Coach settings

Account (the round photo)
  You                         Personal details, Friends, Your data
  App                         units, language, Reminders and sound, Tips, About
  Connections                 Google account, Watch, Scale, Food diary, calendar, Other services
  Coach settings              who answers, key, limits
```

## Every function, its home and its data

| Function | Home | Also opened from | Where the data is |
|---|---|---|---|
| Start, continue, log, finish | Today > `WorkoutActivity` | the bar above the tabs, the widget, the rest notification | `AppData.activeWorkout`: one workout, one id, stable ids of sets |
| Result of a workout | `WorkoutResultActivity` | Today, "View summary" | the same finished workout |
| Rest timer | the workout, `RestPanel` | the bar above the tabs, notification, lock screen | `RestStore`, one clock |
| Replace an exercise | the workout, `QuickReplaceSheet` | All exercises: `ReplaceExerciseActivity`; the day of the plan | the workout, or the plan |
| Note of an exercise | `ExerciseNote` | the card in the workout, its menu, the page of the exercise | `UserProfile.exerciseNotes` |
| Warm-up, plates, superset, note of a set | the menu of an exercise in the workout | | the workout |
| A day of the plan | `PlanDayActivity` | Plan | `UserProfile.plan`, saved by `PlanStore` |
| Goal, days, time, rest, who changes the plan | `PlanSettingsActivity` | the first plan uses the same answers | `UserProfile` |
| Pause of the plan | `PlanPause`: Plan settings | Today > Choose another day, the card of a pause | `UserProfile.pauses`, asked through `PauseCalendar`; a copy for the reminder in `Prefs` |
| A shorter workout today | `ShortSheet` | Today, also on a day of rest | the workout alone: `Workout.shortMinutes` and its targets |
| Older plans | `PlanHistoryActivity` | | the plan revisions of the account |
| Training block | `TrainingBlockActivity` | Today shows the week of the block | `UserProfile.block` |
| Exercise: pictures, steps, muscles, my results | `ExerciseDetailActivity` | Plan, library, Progress, the workout | `ExerciseCatalog`, `ExerciseMedia`, `ProgressAnalytics` |
| Library, own exercises | `ExerciseLibraryActivity` | everywhere an exercise is chosen | `ExerciseCatalog`, `UserProfile.customExercises` |
| Strength | Progress > Strength | | `ProgressAnalytics` |
| Records, typed records | `RecordsActivity`, `StrengthRecordActivity` | Plan > Strength records | workouts and the strength records of the profile |
| Past workouts, delete with Undo | Progress > History, `SessionSheet` | a day on Today | finished workouts |
| Runs and other activities | Progress > History | | Health Connect, read when the list opens, never saved |
| Review of a week or a block | `WeekReviewActivity` | Coach, Progress > Strength | `PeriodReview`, at most one suggestion |
| A suggested change of the plan | `PlanChangeSheet` | the review, Coach | `PlanStore.accept`, saved like an edit by hand |
| Body weight and measurements | Progress > Body | Today when it is chosen, Food > More, Personal details | `BodyRepository` on the phone, typed values also in the account |
| Food of a day | `NutritionActivity` | Today | `DayLog.nutrition`, or one food app: they are never added together |
| Food targets | `FoodTargetsActivity` | Food > Targets | `UserProfile` |
| How do you feel?, sleep, pain | `CheckInActivity`, `ReadinessActivity` | Today | `DayLog`, Health Connect, `ReadinessEngine` |
| Urgent health notice | Today, first and not closable | Recovery | the answers of the day |
| Coach and its consent | Coach, `What is sent?` | | `AiStateStore`, `SharePolicy` |
| AI provider, key, limits | `MyAiActivity`, called Coach settings | Coach, Account | `AiStateStore`, `CredentialStore` |
| Name, photo, height, birth year, sleep target | `PersonalDetailsActivity` | the photo, Food > Targets | `UserProfile`, the photo is on the phone |
| Friends | `FriendsActivity` | Today for members of a group | the group in the account |
| Copy, import, delete the account | `YourDataActivity`, `ImportActivity` | | everything of the account |
| Weekly copy | Your data, `WeeklyCopy` | | the folder of the user; `BackupState` on the phone, for one account |
| Crash reports | Your data | one question after a crash | `CrashReports`, off at first |
| Muscles on a body | Progress > Strength, Weeks and months | | the numbers of the bars, `VolumeCalculator` |
| Reminders, weekly report, voice, widget | `RemindersActivity` | | `Prefs`, `ReminderScheduler`, `DailyCheckWorker` |
| Google and email sign-in | `SignInMethodsActivity` | | Firebase Authentication |
| Watch, scale, food app | `WatchActivity`, `ScaleActivity`, `FoodSourceActivity` | Recovery, Body, Food > More | `HealthAccess`, `HealthConnectReader`, `WatchReader` |
| Share my workouts | Connections | | `WorkoutSharing` writes to Health Connect |
| Why health data is read | `PermissionsRationaleActivity` | opened by Android itself | |

What can be connected and what can not: [docs/CONNECTIONS.md](docs/CONNECTIONS.md).

## Audit of non-screen and retained settings

- Prefs.rest_seconds: old value is retained as the app/device fallback. The old Profile +/- editor is removed. New program/day/exercise overrides use their canonical fields and do not reset this key.
- Prefs.training_days: reminder scheduling mirror only, refreshed from the profile, and Prefs.pauses the same way. It is not an independent schedule editor.
- asked_notifications, last_check_day, coach_report and coach_report_day: retained permission/cache bookkeeping, not new visible settings.
- Program revisions, source, start date and next plan index: existing metadata retained. Only explicit completion advances the program; opening Today, Plan or a record does not.
- Existing extraSets, customExercises, experience, sessionMinutes and revision/import metadata remain in their model and current coach/import ownership; no new independent store, import system or workout algorithm was created.
- Existing nutritionTargetsChangedAt, weightUpdatedAt, readiness algorithm/as-of/coverage and source timestamps remain bookkeeping attached to the original data.
- Existing AI consent, cooldown, monthly usage, token/cost ceilings, fallback consent, saved keys and chat use Coach settings and the encrypted account scope.
- Set type, note, session RPE, original timestamps/time zone and reasons remain part of the workout model. They are not reset by moving UI. Earlier set values are audit data, not duplicate sets.
- Opening Today no longer schedules periodic work or starts a rest service/read of every provider. Existing explicit reminders and boot recovery remain; existing previously scheduled daily-review work is not recreated by tab navigation.
- Photo files are scoped by account with migration of the existing signed-in production user's legacy file. Moving photo controls does not erase the photo.

## Rest resolution and execution invariants

No per-transition/set template was invented because that granularity is absent. Resolution is: explicit exercise override (zero means No rest) → legacy positive exercise rest → nullable day default → nullable program default → existing device/app default (120s when never configured). null differs from an intentional zero. The same catalog exercise in different days has separate prescriptions.

Workout captures gym and resolved prescriptions. Subsequent global edits cannot rewrite that active snapshot or old results. Existing legacy active workouts that lack snapshots capture available settings on first resume; their originally unrecorded prescriptions cannot be reconstructed retroactively.

Rest is one persisted state per account/session with owner set ID. UI and mini-player read it. ±15 changes remaining time. Total duration uses actual elapsed rest. Pause preserves remaining. Undo clears only its owned interval, never resurrecting a replaced rest. Completion/discard clears state and notifications. Monotonic elapsedRealtime is used within a boot; wall time is used for reboot recovery, with conservative completion when clock recovery is ambiguous. Alerts are best effort under Android policy.

## Periods and counting

- Strength, History and Body each have one row of choices at most. The period of a chart is one row that opens a sheet, and Strength, an exercise and the list of logged exercises share it (`ProgressFilters`).
- Weeks start on the first day of the week of the language. `VolumeActivity` shows whole weeks or months.
- Charts, totals and records read finished workouts only (`ProgressAnalytics`). Sets and weight are summed. Strength uses the best valid result of a day or week, never a sum, and a missing value is never a zero.
- Runs and other activities of other apps are listed in History and counted nowhere.
