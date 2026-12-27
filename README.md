# OmpathStudy for Android

One screen that shows www.ompathstudy.com, with Android's own tabs, file upload, camera, downloads, printing, sharing, reminders and offline page around it. Content changes appear by themselves; only changes to this code need a new app.

- `MainActivity` the screen and the messages from the website (`src/lib/phoneApp.ts` in the website is the other end)
- `Links` which addresses stay in the app
- `Reminder` the daily reminder

**Releasing:** raise `versionCode` and `versionName` in `app/build.gradle`, write `NEWS.md`, push to `main`, then run the "Android app" workflow with *publish* ticked. It is tested on two emulated phones first. After that, set `LATEST_APP` in the website so older apps offer the update.

The signing key is in the repository secrets. Without it, phones refuse updates: keep a copy somewhere safe.
