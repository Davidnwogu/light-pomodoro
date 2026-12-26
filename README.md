# Pomodoro

A Pomodoro timer for the Light Phone III.

- 25 minutes of focus, a 5 minute break, and a 15 minute break after every fourth focus.
- Nothing starts by itself.
- When time is up the phone lights up and vibrates, even with the tool closed.
- Counts the focus intervals you finish today.
- Settings for vibration, a chime, haptic feedback, and starting the next focus when you skip a break.

It works offline and collects nothing. Android lists internet and camera permissions for it because the
Light SDK adds them to every tool; this one uses neither.

## Build

Built with Kotlin and the [Light SDK](https://github.com/lightphone/light-sdk), v0.4.8. You need JDK 17, the
Android SDK at `~/Library/Android/sdk`, and a clone of the Light SDK at `~/workspace/light-sdk`.

```bash
tool/gradlew-sdk :tool:testDebugUnitTest     # unit tests
tool/gradlew-sdk :tool:assembleDebug         # APK in tool/build/outputs/apk/debug/
```

To install it on a phone, open the phone's Tool Manager, save its key with
`tool/scripts/save-device-key.sh`, then run:

```bash
tool/gradlew-sdk :tool:uploadTool -Pdevice.url=http://<name>.local:54448 \
  -Pdevice.token="$(cat ~/.config/light-phone/device-token.txt)"
```

How it works: [docs/design.md](docs/design.md)

## Support

If this tool is useful to you, you can [support my work on Ko-fi](https://ko-fi.com/dnwogu).

## Licence

[MIT](LICENSE)
