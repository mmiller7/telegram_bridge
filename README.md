# Telegram AA Bridge

A small Android app that bridges **Telegram notifications** into **Android Auto** without
modifying, re-signing, or re-patching Telegram.

> **Unofficial.** Not affiliated with, endorsed by, or sponsored by Telegram Messenger LLP,
> Telegram FZ-LLC, Google LLC, or Android Auto. “Telegram” and “Android Auto” are trademarks
> of their respective owners. Use at your own risk; the app requires notification access
> and can read notification content. It has no INTERNET permission. See
> [`DISCLAIMER.md`](DISCLAIMER.md) and [`ATTRIBUTIONS.md`](ATTRIBUTIONS.md).
>
> **AI-assisted development:** Implemented and built with assistance from **DeepSeek V4.1
> Flash** (model `deepseek-v4.1-flash`) via **OpenCode**. The author installed and tested the
> result on a Samsung S23 / Android 17. The author did not review the source or perform the
> build.

- Package: `dev.matthew.aamessagebridge`
- Version: 0.9 (versionCode 9)
- APK: `Telegram-AA-Bridge-v0.9.apk` (1.7 MB)
- SHA-256: `5d62efba429d39caed9c1d423cf0b848ab2bbf6c1696e0168f30884c12aa290d`
- Min Android: 8.0 (API 26) recommended; APK minSdk is 23

No root. No Telegram modification. Official Telegram keeps working and keeps receiving
Play Store updates.

