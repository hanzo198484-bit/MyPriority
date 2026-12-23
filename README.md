# MyPriority

Android app for priority calls and messages from selected contacts.

MyPriority is being developed as a focused, privacy-first Android application. It aims to let selected people reach the user with an audible alert even when the phone is muted or Do Not Disturb is enabled, while restoring the phone's previous audio and interruption state afterward.

## Planned capabilities

- Priority contact allowlist
- Priority incoming-call alerts
- Priority message alerts for supported messaging apps and individual conversations where Android exposes enough information
- Separate call and message sound/volume settings
- Quiet schedules, profiles, and temporary pause
- Automatic restoration of the previous device state
- Local-first operation without mandatory account or cloud service

## Platform and limitations

Android restricts access to call state, notification content, audio routing, and Do Not Disturb policy. Some features require explicit user-granted permissions and may vary by Android version, device manufacturer, and messaging app. Support for each messaging app will be verified rather than assumed.

## Project status

Initial repository created. The implementation is being based on the open-source SOS Ring project and will be substantially adapted for MyPriority.

## License and attribution

The project incorporates and adapts code from [SOS Ring](https://github.com/JackRushante/SOSRing), distributed under GNU GPL version 3 or later. The applicable GPL notices and source-code obligations will be preserved for redistributed derivative code. See [LICENSE](LICENSE).

MyPriority's name, visual identity, and interface assets are being developed independently.
