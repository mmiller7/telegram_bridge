# Telegram AA Bridge — Handoff

## 1. What this is

A small Android app (`dev.matthew.aamessagebridge`) that mirrors **Telegram notifications**
to **Android Auto**, lets the driver reply from the car, and relays mark-as-read and
dismiss actions back to Telegram. Telegram itself is not modified and keeps updating from
the Play Store.

> **Unofficial / disclaimer:** Not affiliated with, endorsed by, or sponsored by Telegram
> Messenger LLP, Telegram FZ-LLC, Google LLC, or Android Auto. “Telegram” and “Android Auto”
> are trademarks of their respective owners. The app requires notification access and can
> read notification content; it has no INTERNET permission. See
> [`DISCLAIMER.md`](DISCLAIMER.md) and [`ATTRIBUTIONS.md`](ATTRIBUTIONS.md).
>
> **AI-assisted development:** Implemented and built with assistance from **DeepSeek V4.1
> Flash** (model `deepseek-v4.1-flash`) via **OpenCode**. The author installed and tested the
> result on a Samsung S23 / Android 17. The author did not review the source or perform the
> build.

- Current version: **0.9** (versionCode 9)
- APK: `Telegram-AA-Bridge-v0.9.apk` (1.7 MB, release-signed, non-debuggable)
- APK SHA-256: `5d62efba429d39caed9c1d423cf0b848ab2bbf6c1696e0168f30884c12aa290d`
- Package: `dev.matthew.aamessagebridge`
- Signing cert SHA-1: `93fafcc9ee0348d428ffca48e6417135fd57030b`
- minSdk 23, targetSdk/compileSdk 36
- License: **Apache-2.0** (see `LICENSE` and `NOTICE`)

Tested by the author on **Samsung S23 / Android 17** with **Telegram 13.4.6**. The build and
static checks were performed with AI assistance; the author did not review the source or
perform the build, and no independent code review was done.

- real-time Telegram message mirroring in Android Auto
- reply from the car (including voice/typed reply) sends through Telegram
- tap/mark-as-read clears the phone notification
- **read-then-reply** works even after the phone notification has been marked read/dismissed

Known Android Auto limitation: **swiping/dismissing a notification on the car is AA-local**;
it does not dismiss the phone notification. There is no public callback for a car-only
dismissal. Tap/read or reply clears both sides.

## 2. Project contents

```
telegram_bridge/
├── Telegram-AA-Bridge-v0.9.apk     release APK
├── README.md                       user/install/behavior overview
├── TESTING.md                      phone + car test checklist
├── HANDOFF.md                      this document
├── app/
│   ├── build.gradle                app module, signing, SDK/version settings
│   └── src/main/
│       ├── AndroidManifest.xml     listener service, receivers, AA metadata
│       ├── java/dev/matthew/aamessagebridge/
│       │   ├── BridgeApp.java              Application: channels + car-state watcher
│       │   ├── BridgeListener.java         reads Telegram notifications, posts mirrors
│       │   ├── BridgeNotifier.java         builds/cancels mirrors, actions, cleanup alarm
│       │   ├── BridgeStore.java            reply/read targets, stable keys, mirror tracking
│       │   ├── CarState.java               AA connection via content provider + car-mode fallback
│       │   ├── CarConnectionReceiver.java  manifest receiver for AA connect/disconnect
│       │   ├── CleanupReceiver.java        safety-net disconnect cleanup
│       │   ├── DismissReceiver.java        relays Telegram delete intent + removes its notification
│       │   ├── MainActivity.java           setup/status/test UI
│       │   ├── MarkReadReceiver.java       relays Telegram mark-as-read action
│       │   ├── Prefs.java                  mirrors-active flag
│       │   └── ReplyReceiver.java          injects car reply into Telegram's reply PendingIntent
│       └── res/
│           ├── drawable/ic_launcher.xml
│           ├── drawable/ic_reply.xml
│           ├── drawable/ic_stat_message.xml
│           ├── values/strings.xml          app_name = Telegram AA Bridge
│           └── xml/automotive_app_desc.xml <uses name="notification"/>
├── build.gradle                    root Gradle file (AGP 9.5.2)
├── settings.gradle
├── gradle.properties
├── gradlew                         Linux wrapper
├── gradle/wrapper/                 Gradle 9.9.2 wrapper
├── local.properties.example        copy to local.properties and set sdk.dir
├── keystore.properties.example     copy/fill for a signed build
├── FRESH-VM.md                     restore Git trust/config after a VM reset
├── tools/setup-git.sh              safe.directory + core.filemode setup
├── LICENSE                         Apache License 2.0
├── NOTICE                          copyright and third-party notices
├── DISCLAIMER.md                   unofficial/trademark/safety/privacy disclaimer
├── ATTRIBUTIONS.md                 references, AI assistance, third-party licenses
├── SHA256SUMS                      checksum of the included APK
├── keystore/release.keystore       private signing key (never commit)
├── keystore.properties             private credentials (never commit)
└── .gitignore                      excludes keys, local config, builds, other APKs, logs
```

