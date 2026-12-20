# SubTrack

SubTrack is an Android subscription and payment tracker designed for small groups.

## Planned features

- Manage multiple reusable subscription types.
- Track each member's payments independently for each subscription.
- Record payment amount, duration covered, and actual payment date.
- Extend early renewals from the existing coverage expiry date.
- Dashboard for paid, due soon, overdue, collections, and outstanding amounts.
- Local/offline-first data storage with backup and restore.
- Payment reminders scheduled for 9:00 AM, three days before the due date and on the due date.
- Duplicate-entry protection and reminder rescheduling after device restart.

## Project status

The repository is being populated from the current Android Studio source snapshot. The source has not yet been verified by a successful Android build or device test, so treat it as an early development build rather than a production release.

## Build

Open the Android project in Android Studio and allow Gradle sync to complete. This source snapshot does not include Gradle wrapper scripts; add a wrapper before relying on command-line or CI builds.

## License

No license has been selected yet. All rights reserved unless a license is added in a later commit.

## Automated build

GitHub Actions builds a debug APK on pushes to `main` and pull requests. The APK is uploaded as a workflow artifact when the build succeeds.
