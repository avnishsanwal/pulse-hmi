# Getting Pulse onto your Ola S1 Pro (Gen 3 · Android 13)

Plain-language plan. Your hardware: **Ola S1 Pro Gen 3, Android 13** (MoveOS 5.x).

## Good news first — your scooter is supported
I checked. Gen 3 / Android 13 is handled by the existing tools:
- **S1Mods** added Gen 3 fixes in v1.5 and v1.6; a build has been reported running on an
  **S1 Pro Gen 3 on MoveOS 5.6.2** without crashing.
- **OpenDash** (the engine we reuse) lists **"S1 Pro Gen 3 · MoveOS 5 · Beta tested."**

One Android-13 detail that matters: on Android 13 the scooter only reads its ADB key from
`/adbkeymoveos3_pub_prod`. Both S1Mods and OpenDash already handle this, so it's not a
blocker — just the reason a *very old* mod build wouldn't connect.

## Test RIGHT NOW (no scooter, no install)
Open this on your Android phone (signed in to Claude):
`https://claude.ai/artifact/J2LPQK2XX1Nko6VJ3XPPui`
That's your Pulse design running as a real app on Android 13 — tap the dial, switch modes
and themes. This proves the UI itself runs on your scooter's OS.

## Safety rules (every time, non-negotiable)
- Only your **own** scooter. Keep it on the **side-stand**, **screen on**, **never while riding**.
- We **never** touch motor, BMS, throttle or charging limits. Pulse only shows data and sends
  the same safe commands the stock dash already allows (lock, trunk, mode, lights).
- We keep **OpenDash's safety gates** (commands only when the scooter is truly stopped, etc.).
- Everything here is **reversible**: the mod tools unlock ADB in memory (gone on reboot), and
  "Back to factory default" removes every mod.

## The steps

### Step 1 — Compatibility check (YOU · ~15 min · no risk) ← do this first
Confirm *your exact* scooter + MoveOS build connects, before we build anything.
1. Install **S1Mods Pro** (Anand's app) — or Ola-Tweaks — on your Android phone.
2. Turn on the phone's **Wi-Fi hotspot**; connect the **scooter** to that hotspot.
3. In the app, run **Scan / Connect**.
4. ✅ If it finds the scooter and says **"Mods supported"**, note the **MoveOS version** it shows and tell me.
5. ❌ If it can't connect, tell me what it says — we adjust before spending effort.

### Step 2 — Prove install works (YOU · ~10 min)
Using that app, install **one** small official mod (e.g., **SmartBall**). If it installs and
runs on the scooter, then our custom dashboard installs the exact same way.

### Step 3 — I build the Pulse app (ME)
I package your `webhmi` into an Android app:
- An **OpenDash fork** (keeps its tested scooter connection + safety), with your Pulse design
  shown full-screen in a WebView, and OpenDash's live data wired into `OpenDashBridge.update()`.
- Built in the **cloud** (GitHub Actions) → you get an **APK** to download on your phone. No PC.

### Step 4 — Install Pulse + test (YOU, I guide every tap)
- In the companion app use **"install custom APK / sideload"** → install Pulse → **set as home**.
- Power-cycle the screen; Pulse comes up as the dashboard. Check it **parked**.
- If anything looks wrong, one tap returns you to the stock dash; uninstall removes Pulse.

### Step 5 — Finish the live wiring (ME, with your test feedback)
Wire Charging, Lock and the remaining numbers to the real scooter feed, and fine-tune against
what you see on the actual 7″ screen.

## What I need from you next
Run **Step 1** and tell me: did it connect, and **which MoveOS version** does the app show?
That single answer decides whether we go straight to Step 3.