The build/ and .gradle/ directories and all screenshots/logs were intentionally removed;
they are regenerated by a build.

### Excluded from git / generated files

`.gitignore` intentionally excludes:

- `keystore/release.keystore` and `keystore.properties` — private signing material
- `local.properties` — machine-specific SDK path
- `build/`, `app/build/`, `.gradle/` — generated by Gradle
- other `*.apk` files — only the versioned `Telegram-AA-Bridge-v*.apk` is kept
- `*.log`, `photo_*.jpg`, `photo_*.png` — logs/screenshots

Generate them as described in section 6. The versioned release APK is present in the
folder and is intentionally kept; it is signed with the maintainer's private key, which is
not committed.

## 3. Architecture / data flow

```
Telegram app
  └─ posts MessagingStyle notification
       └─ BridgeListener (NotificationListenerService)
            ├─ ignores group summaries, ongoing/foreground notifications, calls
            ├─ extracts messages, sender/group title, large icon
            ├─ extracts reply action (RemoteInput + PendingIntent)
            ├─ extracts mark-as-read action (semantic action)
            ├─ extracts deleteIntent
            ├─ stores Target under a stable conversation key
            └─ BridgeNotifier posts a mirror notification
                 ├─ only while Android Auto is connected (CarState)
                 ├─ MessagingStyle, small/large icon, post-time "when"
                 ├─ invisible reply action (SEMANTIC_ACTION_REPLY)
                 ├─ invisible mark-as-read action (SEMANTIC_ACTION_MARK_AS_READ)
                 └─ deleteIntent
                      └─ Android Auto displays / reads / replies
                           ├─ ReplyReceiver -> Telegram WearReplyReceiver PendingIntent
                           ├─ MarkReadReceiver -> Telegram AutoMessageHeardReceiver
                           └─ DismissReceiver -> Telegram NotificationDismissReceiver
                                                 + cancel Telegram notification
```

### Stable keys and target lifetime

- Mirror/reply key: `conv:<package>:<conversation title>`; falls back to the raw
  `StatusBarNotification` key if the title is unknown.
- Targets (reply/mark-read/delete PendingIntents) are kept **after** the car copy is
  canceled and after Telegram updates/removes its notification. This is what makes
  read-then-reply work.
- A mapping from Telegram notification key to conversation key records which notification
  is newest for a conversation, so an old removal event cannot cancel a newer mirror.
- `activeMirrors` tracks posted car copies for the cleanup alarm and AA disconnect.
- On listener reconnect, mirrors are rebuilt from currently active Telegram notifications;
  stale mirrors are canceled.

### Android Auto connection detection

`CarState` queries the same content provider used by
`androidx.car.app.connection.CarConnection`:

- URI: `content://androidx.car.app.connection`
- column: `CarConnectionState`
- values: `0` not connected, `1` native, `2` projection

It also listens for `androidx.car.app.connection.action.CAR_CONNECTION_UPDATED` and falls
back to `UiModeManager` car mode if the provider is unavailable. The app posts mirrors only
while connected; on disconnect it calls `NotificationManager.cancelAll()` for its own
package and clears state.

### Cleanup

- Every posted mirror schedules an inexact 10-minute alarm.
- If still connected and mirrors are active, the alarm reschedules.
- If disconnected, it cancels all bridge notifications.
- `CarConnectionReceiver` and the dynamic receiver cancel immediately on disconnect.
- `Clear car copies now` in the app is the manual fallback.
- Force-stopping the app cancels its alarms; use the app button if copies linger.

## 4. Telegram contract this relies on

Verified against Telegram Android 13.4.6 source:

- Message notifications use `NotificationCompat.MessagingStyle`.
- Reply action targets `org.telegram.messenger.WearReplyReceiver`; it reads
  `RemoteInput.getResultsFromIntent()` key `extra_voice_reply`, then sends the message and
  marks the chat read.
- The reply `PendingIntent` is created with `FLAG_MUTABLE | FLAG_UPDATE_CURRENT`, so a
  notification listener can inject RemoteInput results.
