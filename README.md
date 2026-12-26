# Pomodoro

A Pomodoro timer for the Light Phone III: 25 minutes of focus, a 5 minute break, and a 15 minute
break after every fourth focus. Nothing starts by itself. When an interval ends the phone lights up,
vibrates and shows the tool, even if the tool was closed. The count of focus intervals is for today
and starts afresh each day.

Settings (the gear): start the next focus when skipping a break (off), vibrate when time is up (on),
sound when time is up (off), haptic feedback on touch (on).

Built with Kotlin and Compose against the [Light SDK](https://github.com/lightphone/light-sdk).
It keeps its state on the phone, has no network code and collects nothing.

The installed app still lists `INTERNET` and `CAMERA`: the SDK's own libraries (OkHttp, `:sdk:ui`)
add them to every tool. This tool doesn't ask for or use either.

- SDK tag: `v0.4.8` (pinned worktree `~/workspace/light-sdk-v0.4.8-pomodoro`, created by
  `tool/scripts/sdk-worktree.sh`)
- Package: `io.github.davidnwogu.pomodoro`
- How it works and what was assumed: [docs/design.md](docs/design.md)

## Build

Needs JDK 17, the Android SDK at `~/Library/Android/sdk` and a clone of the Light SDK at
`~/workspace/light-sdk`. Always build through the wrapper:

```bash
tool/scripts/sdk-worktree.sh                 # once: create the SDK worktree
tool/gradlew-sdk :tool:testDebugUnitTest     # unit tests
tool/gradlew-sdk :tool:assembleDebug         # APK in tool/build/outputs/apk/debug/
```

For the LightOS emulator, set `serverPackage = "com.thelightphone.sdk.emulator"` in
`tool/lighttool.toml` and add `-DlightSdk.allowAltServerPackage=true` to every command. Put
`com.lightos` back before committing.

To install on a phone with the Tool Manager open (save its key first with
`tool/scripts/save-device-key.sh`):

```bash
tool/gradlew-sdk :tool:uploadTool -Pdevice.url=http://<name>.local:54448 \
  -Pdevice.token="$(cat ~/.config/light-phone/device-token.txt)"
```

## Device checklist

Ticked items were confirmed on a Light Phone III on 2026-12-25, with a temporary build that had a
1-minute focus. Notes say what was seen of the others. What was checked on an emulator is in
[docs/design.md](docs/design.md#checked-on-the-emulator).

- [ ] Every state fits, nothing is clipped: ready, focus, focus done (before and after DISMISS),
      break, long break, break done. Watch the two-button bars: the phone's font (Akkurat) is not
      the emulator's, and longer labels got cut off there.
- [ ] The first START FOCUS asks for notifications. After refusing, the timer still runs and the
      screen says alerts are off; tapping that line asks again. (It asked, and allowing it worked.
      Refusing wasn't tried.)
- [x] Screen off, tool closed: at the end of an interval the screen turns on and shows Pomodoro.
- [ ] It vibrates at the end with the tool open, with the tool closed, and with the screen off. (Yes with
      the tool open, and with the screen off. Not confirmed from the home screen.)
- [ ] With the sound on, the chime is audible, not harsh, and follows the alarm volume. (It is audible;
      the volume wasn't tried.)
- [ ] Each setting does what it says, including haptic feedback off.
- [ ] Without DISMISS, the tool is back each time the screen turns on. After DISMISS, or after
      starting the next interval, it isn't. (Confirmed after DISMISS.)
- [ ] Leave mid-interval and reopen: the countdown is right.
- [ ] Restart the phone mid-interval: the countdown is right and the alert still comes.
- [ ] A full 25 minutes with the phone untouched: the alert is on time.
- [ ] STOP, SKIP BREAK and RESET leave no alert behind.
- [ ] Install over an older build (raise `versionCode`): the state is kept.
- [ ] The next morning the count is back to none.

The tool is always dark, also when the phone uses its light theme: the SDK (v0.4.8) starts every tool
dark and has no call of its own for the phone's theme.

## Support

If this tool is useful to you, you can [support my work on Ko-fi](https://ko-fi.com/dnwogu).

## Licence

[MIT](LICENSE)
