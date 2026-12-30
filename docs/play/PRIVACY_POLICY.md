# LiftLogic privacy policy

*Draft. Before publishing, the owner fills in the two places marked with [ ] and puts this page on a public address.*

Last change: 30 December 2026
Contact: [ email of the owner ]

LiftLogic is an app for strength training. It plans workouts, suggests weights and keeps your training history. This page says what it stores, where, and who else gets any of it.

In short: there are no ads, no advertising ids, no analytics and no sale of data. Your records are in your own account. Health Connect readings stay on your phone.

## What is saved in your account

The account is kept in Google Firebase (Firebase Authentication and Cloud Firestore). Only you can read these records, except for the group table described below.

- **Sign-in:** your email address and name. A password goes to Firebase Authentication and the app does not keep it. If you use Google, Firebase receives your Google account id, name and email.
- **Training:** your plan and its older versions, the first and the last day of a pause (the app does not ask why), workouts, sets, weights, repetitions, effort, notes on sets and on exercises, rest times, exercises you excluded or added, gyms and strength records.
- **About you, if you type it:** year of birth, height, body weight, goals and activity level.
- **Your day, if you type it:** energy, fatigue, stress, sore or painful places and a note about them, whether you are ill or have a warning symptom, sleep length, body weight, calories, protein, carbohydrates and fat.
- **Body measurements you type.** A note on a measurement stays on the phone. When you delete a measurement, its number is erased. An empty mark with its date and kind stays until you delete the account, so that your other phones delete it too.
- **Readiness score of the day.** It is one number worked out on the phone. If you connected Health Connect, sleep, resting heart rate and heart rate variability are part of the calculation. The readings themselves are not saved in the account.

- **Settings:** units, rest time, the formula for energy needs, targets for food, and which AI provider you allowed to receive which kinds of data.

## What stays on your phone

- Everything read from Health Connect.
- Your profile photo.
- The chat with the coach.
- Your own key of an AI provider, encrypted with a key from Android Keystore.

Android does not copy these files to a backup or to a new phone.

## Health Connect

The app reads only what you allow and only while you use it:

| Data | Used for |
|---|---|
| Sleep, resting heart rate, heart rate variability | The readiness score |
| Nutrition | Daily totals of the food app you choose |
| Weight, body fat, lean body mass | Your measurements chart |
| Heart rate | The average and the highest value of a workout. It has its own switch |
| Exercise | Runs and other activities of other apps in your workout history. It has its own switch |

The app writes one thing, and only after you turn on "Share my workouts": the name, the start and the end of the workouts you finish. Other apps that you allow in Health Connect can read them. Turn the switch off to stop, and tap "Remove shared workouts" to take them out again.

Health Connect readings are not sent to an AI provider, not used for ads and not given to anyone. You can take the permission back at any time in the settings of Health Connect.

## The AI coach

The coach works only after you turn it on. Before that the app shows what will be sent and to whom, and you choose the kinds of data: training, check-in, typed measurements, typed food and typed sleep. Your question is sent too.

- **Built-in coach:** the request goes to Google Gemini through Firebase AI Logic.
- **Your own key:** the request goes straight from your phone to the provider you chose: Anthropic, OpenAI, Google, OpenRouter or a server whose address you typed. That provider's own privacy policy applies.

Health Connect readings, the readiness score, notes and details of symptoms are not added to a request. What you write in a question yourself is sent as you wrote it.

## Groups

If you join a group, its members see your name, how many workouts of your plan you planned and finished this week and in percent, the number of sets, and when that was updated. The total weight you lifted this week is stored in the same row, because older versions of the app still show it. They do not see workouts, measurements or check-ins. Leaving the group removes your row.

## Voice and camera

If you enter a set by voice, the speech recognition app of your phone listens and gives LiftLogic the text. LiftLogic does not record sound. The camera or gallery is used only for the profile photo, when you choose it.

## Protection against abuse

Firebase App Check with Google Play Integrity checks that requests come from the real app. For this Google receives technical information about the app and the device.

## Crash reports

If the app stops or freezes, a report about it stays on your phone. The app asks you once whether to send it. Nothing is sent unless you say yes there or turn on "Send crash reports" in Your data. The switch is off at first, and you can turn it off at any time.

- **What is in a report:** the place in the code, the kind of error, the phone model, its free memory and storage, the versions of Android and of the app, the time, and a random number of this installation. With the switch on, that number and the phone model are also sent when you open the app, to count how often it works without a crash.
- **What is not in it:** your name, email or account id, workouts, measurements, check-ins, Health Connect readings, notes, questions to the coach, and the text of an error message, because such a text could hold something you typed.
- **Who receives it:** Google, through Firebase Crashlytics, for the developer of LiftLogic. Google keeps reports for a limited time according to its terms.

"Not now", and deleting the account, erase the reports that were not sent.

## How long it is kept, and how to delete it

Records are kept while you have an account.

- **Take a copy:** Account > Your data. You get a CSV or JSON file.
- **Weekly copy:** off at first. If you turn it on, the app writes both files into the folder you choose. They are not encrypted. If the folder belongs to another app, for example a cloud drive, that app receives them. The app deletes only its own older copies. Signing out or deleting the account stops the copies, and the files that are already there stay until you delete them.
- **Delete the account:** the same page. The account, its records, your row in a group, groups you created and the copy on this phone are removed. This cannot be undone.
- **Without the app:** [ address of a web page or form for deletion requests ].

Firebase may keep technical logs and backup copies for a limited time according to Google's terms.

## Age

LiftLogic is not made for children under 13.

## Not medical advice

LiftLogic gives general training information. It does not diagnose or treat anything.

## Changes

If the app starts to use data in a new way, this page and its date change first.
