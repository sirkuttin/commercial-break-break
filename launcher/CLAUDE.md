# Commercial Break Launcher

## How we work

- Before starting work, read `docs/plan.md` and `docs/backlog.md`. Only build what's under "Up next" in the backlog; anything else is proposed first.
- Propose features as cards in the backlog's "Proposed" section (what you'd see, why, cost, recommendation) and bring 3–5 at a time to the chat, written out in full. Record the owner's verdict on each card; move agreed ones to "Up next".
- When an item is finished, move it to "Done" with its commit, in the same commit.
- Go slowly: a few features, each solid on every kind of TV before the next.

## Shared Android devices

Several projects on this PC use the same Android devices over adb (TVs: NVIDIA Shield 0322917137960 / 192.168.12.101:5555, onn 4K Pro PUSA2411010416 / 192.168.12.206:5555; phones: ZenFone 8 M8AIB760J108BV4, ZenFone 10 R8AIB700R436Y57, Pixel 6a 27091JEGR04854, vivo 10AF9Y2T7Z002LY). Coordinate through lock files in C:\Users\sirku\device-locks\ — one file per device: shield.lock, onn.lock, zen8.lock, zen10.lock, pixel.lock, vivo.lock.
- Before sending any adb command to a device (install, input, shell, screenshots), check whether its lock file exists. If it does and isn't yours, don't use the device: wait, or use another one.
- While you use a device, create its lock file containing your project name, what you're doing and the time. Delete it as soon as you're done. Never delete a lock you didn't create.
- If the owner asks to keep a device for themselves, create its lock with "held for the owner" and leave it until they say it's free.
- Read-only checks still count as use if they wake the screen or change what's shown; skip them when the device is locked by someone else.
