# Habit Builder

Build your habit, one brick a day.

A small native Android app. Choose what to do, at which times, and for how many days. The app reminds you before, at and after each time, and every day you keep adds a brick to that habit's wall. When the plan ends, archive the habit, extend it, or start again.

It works fully offline. No account is needed; signing in only adds a backup.

## Download

**[Download the app](https://github.com/shakib-mehrab/habit-builder/releases/latest/download/habit-builder.apk)** (Android 8 or newer)

1. Open the link on your phone and open the downloaded file.
2. Android asks once whether your browser may install apps. Allow it, go back, and tap **Install**.
3. Google Play Protect may offer to scan the app, because it does not come from the Play Store. Let it scan.

New versions appear inside the app, on the Today screen or under **Settings**.

## Run it on a phone

1. Connect the phone by USB with USB debugging on.
2. In VS Code, open this folder, right-click `scripts/phone.ps1` and choose **Run Code** or **Run in Terminal**.

From a terminal:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\phone.ps1
```

Tools live in `D:\dev` (`jdk-17`, `android-sdk`, `gradle-home`, `platform-tools`). Android Studio is not needed.

## Test the timing rules

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Set `JAVA_HOME` to `D:\dev\jdk-17` and `GRADLE_USER_HOME` to `D:\dev\gradle-home` first, as `phone.ps1` does.

## How it is put together

| Part | Where |
| --- | --- |
| Habits, times, marks, walls | `data/Model.kt` |
| Storage on the phone (SQLite, one JSON document per habit) | `data/Store.kt` |
| Which reminder is next, with no Android code | `remind/Planner.kt` |
| System alarms and notifications | `remind/Reminders.kt` |
| Home screen widget | `Widget.kt` |
| Optional backup: what moves where, and the network calls | `backup/Sync.kt`, `backup/Cloud.kt` |
| Updates from GitHub | `update/` |
| Screens and hand-drawn controls | `ui/` |
| Backup service (Vercel functions, MongoDB) | `server/` |

One system alarm is set at a time, for the next reminder of any habit. When it fires, everything due is shown and the following one is set. It is set again after a reboot, an app update or a clock change.

The font is Familjen Grotesk, under the licence in `FONT-LICENSE.txt`.

## Rules worth knowing

- **Fading reminders:** after 7 full days in a row the app offers to drop the earliest reminder. Two shaky days within a week bring them all back.
- **Made-up days:** a missed day can be filled later. It counts for the wall and the streak, keeps a crack, and does not count towards fading.
- **Editing times:** changes apply from today. Earlier days keep the times they had.
- **Backup:** if the phone and the backup both changed, the app asks which to keep. It never overwrites silently.

## Publish a new version

Commit your work, then run this. It tests, builds, signs and publishes; installed apps then offer the update.

```powershell
powershell -ExecutionPolicy Bypass -File scripts\release.ps1 -Version 1.1.0 -Notes "What is new"
```

The signing key is expected in `keys/`, which Git ignores, so it is not in this repository. Every update must be signed with the same key, so it needs a safe second copy.

## Switch on backup

The Backup section stays hidden until `habit.backupUrl` in `gradle.properties` is filled in.

1. **MongoDB Atlas:** create a free cluster and a database user, allow access from anywhere (Vercel has no fixed address), and copy the connection string.
2. **Vercel:** import the GitHub repository, set the root directory to `server`, and add the connection string as `MONGODB_URI`. It is secret and belongs only there.
3. Set `habit.backupUrl` to the Vercel address, without a slash at the end.

People sign in with an email and password. Emails are not verified and there is no reset email: a phone that is still signed in can set a new password.

## Try backup without a database

```powershell
pnpm --dir server fake
```

Then run `adb reverse tcp:8787 tcp:8787` and build with `-Phabit.suffix=.lab -Phabit.backupUrl=http://127.0.0.1:8787`. This makes a second app next to the real one. Server tests: `pnpm --dir server test`.
