# Test checklist

Run these on the phone and in the car. Report which step fails and the status line from
the app.

## Phone-only

1. Install the APK; open **Telegram AA Bridge**.
2. Grant notification access to **Telegram AA Bridge** *and* to **Android Auto**.
   Status must show:
   - `Notification access: granted`
   - `Android Auto notification access: granted`
3. Tap **Allow notifications**. Status shows `Notifications: allowed`.
4. Check the status line:
   - `Car channel: importance=4, sound=yes, blocked=false`
   - If not, tap **Car channel settings** and set importance high / sound on.
5. Tap **Send test notification**. A “Telegram AA Bridge” test notification appears on the
   phone, and `Active bridge notifications` increases.
6. Tap Reply on the phone's test notification (if the shade offers it) and send
   “phone test”. A **Test reply received** notification appears.
7. With Android Auto **not** connected, have someone message you on Telegram.
   - Expect: Telegram's notification appears; **no** “Telegram AA Bridge” copy appears.
   - Status line shows Android Auto: `not connected`.

## Car

1. Connect Android Auto. Status line should show `connected` and `state=2`.
2. **Wait until the car is fully connected**, then tap **Send test notification**.
   - Expect: the test notification appears on the head unit. (It may take a few seconds.)
   - If not:
     - Android Auto → Settings → Notifications → make sure **Telegram AA Bridge** is enabled.
     - Android Auto developer mode → **Unknown sources** is on.
     - Samsung → Settings → Security and privacy → **Auto Blocker** is off/allowed.
     - Samsung → Modes and Routines → **Driving mode** does not suppress notifications.
     - Clear AA cache / reconnect.
3. Reply to the test from the car (tap Reply, speak/type).
   - Expect: phone shows **Test reply received** with your text. This validates the
     car → bridge path without involving Telegram.
4. Send a **fresh** Telegram direct message (from another device) while the car is connected.
   - AA ignores notifications timestamped before the current drive, so use a new message.
   - Expect: a car notification titled with the sender, message text visible, Reply action.
   - Reply from the car; confirm the message arrives in Telegram and the chat is marked read.
   - Note whether the phone shows **Reply sent** (bridge found Telegram's action and fired it)
     or **Reply not sent / no longer active** (target/action problem).
5. Dismiss a car message notification without replying.
   - Expect: the car copy disappears. The phone notifications may remain: AA often treats
     swipe-dismiss as car-local and does not call the notification's delete intent.
   - Tap the notification (mark-as-read) or reply to clear both sides.
6. Tap a car message notification (mark-as-read).
   - Expect: the car copy disappears and Telegram's own notification/chat is marked read.
7. Repeat in a group chat.
   - Expect: group title, sender names, Reply action.
8. Send several messages quickly in one chat.
   - Expect: the car copy updates; no runaway duplicate notifications.
9. Dismiss/read the Telegram notification on the phone.
   - Expect: the corresponding car copy disappears (onNotificationRemoved).
10. Disconnect Android Auto.
    - Expect: **all** “Telegram AA Bridge” notifications disappear from the phone's shade.
    - Telegram's own notifications remain.
11. Reconnect Android Auto with unread Telegram notifications still active.
    - Expect: those notifications are copied to the car again.
12. Force a missed-disconnect scenario:
    - Connect, receive a message, then turn off the car head unit (or disable AA).
    - If the bridge is still running, copies should vanish immediately.
    - If it was killed, the 10-minute cleanup alarm should remove them; opening the app
      or tapping **Clear car copies now** removes them immediately.

## Edge cases to note

- Telegram voice note / photo: car copy shows `[Media]` or the caption.
- Telegram call: no bridge copy (calls are intentionally not bridged).
- Muted chat: Telegram posts no alert, so no bridge copy.
- Telegram beta (`org.telegram.messenger.beta`) and standalone (`org.telegram.messenger.web`)
  are also watched.
- Screen locked: check whether the car copy is visible; the mirror is marked public.
