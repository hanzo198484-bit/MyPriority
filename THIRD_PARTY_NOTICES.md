# Third-party notices

## SOS Ring

MyPriority is being developed from and incorporates code from SOS Ring:

- Original project: https://github.com/JackRushante/SOSRing
- Original author shown in the upstream license: Lorenzo Marci
- License: GNU General Public License, version 3 or (at your option) any later version
- Upstream revision used for the initial technical review: 4571807316056e598e22c7adb85d2777b60a9dbf

Changes, additions, and independently created assets will be documented as development proceeds. Third-party dependencies and their licenses must also be audited before release.

## Telegram Database Library (TDLib)

Telegram account synchronization uses TDLib through the community-maintained Android distribution:

- Distribution: https://github.com/AkashPriyadarshii/tdlib-android
- Upstream library: https://github.com/tdlib/td
- Android artifacts: `io.github.tdlib-android:core` and `io.github.tdlib-android:ktx`
- TDLib native code and Java bindings: Boost Software License 1.0
- Kotlin wrapper: Apache License 2.0

The application connects directly to Telegram using shared application-level API credentials injected at build time from the maintainer's GitHub Actions secrets. These credentials identify the MyPriority app and are included in the distributed APK; they are not Telegram account credentials. Each user's authorization session remains local to that user's device. MyPriority does not operate a Telegram proxy or receive Telegram account credentials on a project server.
