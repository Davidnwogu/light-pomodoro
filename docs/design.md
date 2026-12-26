# How it works

Version 0.1.0, on Light SDK v0.4.8.

## The cycle

`PomodoroCycle` is a small state machine: ready, focus running, focus done, break running, break
done. It stores when the interval started and how long it is; what is left is worked out from the
clock. `PomodoroTimer` keeps three things in step: the cycle, its copy in DataStore, and one alarm
for the end of the running interval. It saves first and schedules second, and puts the alarm right
each time the tool is opened, so a crash in between repairs itself.

## The alert

- Uses the SDK's `alerts` capability: an exact alarm that wakes the phone and posts a notification,
  which LightOS answers by opening the tool. The SDK re-arms it after a restart.
- The SDK's alert makes no sound and doesn't vibrate, so the tool does both itself: three pulses, and
  if chosen a three-note chime made in code and played at the alarm volume. The SDK only gives a
  screen the means to do either. If the alarm had to start the tool from nothing, they come once
  LightOS opens the screen, or not at all if that takes more than a minute.
- If Settings is open when an interval ends, the tool goes back to the timer.
- LightOS brings the tool back each time the screen turns off until the alert is dismissed. DISMISS
  does that, and so does starting or skipping whatever comes next.
- On a LightOS version without tool alerts, only the notification is posted. The tool can't detect
  this.

## Behaviour

- **No pause.** Stopping a focus voids it: no partial credit.
- **Skipping a break goes back to ready**, because nothing should start by itself. A setting starts
  the next focus straight away instead.
- **Skipping the long break forfeits it.** The next one comes after the eighth focus.
- **The count is for today.** A new day starts at midnight and also restarts the way to the long
  break. A focus that runs past midnight counts for the new day, and an interval that has just ended
  keeps its break for an hour.
- **RESET doesn't ask for confirmation.** It only shows when nothing is running.
- **Vibration at the end of an interval has its own setting** and ignores the phone's haptics
  preference, which is about touch. Haptic feedback needs both the tool's setting and the phone's.
- **Notifications are asked for at the first start**, not on opening the tool.
- **The screen isn't kept on**; the alarm doesn't need it.
- **An ended interval isn't announced again after a restart of the phone.** Opening the tool still
  shows it as done.
- **The phone's clock is trusted.** Changing the time by hand mid-interval moves its end.
- **Always dark.** The SDK starts every tool dark and has no call of its own for the phone's theme.
- Taps within 0.4 s of the previous one are ignored, since buttons change place under the finger.

## Left out on purpose

Adjustable lengths, history, statistics, and naming what you are working on.
