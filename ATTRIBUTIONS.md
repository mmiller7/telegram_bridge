# Attributions and provenance

## This app's source

The Telegram AA Bridge app in this repository was written for this project. It does not
include or copy source files from the official Telegram Android app, NagramX, or AA
Notification Forwarder. Those projects were used as **behavioral/API references** for how
Android Auto messaging notifications and Telegram's reply actions work.

If any code is later found to be derived from one of those projects, the original project's
license applies to that portion.

## References

- **DrKLO/Telegram (official Telegram Android source)** — GPLv2.
  Used to understand Telegram's notification, reply, mark-as-read, and delete actions.
  https://github.com/DrKLO/Telegram

- **DrKLO/Telegram PR #2008** (rainman74) — the upstream Android Auto car-app fix and the
  notification/media-session behavior that informed this bridge.
  https://github.com/DrKLO/Telegram/pull/2008

- **risin42/NagramX** — `ec956e3` (“fix: Android Auto support”), co-authored by rainman74;
  referenced for the media-session integration.
  https://github.com/risin42/NagramX

- **ztNFny/AANotificationForwarder** — CC BY-NC 4.0.
  Used as a behavioral reference for the notification shape Android Auto accepts
  (MessagingStyle, invisible reply/mark-as-read actions, post-time `when`, large icon).
  No source files were copied into this project.
  https://github.com/ztNFny/AANotificationForwarder

## Libraries and build components

- **AndroidX Core** — Apache License 2.0.
  https://developer.android.com/jetpack/androidx

- **Gradle wrapper** (`gradlew`, `gradle/wrapper/*`) — Apache License 2.0.
  https://gradle.org/

- **Android Gradle Plugin** — Apache License 2.0.
  https://developer.android.com/build

- **Material Design icon path** used for the chat-bubble drawable — Apache License 2.0.
  https://fonts.google.com/icons

## Trademarks

“Telegram” is a trademark of Telegram Messenger LLP / Telegram FZ-LLC. “Android Auto”,
“Android”, and “Google Play” are trademarks of Google LLC. This project is unofficial and
is not affiliated with or endorsed by either company.

## AI assistance

The implementation and build were done with assistance from **DeepSeek V4.1 Flash** (model
`deepseek-v4.1-flash`) via **OpenCode**. The author installed and tested the result. The
author did not review the source or perform the build; no independent code review was
performed.

## Project license

The original project code is licensed under the **Apache License, Version 2.0**. See
[`LICENSE`](LICENSE) and [`NOTICE`](NOTICE).

Third-party components remain under their own licenses. If any portion is later found to be
derived from a differently licensed project, that portion remains under the original
project's license.
