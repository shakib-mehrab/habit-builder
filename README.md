# Habit Builder

Build your habit, one brick a day.

A small native Android app. Choose what to do, at which times, and for how many days. The app reminds you before, at and after each time, and every day you keep adds a brick to that habit's wall. When the plan ends, archive the habit, extend it, or start again.

It works fully offline. No account is needed.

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
| Screens and hand-drawn controls | `ui/` |

One system alarm is set at a time, for the next reminder of any habit. When it fires, everything due is shown and the following one is set. It is set again after a reboot, an app update or a clock change.

The font is Familjen Grotesk, under the licence in `FONT-LICENSE.txt`.

## Not built yet

Google sign-in and MongoDB backup. The app will talk to a small API that holds the database password. The password must never be inside the app, because anyone can unpack an APK and read it.
