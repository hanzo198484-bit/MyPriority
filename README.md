# MyPriority

Android application for priority calls and messages from selected contacts.

## Current development state

The repository contains the first Android application skeleton and an early priority-call prototype:

- Independent Android application ID: `com.mypriority.app`
- Dark graphite interface with cold cyan accents
- Local priority-contact list
- Incoming-call state monitoring through Android telephony broadcasts
- Temporary alarm-stream volume increase and optional temporary DND override
- Restoration of the previous alarm volume and DND filter after the call
- Recovery of a persisted audio override after service restart
- GitHub Actions build workflow and basic phone-number matching tests

This is an engineering prototype, not a release APK. Real-device validation is still required.

## Important Android limitations

Phone-number availability in telephony broadcasts varies by Android version, permissions, carrier, and device firmware. Access to call-log data may be restricted by Android installation and distribution policies. DND override requires the user to grant Notification Policy Access in system settings. Without that access, MyPriority cannot guarantee that a priority alert will sound through every DND configuration.

The current prototype is designed to validate priority-call behavior first. Message monitoring, profiles, per-contact sounds, and support for Telegram, WhatsApp, MAX, VK Messenger, and SMS are not implemented yet.

## Build

The project uses Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17, and Android SDK 35.

Run `gradle testDebugUnitTest assembleDebug`.

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk` (the debug variant uses the `.debug` application ID suffix).

## License and attribution

MyPriority incorporates and adapts code from [SOS Ring](https://github.com/JackRushante/SOSRing), distributed under GNU GPL version 3 or later. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Derivative code and redistribution must comply with GPL-3.0-or-later.
