# Design note

2026-12-24, version 0.1.0. SDK facts were read in the source at `v0.4.8`.

## The cycle

`PomodoroCycle` is a small state machine: ready, focus running, focus done, break running, break
done. It stores when the interval started and how long it is; what is left is worked out from the
clock. `PomodoroTimer` keeps three things in step: the cycle, its copy in DataStore, and one alarm
for the end of the running interval. It saves first and schedules second, and puts the alarm right
each time the tool is opened, so a crash in between repairs itself.

## The alert

- Uses the SDK's `alerts` capability: an exact alarm that wakes the phone and posts a notification,
  which LightOS answers by opening the tool. The SDK re-arms it after a restart.
- The SDK's alert makes no sound and doesn't vibrate, so the tool vibrates itself (three pulses,
  marked as an alarm so they work with the screen off). The SDK only hands a vibrator to a screen.
  If the alarm had to start the tool from nothing, the vibration comes once LightOS opens the screen.
- LightOS brings the tool back each time the screen turns off until the alert is dismissed. DISMISS
  does that, and so does starting or skipping whatever comes next.
- On a LightOS version without tool alerts, only the notification is posted. The tool can't detect
  this.

## Decided by David, 2026-12-24

- **Name:** repo `light-pomodoro`, package id `io.github.davidnwogu.pomodoro`, label "Pomodoro".
- **Skipping a break goes back to ready** and waits for START FOCUS, because nothing should start
  by itself. (light-stopwatch started the focus straight away.)

## Assumptions

Chosen without asking; each is easy to change.

1. **No pause.** Stopping a focus voids it: no partial credit.
2. **Skipping the long break forfeits it.** The next one comes after the eighth focus.
3. **The count never resets by itself**, not even overnight. RESET is in the top bar, only when
   nothing is running, and doesn't ask for confirmation.
4. **Vibration ignores the phone's haptics preference**, which is about touch feedback. Without it
   an alert would only be visible. light-stopwatch planned to follow the preference.
5. **No sound.**
6. **Notifications are asked for at the first start**, not on opening the tool.
7. **The screen isn't kept on**; the alarm doesn't need it.
8. **An ended interval isn't announced again after a restart of the phone.** Opening the tool still
   shows it as done.
9. **The phone's clock is trusted.** Changing the time by hand mid-interval moves its end.
10. Taps within 0.4 s of the previous one are ignored, since buttons change place under the finger.

## Left out

Adjustable lengths, history, statistics, and naming what you are working on.

## Checked on the emulator

2026-12-24, API 34 AVD, **without the LightOS emulator app**, so nothing played LightOS's part.
Longer waits were made by moving the emulator's clock forward; there is no short-interval build.

Worked: every screen state; leaving and coming back; the process being killed mid-interval;
installing an update mid-interval (the alarm was re-armed); the alarm firing on time with the
process dead and the screen off; the alert's notification appearing, and going away on DISMISS and
on starting the next interval; the vibration request with the screen off while the process was
alive; the "Alerts are off" line; STOP and RESET leaving no alarm behind; double taps.

Not checked, because it needs LightOS:

- LightOS opening the tool and turning the screen on at the end of an interval, and bringing it
  back until DISMISS. Only the same launch intent was sent by hand.
- The notification permission prompt. Permission was granted with `adb`.
- With the process dead, the vibration waits for LightOS to open the tool (it came when the tool was
  opened by hand).

Also not checked: feeling the vibration, a phone restart, the light theme, and a full 25 minutes in
real time.
