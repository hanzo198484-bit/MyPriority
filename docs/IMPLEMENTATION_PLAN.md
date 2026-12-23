# MyPriority: implementation plan

## Product boundary

MyPriority focuses on priority calls and messages. The SOS Ring features unrelated to this product (location sharing, maps, peer-to-peer messaging, camera/QR workflows, remote push services, and update infrastructure) are not part of the planned application.

## Baseline reviewed

- Upstream: JackRushante/SOSRing
- Reviewed revision: 4571807316056e598e22c7adb85d2777b60a9dbf
- Upstream Android configuration: compile SDK 34, target SDK 34, min SDK 29, Java/Kotlin target 17.
- Upstream package/application ID: com.lorenzomarci.sosring. MyPriority must use its own namespace and application ID before the first installable build.
- The upstream call-monitor and notification-listener implementation are useful references, but they must be audited and adapted rather than copied wholesale.

## Planned application modules

1. **Call monitoring**
   - Detect incoming call state.
   - Match caller number against locally stored priority contacts.
   - Apply per-contact or per-profile alert rules.
   - Handle first-call and repeat-call policies.
   - Stop alerting when the call ends or is answered.

2. **Message monitoring**
   - Use Android NotificationListenerService with explicit user approval.
   - Identify supported messaging applications and conversation identifiers.
   - Bind a selected conversation to a contact, rather than treating every notification from an app as a priority message.
   - Reject group summaries and unrelated notifications where the source exposes enough metadata.
   - Treat support for Telegram, WhatsApp, MAX, VK Messenger, and SMS as separate compatibility targets. No app is considered supported until tested on real notifications.

3. **Audio override and restoration**
   - Save the relevant audio and interruption-policy state before an alert.
   - Play the priority alert through a suitable audio stream/channel.
   - Restore the saved state on every exit path: call ended, alert timeout, service stop, process recovery, or error.
   - Never persistently change the user's normal ringer mode.
   - Android's Do Not Disturb policy access is a special user-granted permission. Without it, bypassing DND cannot be guaranteed. When enabled, the app may need a temporary interruption-policy override and must restore the exact prior policy.

4. **Rules and local storage**
   - Priority contacts and conversation bindings.
   - Profiles and quiet schedules.
   - Separate call/message sound and volume settings.
   - Temporary pause and monitoring state.
   - No mandatory account, backend, or analytics.

5. **Interface**
   - Independent MyPriority identity and UI.
   - Dark graphite base, cold silver surfaces, restrained cyan/blue highlights.
   - Clear setup and permission states; no hidden permission assumptions.

## Compatibility and release gates

- Verify behavior on Android 10+ and specifically on the user's Samsung Galaxy A16.
- Verify call detection and number matching under current Android permission restrictions.
- Verify DND access granted/denied, silent mode, vibrate mode, Bluetooth/headphones, reboot, force-stop, and service recovery.
- Test each messaging app and individual-chat matching on real devices.
- Confirm audio state restoration after every test path.
- Audit all third-party dependencies and preserve GPL-3.0-or-later notices for derivative code.

## Immediate implementation sequence

1. Establish a clean MyPriority Android project with a new package/application ID.
2. Port only the call-monitoring, contact matching, audio override, and notification-listener pieces that are actually required.
3. Build and validate priority calls before adding message-app integrations.
4. Add messaging support incrementally, starting with Telegram, WhatsApp, and default SMS.
5. Investigate MAX and VK Messenger separately; do not claim support until proven.