- Mark-as-read action targets `AutoMessageHeardReceiver` with semantic action
  `SEMANTIC_ACTION_MARK_AS_READ`.
- `deleteIntent` targets `NotificationDismissReceiver` (sets the per-dialog dismiss date).
- Notification IDs are per dialog; conversation titles are available for groups and are
  derived from the sender for direct chats.

If Telegram changes any of these, update `BridgeListener`/`ReplyReceiver` accordingly.
The reply path is intentionally generic: it injects into whatever reply action Telegram
publishes, using the action's own `RemoteInput` keys.

## 5. Android Auto contract this relies on

- Manifest metadata:
  `com.google.android.gms.car.application` -> `@xml/automotive_app_desc`
- `automotive_app_desc.xml` contains `<uses name="notification"/>`
- Notification must be a real alert (high-importance channel with sound), not silent.
- Messaging notification must contain:
  - `MessagingStyle`
  - reply action with `SEMANTIC_ACTION_REPLY`, `setShowsUserInterface(false)`,
    one `RemoteInput`
  - mark-as-read action with `SEMANTIC_ACTION_MARK_AS_READ`,
    `setShowsUserInterface(false)`
- Both actions are added as **invisible** actions.
- Do **not** pin `Notification.when` to the Telegram message timestamp; AA uses it for the
  “during this drive” check. The system post time is used instead.
