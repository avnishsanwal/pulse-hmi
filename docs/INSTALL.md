# Pulse HMI — one-time install on your Ola S1 Pro

This is the **one time** you ever do this. After it's done, Pulse boots as your
cluster every time you switch the scooter on, and new versions arrive **over the
air** — you won't need your Mac or a cable again.

Takes about 10 quiet minutes. Scooter parked, on its stand.

---

## First, the honest bits (read these once)

- This is the **community method** — the same one [OpenDash](https://github.com/abhijithvijayan/opendash)
  uses. Ola does not officially support running your own cluster app, so you're
  doing this at your own risk on your own scooter.
- **Nothing here roots the scooter or flashes firmware.** We only (1) switch on a
  debug port, (2) install an app, (3) tell Android "Pulse is the cluster." All
  three are reversible.
- **Put the stock Ola cluster back in 10 seconds** — the command is at the bottom.
- **ADB switches itself off on every reboot.** That's by design and it's fine:
  Pulse stays installed and stays your cluster after a reboot. You only need ADB
  again if you ever want to push something by hand — normal updates come over the air.
- Do this **parked, never while riding.**

---

## What you need

- Your **Mac**.
- The **scooter**, on its stand.
- **S1Mods** installed on the scooter — the community app that switches on the
  debug port (no root, no flashing): https://github.com/Asjohn720/ola-s1-mods
- The latest **Pulse APK** — download it from the GitHub release:
  https://github.com/avnishsanwal/pulse-hmi/releases/latest
  (or use the `Pulse-HMI-test-v0.23.apk` I just sent you). Put it in your `Downloads` folder.

Throughout, replace `<IP>` with your scooter's IP address (Step 2 tells you how to find it).

---

## Step 1 — Put the ADB tool on your Mac (one time)

Open Terminal and run:

```bash
brew install android-platform-tools
```

Check it worked:

```bash
adb version
```

You should see a version number. (If you don't have Homebrew, install it first from https://brew.sh.)

---

## Step 2 — Switch on the debug port (S1Mods, from the scooter)

1. Turn on your **phone's hotspot**.
2. Connect the **scooter** to that hotspot (or put the Mac and scooter on the same Wi-Fi).
3. Open **S1Mods** on the scooter and run its **"Enable ADB" / 1-click setup**.
4. Note the scooter's **IP address**. S1Mods usually shows it; otherwise find it in
   your phone's hotspot → connected devices. It looks like `192.168.43.5`.

> S1Mods' exact button names change between versions — just follow its own on-screen
> prompts. The goal is simply: **wireless debugging ON, port 5555.**

---

## Step 3 — Connect your Mac to the scooter

```bash
adb connect <IP>:5555
```

Expect `connected to <IP>:5555`.

If it says **unauthorized**, look at the scooter screen for an "Allow USB debugging?"
box and tap **Allow**, then run the command again. (With S1Mods you often won't see
this prompt at all — that's normal.)

---

## Step 4 — Install Pulse

```bash
adb -s <IP>:5555 install -r -g ~/Downloads/Pulse-HMI-test-v0.23.apk
```

Expect `Success`. (`-r` keeps your settings if you're reinstalling; `-g` grants the
app its permissions up front.)

---

## Step 5 — Make Pulse your cluster

```bash
adb -s <IP>:5555 shell cmd package set-home-activity com.pulsehmi.app/.MainActivity
```

Then reboot the scooter (switch it off and on, or run `adb -s <IP>:5555 reboot`).
It should boot straight into **Pulse**. 🎉

That's the install done. Everything below is optional / for later.

---

## Step 6 — (Optional) make the screen razor-sharp

If the picture looks a little soft, it's a **density** setting, not the design — the
canvas already matches your panel exactly (1280×768). Don't guess a number here; a
wrong one makes it worse. Instead, read the real values off your panel and send them
to me:

```bash
adb -s <IP>:5555 logcat -d | grep pulseDiag
```

It prints a line like `Pulse diag: 1280 x 768 dpr1`. **Send me that line** and I'll
give you the one exact `wm density` command for your scooter.

---

## Put the stock Ola cluster back (anytime)

```bash
adb -s <IP>:5555 shell cmd package set-home-activity com.olaelectric.hmiclient/.MainActivity
```

Then reboot. Pulse stays installed — switch back whenever you like. To remove it
completely:

```bash
adb -s <IP>:5555 uninstall com.pulsehmi.app
```

---

## After this: updates are automatic

Once Pulse is your cluster, open **Settings → About → Check for updates** (it also
checks on its own). New versions download and install straight from GitHub. **No Mac,
no cable, no ADB** — that's the whole point of the over-the-air setup.

---

## The two buttons I still need your scooter to finish

On-screen **passcode unlock** and the **Hazard / DRL** toggles send commands *to* the
scooter, and I won't guess those codes — a wrong one could hit the wrong function. The
safe way: once Pulse is running, you capture a short log of the stock app doing each
action, and I wire them to the exact codes your firmware uses. When you're ready, tell
me and I'll give you those log commands — **they only read, they never send anything.**

Until then: the lock screen already shows your real locked state and jumps back to Home
the instant you unlock with your key or the Ola app.