**For rebuild instructions, architecture, Telegram/AA contracts, and the full handoff, see
[`HANDOFF.md`](HANDOFF.md).** For a fresh VM boot (Git's global config is ephemeral), see
[`FRESH-VM.md`](FRESH-VM.md) and run `bash tools/setup-git.sh`.

## v0.9

- Reply targets are now kept per **stable conversation key** and are not discarded when
  Android Auto triggers mark-as-read or Telegram updates/removes its notification. A reply
  always uses the latest Telegram reply action for that conversation.
- Old Telegram removals cannot cancel a newer mirror for the same chat.
- Stale mirrors are reconciled on listener reconnect (cancel-all, then re-read active
  notifications).
- Dismissing the car copy now relays Telegram's delete intent and removes Telegram's
  notification from the phone, then clears the bridge copy.
- Failure/status notifications (“notification no longer active”, “Reply sent”) auto-clear
  after 6 seconds instead of staying in the shade.

Tested by the author on Samsung S23 / Android 17 against Telegram 13.4.6: real-time message
mirroring, reply from the car, tap-to-mark-read (which dismisses the phone notification), and
**read-then-reply** — replying still works after the phone notification has already been
marked read and dismissed. Car-side swipe-dismiss remains AA-local, as documented above.

## v0.7

- The test notification now uses **Telegram AA Bridge** as its sender/title (the message
  body already says it is a test). Real Telegram messages still show the actual
  sender/group name.
- Tested by the author on Samsung S23 / Android 17: the car's reply produced
  **Test reply received — This is a test.** on the phone.

## v0.6

- Status screen now reports **Android Auto's own notification access** and the number of
  active bridge notifications, and has an **Android Auto notification settings** shortcut.
  If AA does not have notification access, no app's notifications can reach the car.
- Mirrors now match the notification shape used by working AA forwarders: `MessagingStyle`
  only, no content title/text/category, post-time `when`, large icon always, and both
  reply/mark-read actions invisible. Conversation title is set only for groups.
- The test notification now always includes a reply action, so a car reply produces
  **Test reply received** on the phone.
- Reply remains real: the car reply is injected into Telegram's own reply `PendingIntent`.
- Samsung/Android 17 note: check **Modes and Routines → Driving mode** does not suppress
  notifications, and keep the “Car message copies” channel at high importance with sound.

## v0.4

Display name is **Telegram AA Bridge** (renamed from “Telegram AA Shim”, originally
“Messages for Auto”). The package (`dev.matthew.aamessagebridge`) and signing key are
unchanged, so later versions install over earlier ones with no uninstall.

## v0.2 fix: why v0.1 showed nothing in the car

v0.1 forwarded notifications correctly (the phone showed the copies), but Android Auto's
messaging view said "No new messages during this drive". AA does not accept a
`MessagingStyle` notification with only a reply action. Its messaging contract requires:

- a reply action with `SEMANTIC_ACTION_REPLY` and `setShowsUserInterface(false)`
- a **mark-as-read action** with `SEMANTIC_ACTION_MARK_AS_READ` and
  `setShowsUserInterface(false)`
- a real alert rather than a silent notification (v0.1's channel was silent, which AA may ignore)

v0.2 adds the invisible mark-as-read action, relays taps to Telegram's own
mark-as-read action, adds the semantic flags, copies the conversation image, and uses a
sound-enabled channel (`bridge_messages_v2`; the old silent channel is deleted).

## What it does

1. Telegram posts a notification (the same alert you already see on the phone).
2. `BridgeListener` (`NotificationListenerService`) reads it.
3. **Only while Android Auto is connected**, the bridge re-posts the message as its own
   `MessagingStyle` notification, with the manifest metadata that makes Android Auto
   display it.
4. The head unit shows the message. If Telegram's notification had a reply action, the
   car gets a Reply action too.
5. A reply typed/spoken in the car is injected into **Telegram's own notification reply
   `PendingIntent`**, so Telegram sends the message and marks the chat read.
6. When Android Auto disconnects, the bridge cancels **all** of its own notifications,
   clears reply state, and cancels its cleanup alarm.

On connection, currently active Telegram notifications are mirrored too, so unread items
already in the notification bar are visible in the car.

### No content filters

Every notification Telegram alerts on is mirrored. The only exclusions are structural,
not content-based:

- group-summary notifications (containers; the per-chat notifications are mirrored)
- ongoing / foreground-service notifications (not alert notifications)
- call notifications (not messages, and not reply-able through this path)

Muted chats behave exactly as Telegram behaves: if Telegram does not alert, the bridge
never sees it. There are no whitelists, keywords, or per-chat rules.

### Duplicate handling

While driving, the phone has both Telegram's notification and the bridge's copy. The car
only shows the bridge copy. On disconnect, `NotificationManager.cancelAll()` is called for
this app only; Telegram's own notifications are untouched. As a safety net, a 10-minute
inexact alarm re-checks the car state and cleans up if the disconnect broadcast was missed.
The app also clears copies on open when disconnected, and has a **Clear car copies now**
button.

## Why this avoids re-patching Telegram

The bridge is a separate app with its own package and signature. It depends only on
Android's public notification APIs and on Telegram continuing to post a standard
`MessagingStyle` notification with a mutable reply action — a contract that changes far
less often than Telegram's internal car code. Telegram can update through Play Store as
normal.

## Reply path (verified against Telegram 13.4.6 source)

- Telegram builds `NotificationCompat.MessagingStyle` notifications.
- The reply action uses `PendingIntent.FLAG_MUTABLE` and a `RemoteInput` with key
  `extra_voice_reply`.
- The bridge stores the action's `PendingIntent` + `RemoteInput[]`.
- On reply it calls `RemoteInput.addResultsToIntent(...)` followed by
  `PendingIntent.send(...)`, which is exactly what a notification-shade reply does.

If a future Telegram version removes the mutable reply action, the mirror still appears,
but without a Reply button until the bridge is updated.

## Requirements

- Android phone with Android Auto.
- Telegram installed with notifications enabled for the chats you want to see.
- Notification access granted to **Telegram AA Bridge**.
- **Notification access granted to Android Auto** — without it, AA cannot read any app's
  notifications, including the bridge's. Check the status screen.
- Sideloading: allow installing unknown apps, and enable Android Auto developer mode →
  **Unknown sources**.

## Install

1. Install the APK (same key as previous versions; no uninstall needed):
   ```bash
   adb install -r Telegram-AA-Bridge-v0.9.apk
   ```
   or copy it to the phone and tap it.
2. Open **Telegram AA Bridge**.
3. Tap **Notification access settings** and enable **Telegram AA Bridge**.
4. Tap **Allow notifications** (Android 13+).
5. Tap **Send test notification**; confirm it appears on the phone.
6. In Android Auto on the phone: open Settings, tap **Version** repeatedly to enable
   developer mode, then enable **Unknown sources**.
7. Connect to the car and confirm the test notification appears. Reply to it from the car;
   the phone should show **Test reply received**.
8. Send yourself a real Telegram message and repeat.

The status screen shows notification access, notification permission, and the raw Android
Auto state (`state=0` not connected, `1` native, `2` projection, `-1` provider unavailable).

## Car-side setup

- If the bridge does not appear, clear Android Auto's cache and reconnect, or reboot the
  head unit.
- In Android Auto settings, make sure message/notification display is enabled.
- If driving-mode/DND suppresses notifications, allow **Telegram AA Bridge**.
- The v0.2 channel **does** sound, because Android Auto may ignore silent notifications.
  That means Telegram and the bridge can each chime while driving. You can lower the
  “Car message copies” channel importance/sound in Android settings, but if AA stops
  showing the copies, restore it to high.
- Android Auto's own “read messages aloud” / Assistant can read the bridge notifications.
- Tapping the car notification triggers the bridge's mark-as-read action, which relays
  Telegram's own mark-as-read action when present, then removes the car copy.
- **Car-side swipe/dismiss is AA-local.** On many head units, dismissing from the car
  removes only the car copy; it does not dismiss the phone notification and does not fire
  the notification's `deleteIntent`. Android provides no callback for a car-only dismissal,
  so the bridge cannot relay it. Tapping (mark-as-read) or replying clears both sides.
  Dismissing the bridge copy on the phone does relay Telegram's delete intent while
  connected.

## Troubleshooting on Samsung / Android 17

Other apps working in AA means AA's notification pipeline is fine; the problem is specific
to this app. Check, in order:

1. **Android Auto per-app notification toggle**: AA Settings → Notifications → configure
   notifications → enable **Telegram AA Bridge**. This is separate from granting the app
   notification access and is easy to miss.
2. **AA developer mode → Unknown sources** must be on for a sideloaded app. (If the app
   appears in the car launcher, this is usually already on.)
3. **App channel**: the status line must show
   `Car channel: importance=4, sound=yes, blocked=false`. Use **Car channel settings** if not.
   AA may ignore silent/blocked notifications.
4. **Samsung Auto Blocker** (Settings → Security and privacy) can restrict sideloaded apps.
5. **Samsung Modes and Routines → Driving mode** can suppress notifications while driving.
6. **Both notification access grants**: Telegram AA Bridge *and* Android Auto. The status
   line reports both.
7. AA ignores notifications timestamped before the current drive; send a **fresh** message
   after connecting.

## Limitations

- The bridge sees only notifications Telegram posts; it cannot see muted/suppressed messages.
- History is limited to what is in Telegram's active notification (up to the last 6 messages
  per mirror) plus whatever is currently in the notification bar when connecting.
- Photos/voice notes appear as text placeholders (`[Media]`), not playable media.
- Telegram calls are not bridged.
- Notification content is sensitive; the app has **no INTERNET permission**, so it cannot
  send it anywhere. Still, only install a bridge you trust.
- The APK is self-signed; Play Protect may warn.
- Not tested on a real head unit in this environment — build and static manifest checks only.

## Permissions

- `POST_NOTIFICATIONS` (Android 13+)
- Notification listener access (`BIND_NOTIFICATION_LISTENER_SERVICE` on the service,
  granted by the user in system settings)
- No INTERNET, storage, contacts, location, or phone permissions.

## Fresh VM / share setup

The repo and its `.git` live on the vboxsf share and persist. The VM's home directory does
not, so `~/.gitconfig` is lost on reset and Git will report “dubious ownership.” After a
fresh boot:

```bash
cd telegram_bridge
bash tools/setup-git.sh
```

This restores the scoped `safe.directory` entry and `core.filemode=false`. See
[`FRESH-VM.md`](FRESH-VM.md) for the manual commands and an optional persistent
`GIT_CONFIG_GLOBAL` setup.

## Build

Requirements: JDK 17, Android SDK 36 + build-tools 36.0.0, Gradle 9.9.2 / AGP 9.5.2.
No NDK/CMake is needed.

Copy `local.properties.example` to `local.properties` and set `sdk.dir`, or export
`ANDROID_HOME`:

```bash
cp local.properties.example local.properties
# edit sdk.dir to your SDK path

export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME=/path/to/Android/Sdk
export GRADLE_USER_HOME=$HOME/.gradle
cd telegram_bridge
./gradlew --no-daemon --no-parallel --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=512m" \
  :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`.

Signing is optional. For a signed build, copy `keystore.properties.example` to
`keystore.properties`, generate your own key, and fill in the values. If
`keystore.properties` is absent, `assembleRelease` produces an unsigned APK.

**Never commit `keystore.properties` or `keystore/`.** They are excluded by `.gitignore`.
The maintainer's key must be kept private; if it is lost, installing a new build over an
existing one requires uninstall/reinstall. Release certificate SHA-1:
`93fafcc9ee0348d428ffca48e6417135fd57030b`.

## Files not included (generate these)

The folder is intentionally self-contained for source, but these files are either private
or generated. `.gitignore` excludes them from git:

| File | Why it is not committed | How to create it |
|---|---|---|
| `local.properties` | Machine-specific SDK path | `cp local.properties.example local.properties`, then set `sdk.dir` |
| `keystore.properties` | Contains signing passwords | `cp keystore.properties.example keystore.properties`, then fill in |
| `keystore/release.keystore` | Private signing key | `mkdir -p keystore && keytool -genkeypair -keystore keystore/release.keystore -alias bridge -keyalg RSA -keysize 2048 -validity 10000` |
| `build/`, `app/build/`, `.gradle/` | Generated by Gradle | Run the build command above |
| `*.log`, `photo_*.jpg`, `photo_*.png` | Build logs/screenshots | Not source; omit |
| other `*.apk` files | Build artifacts | The versioned `Telegram-AA-Bridge-v*.apk` is kept; other APKs are ignored |

If you do not want to sign a local build, skip `keystore.properties`; `assembleRelease`
will produce an unsigned APK. To update an existing installed copy, you must sign with the
same key that signed that copy.

After replacing the release APK, update its checksum:

```bash
sha256sum Telegram-AA-Bridge-v0.9.apk > SHA256SUMS
```

### Publishing notes

- Use `git add` (not GitHub's web upload) so `.gitignore` is honored. **Do not upload a zip
  of the whole folder** — it contains `keystore/` and `keystore.properties`. If you must use
  a zip, create it from tracked files only or move the signing material out first.
- Before pushing, confirm no secrets are tracked:
  ```bash
  git status --short
  git ls-files | grep -E '(^|/)keystore/|(^|/)keystore\.properties$|(^|/)local\.properties$|(^|/)build/|(^|/)\.gradle/' || true
  ```
- The versioned release APK is signed with the maintainer's private key; the key is not
  committed. You can commit the APK or attach it to a GitHub Release.
- Licensed under **Apache-2.0**. Keep `LICENSE`, `NOTICE`, `DISCLAIMER.md`, and
  `ATTRIBUTIONS.md`.

## Source layout

```
app/src/main/
  AndroidManifest.xml              notification listener, car metadata, receivers
  java/dev/matthew/aamessagebridge/
    BridgeApp.java                 channels + car-state watcher
    BridgeListener.java            reads Telegram notifications, re-posts mirrors
    BridgeNotifier.java            builds/cancels mirrors, actions, cleanup alarm
    BridgeStore.java               targets, stable keys, mirror/notification mapping
    ReplyReceiver.java             injects car reply into Telegram's PendingIntent
    MarkReadReceiver.java          relays Telegram's mark-as-read action
    DismissReceiver.java           relays Telegram's delete intent + cancels its notification
    CarState.java                  Android Auto connection state (content provider + fallback)
    CarConnectionReceiver.java     manifest receiver for AA connect/disconnect
    CleanupReceiver.java           safety-net disconnect cleanup
    Prefs.java                     mirrors-active flag
    MainActivity.java              setup/status/test UI
  res/values/strings.xml           app name and channel names
  res/drawable/                    icons
  res/xml/automotive_app_desc.xml  <uses name="notification"/>
```

## License

The original project code is licensed under the **Apache License, Version 2.0**. See
[`LICENSE`](LICENSE) and [`NOTICE`](NOTICE). Third-party components retain their own
licenses; see [`ATTRIBUTIONS.md`](ATTRIBUTIONS.md).

## Uninstall

Uninstall **Telegram AA Bridge**. Telegram is untouched. Revoke its notification access in
system settings if you want to remove that grant explicitly.