- Supply a large icon (Telegram's avatar, or the app icon fallback).
- Keep the conversation title for groups only; direct chats use the sender Person.

## 6. Build from source

### Requirements

- JDK 17
- Android SDK platform 36, build-tools 36.0.0, platform-tools
- Gradle wrapper 9.9.2 (included), Android Gradle Plugin 9.5.2 (downloaded by Gradle)
- No NDK/CMake needed — this is a pure Java app

Install SDK packages:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME=/path/to/Android/Sdk
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager \
  "platform-tools" "platforms;android-36" "build-tools;36.0.0"
```

### Configure and build

```bash
cd telegram_bridge
cp local.properties.example local.properties
# edit sdk.dir in local.properties to your SDK path

export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME=/path/to/Android/Sdk
export GRADLE_USER_HOME=$HOME/.gradle   # optional

./gradlew --no-daemon --no-parallel --max-workers=2 \
  -Dorg.gradle.vfs.watch=false \
  -Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=512m" \
  :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`.

The first build downloads Gradle and AndroidX dependencies; later builds are ~20–60 s.
Point `sdk.dir` at your SDK; Gradle caches default to `~/.gradle`.

After a fresh VM boot, the VM's `~/.gitconfig` is gone but the share persists. Run
`bash tools/setup-git.sh` to restore `safe.directory` and `core.filemode`; see
[`FRESH-VM.md`](FRESH-VM.md).

### Signing

`app/build.gradle` reads `keystore.properties` if it exists:

```
storeFile=keystore/release.keystore
storePassword=<your-password>
keyAlias=bridge
keyPassword=<your-password>
```

Copy `keystore.properties.example` and generate your own key (the example includes the
`mkdir -p keystore` and `keytool` commands). If the file is absent, `assembleRelease`
produces an unsigned APK (public builders can use their own key).

The maintainer's key is self-signed, alias `bridge`. **Never commit the keystore or
properties**; they are required for in-place updates. If the key is lost, uninstall before
installing a new build (the app stores nothing important).

Release certificate SHA-1: `93fafcc9ee0348d428ffca48e6417135fd57030b`.

### Updating the version

Edit `app/build.gradle`:

```gradle
versionCode 10
versionName '0.10'
```

Then rebuild and `adb install -r` the new APK.

## 7. Install and phone setup

```bash
adb install -r Telegram-AA-Bridge-v0.9.apk
```

Or copy the APK to the phone and tap it (allow install from unknown apps).

1. Open **Telegram AA Bridge**.
2. Grant **notification access** to Telegram AA Bridge.
3. Grant **notification access** to **Android Auto** (same settings list).
4. Allow notifications.
5. Check the status screen:
   - `Notification access: granted`
   - `Android Auto notification access: granted`
   - `Car channel: importance=4, sound=yes, blocked=false`
6. Android Auto: enable developer mode → **Unknown sources**.
7. In AA settings → Notifications, enable **Telegram AA Bridge** for notifications.
8. On Samsung: check **Auto Blocker** is off/allowed and **Modes and Routines → Driving
   mode** does not suppress notifications.
9. Connect the car, send the test notification, reply from the car, then test a fresh
   Telegram message.

## 8. Troubleshooting

### No car notifications

- AA per-app notification toggle for Telegram AA Bridge.
- AA developer mode → Unknown sources.
- Car channel importance/sound/blocked (status screen).
- Android Auto notification access (status screen).
- Samsung Auto Blocker / Driving mode / DND.
- Send a **fresh** message after connecting; AA ignores notifications timestamped before
  the current drive.
- Clear AA cache and reconnect.

### Reply doesn't send

- Check the phone status notification:
  - **Reply sent** means the bridge found Telegram's action and fired it.
  - **Reply not sent / no longer active** means the target/action was missing.
- Read-then-reply is supported; targets are retained after mark-read.
- If Telegram changes its notification action, update `ReplyReceiver`/`BridgeListener`.

### Car swipe-dismiss doesn't clear the phone

Expected. AA's swipe-dismiss is often car-local and does not call the notification's
`deleteIntent`. Tap/read or reply clears both. Use **Clear car copies now** if needed.

### Old status notifications

Status notices auto-clear after 6 seconds in v0.9. Old ones from earlier builds are removed
when the listener rebuilds mirrors on connect.

## 9. Security / privacy

- The app requires notification access, which is sensitive: it can read all Telegram
  notification content. It has **no INTERNET permission** and does not transmit anything.
- No storage, contacts, location, or phone permissions.
- The keystore and passwords are present locally for rebuilds but are **excluded by
  `.gitignore`**. Treat them as secrets and never commit them.
- The APK is self-signed and sideloaded; Play Protect may warn.
- Do not publish this as an official Telegram app.

## 10. Version history (summary)

- v0.1: initial notification mirror; no AA mark-as-read action, so AA showed nothing.
- v0.2: added mark-as-read action, semantic actions, large icon, sound-enabled channel.
- v0.3: label “Telegram AA Shim”.
- v0.4: label “Telegram AA Bridge”; post-time `when`, always-reply action, large-icon
  fallback, channel diagnostics.
- v0.5: forwarder-matching minimal notification shape; test reply action.
- v0.6: AA notification-access diagnostic, AA settings shortcut, minimal AA notification
  shape (matching known-working forwarders).
- v0.7: test notification labeled “Telegram AA Bridge”.
- v0.8: stable conversation keys, target retention, latest-notification mapping.
- v0.9: delete-intent dismissal relay, status timeout, mirror reconciliation; verified
  real-time messaging, reply, read, and read-then-reply.

## 11. Publishing to GitHub

- Use `git add` rather than GitHub's web upload so `.gitignore` is honored.
- Before pushing, verify no secrets are tracked:
  ```bash
  git status --short
  git ls-files | grep -E '(^|/)keystore/|(^|/)keystore\.properties$|(^|/)local\.properties$|(^|/)build/|(^|/)\.gradle/' || true
  ```
- Tracked: source, Gradle files/wrapper, docs, `local.properties.example`,
  `keystore.properties.example`, `DISCLAIMER.md`, `ATTRIBUTIONS.md`, `SHA256SUMS`, and the
  versioned release APK.
- Not tracked: `keystore/`, `keystore.properties`, `local.properties`, build outputs,
  `.gradle/`, other APKs, logs, and screenshots.
- The release APK is signed with the maintainer's private key. The key stays private; if
  you prefer, attach the APK to a GitHub Release instead of committing it.
- Keep `LICENSE` (Apache-2.0), `NOTICE`, `DISCLAIMER.md`, and `ATTRIBUTIONS.md`.
- Do not upload a zip of the folder unless it was created from tracked files only; the
  earlier external handoff zip was removed because it contained the private keystore.

## 12. Handoff checklist

- [x] Source complete under `app/src`, Gradle files and wrapper included.
- [x] Release APK included and signed.
- [x] Keystore + credentials kept locally and excluded by `.gitignore`.
- [x] Build/install/update instructions documented, including generated/ignored files.
- [x] Architecture, Telegram/AA contracts, and failure modes documented.
- [x] Test checklist included (`TESTING.md`).
- [x] Fresh-VM Git setup documented (`FRESH-VM.md`, `tools/setup-git.sh`).
- [x] License (Apache-2.0) and `NOTICE` included.
- [x] AI assistance (DeepSeek V4.1 Flash via OpenCode) documented.
- [x] Disclaimer and attribution files included.
- [x] `.gitignore` protects signing material, local config, builds, other APKs, logs,
      screenshots.
- [x] Build intermediates, logs, and screenshots removed.
- [x] Rebuild verified from this folder after cleanup (AI-assisted; run the build command
      above).
