# MyPriority

Android application for priority calls and messages from selected contacts.

## Current development state

The repository contains an Android prototype with the following implemented foundations:

- Independent Android application ID: `com.mypriority.app`
- Custom flat care-inspired launcher icon and monochrome status-bar icon
- Dark graphite interface with cold cyan accents
- Local priority-contact list
- Main MyPriority ON/OFF switch; OFF stops the monitoring service
- Boot receiver starts monitoring only when the saved master switch is ON
- Incoming-call state monitoring through Android telephony broadcasts
- Temporary alarm-stream volume increase and optional temporary DND override
- Restoration of the previous alarm volume and DND filter after the call
- Recovery of a persisted audio override after service restart
- SMS notification listener for Google Messages, Samsung Messages and common AOSP SMS packages
- Sender matching against saved priority contacts by phone number or exact contact name
- Separate SMS alert with a short timeout and duplicate-notification suppression
- Quiet, low-importance foreground-service notification using a custom monochrome icon
- GitHub Actions build workflow and basic phone-number matching tests

SMS alerts require the user to enable Android Notification Access for MyPriority and turn on the SMS switch in the app. Notification formats vary by device and SMS app; sender matching must be validated on real devices. At this stage the listener intentionally does not inspect notifications from unrelated messaging apps.

## Important Android limitations

Phone-number availability in telephony broadcasts varies by Android version, permissions, carrier, and device firmware. Access to call-log data may be restricted by Android installation and distribution policies. DND override requires the user to grant Notification Policy Access in system settings. Without that access, MyPriority cannot guarantee that a priority alert will sound through every DND configuration.

The current SMS implementation supports common SMS notification packages. Telegram, WhatsApp, MAX, VK Messenger, per-contact profiles, schedules, widget controls, and per-contact sounds remain future work. Android requires an ongoing foreground-service notification while the call monitor runs; MyPriority keeps it silent and minimal, but the system may still show it.

## Build

The project uses Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, JDK 17, and Android SDK 35.

Run `gradle testDebugUnitTest assembleDebug`.

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk` (the debug variant uses the `.debug` application ID suffix).

## License and attribution

MyPriority incorporates and adapts code from [SOS Ring](https://github.com/JackRushante/SOSRing), distributed under GNU GPL version 3 or later. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Derivative code and redistribution must comply with GPL-3.0-or-later.


## Telegram account synchronization

MyPriority can synchronize the existing Telegram chat list through TDLib instead of waiting for a notification to discover a conversation.

On first use:
1. Open the Telegram section in MyPriority and tap **Подключить Telegram**.
2. Create an application at https://my.telegram.org and enter its `api_id` and `api_hash` in the app.
3. Complete Telegram's phone, code, and (if enabled) two-step verification prompts.
4. MyPriority imports chats from the main and archived lists. Choose which chats may trigger priority alerts.
5. The notification listener keeps the TDLib session active in the background when Android keeps notification access connected; the app also resumes synchronization when opened.

Telegram API credentials are entered on the device. The API hash is encrypted with Android Keystore. TDLib session files and the selected chat list remain in the app's private storage; MyPriority does not send them to a project server.

The Telegram feature uses the community Android packaging of TDLib documented in `THIRD_PARTY_NOTICES.md`. Secret chats are not included in the synchronized cloud chat lists.
