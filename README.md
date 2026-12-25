# Pulse HMI — a custom dashboard for the Ola S1 Pro

Turning the **Pulse HMI** design (built in HTML/CSS/JS) into a real, installable
instrument cluster for the Ola S1 head unit — the same kind of thing OpenDash and
Salman MP's Ola‑Tweaks / Prism do.

This document is written in plain language. You do not need to be a programmer to
read it. It explains **what we are building, what I (Claude) will do, and the one
part that needs your scooter.**

---

## 1. The honest reality first

Your Pulse design is genuinely good, and the *look* is 100% buildable on the S1 Pro —
its screen is just an Android display (1280×768 on Gen 1, 800×480 on later, both 5:3,
which your layout already fits).

But a working dashboard is not the picture. The picture is about **20%** of the job.
The other **80%** is the invisible plumbing behind every number on screen:

- getting a safe connection to the head unit (the phone app does this over your
  hotspot — no PC, and no pre-rooting; the scooter's own service is used),
- reading live data (speed, battery, power, temperatures…) from the scooter's own
  software,
- sending commands (lock, ride mode, hazards…) *safely*, so nothing is ever sent to a
  moving scooter.

**The smart move is not to rebuild that 80% from scratch.** A project called
**OpenDash** is open‑source and has already solved it — the scooter connection, the
per‑firmware decoding, and the safety rules — and it has been tested on real scooters.
So "build ours on behalf of theirs" means:

> **Keep OpenDash's proven engine. Replace its face with Pulse.**

That is dramatically less work and far safer than starting over.

---

## 2. What I can do, and what needs you

| Part | Who | Notes |
|---|---|---|
| Rebuild Pulse as a clean, app‑ready front‑end | **Me** | No scooter needed |
| Wire every Pulse element to real data fields | **Me** | See `docs/opendash-data-contract.md` |
| Make it run with *simulated* scooter data on a PC / Android emulator | **Me** | You can watch it work before any hardware |
| Fork OpenDash and drop Pulse into it | **Me** | I write all the code |
| Build the APK (compile Pulse-on-OpenDash) | **Me + cloud** | GitHub Actions builds it free — no PC for you |
| **Install & test on an Ola S1 Pro** | **You** | Android phone + hotspot + companion app; needs the scooter |
| On‑vehicle safety testing of commands | **You** | Only ever on your own scooter, parked |

**The blunt truth:** I can write and prove the entire thing on a PC, but I cannot
produce a *finished, verified, on‑scooter* dashboard by myself. That final step needs
a rooted S1 Pro and someone to press "build" and test it. I'll make that step as small
and well‑documented as possible.

---

## 3. How it fits together

```
            YOUR PHONE / PC                         THE SCOOTER SCREEN (Android)
                                           ┌──────────────────────────────────────┐
                                           │  Pulse HMI (your design)               │
                                           │     ▲ shows data   │ sends commands    │
                                           │     │              ▼                    │
                                           │  OpenDash engine (reused)              │
                                           │   • talks to Ola's HHMIS service       │
                                           │   • decodes this firmware's numbers    │
                                           │   • SAFETY GATES (never command a       │
                                           │     moving scooter; never auto‑flash)   │
                                           └───────────────┬────────────────────────┘
                                                           │ CAN bus
                                                     VCU / BMS / Motor
```

Pulse is the **face**. OpenDash is the **nervous system**. We join them.

### Two ways to put Pulse on screen

1. **WebView (fast to start).** Your HTML/CSS/JS runs almost as‑is inside the app, in a
   browser view. Great for the calmer screens (Charging, Apps, Settings, Lock).
   *Caveat:* the live moving **speed dial** may stutter in a WebView on the scooter's
   older chip, so we keep that one native.
2. **Rebuild in Flutter (what OpenDash uses).** More work, but smooth everywhere and
   the "proper" long‑term answer.

**Recommended:** start WebView so you *see* Pulse running quickly, then move the
speed‑critical bits to native if needed.

---

## 4. The plan, in phases

**Phase 1 — Prove it on a PC (no scooter needed). I do all of this.**
- Rebuild Pulse as a clean front‑end with a single, documented data object.
- Add a "ride simulator" so it animates with fake-but-realistic scooter data.
- Result: you can open it in a browser / Android emulator and watch it behave like a
  real cluster. This is the deliverable you'll *see* first.

**Phase 2 — Put it on the scooter (needs the hardware). I write it, you test it.**
- Fork OpenDash (stays open‑source, see Licensing).
- Embed Pulse and bridge OpenDash's live data → Pulse's data object.
- Build the app, install via the OpenDash companion, and test on a parked S1 Pro.

**Phase 3 — Polish.** Move the dial native if the WebView dial isn't smooth, add the
remaining screens, submit Pulse to the theme galleries if you want others to use it.

---

## 5. What you'd need for Phase 2

- An **Ola S1 Pro you own** on a supported MoveOS (no pre‑rooting — the phone app sets
  up the connection over your hotspot, using the scooter's own service).
- An **Android phone** for the one‑time install. The existing installer apps
  (S1Mods / Ola‑Tweaks / OpenDash Companion) are **Android‑only**; an iPhone cannot
  sideload an APK onto the scooter. Your iPhone can still be the everyday remote dashboard.
- **No PC needed:** the APK is built in the cloud (GitHub Actions, the same way OpenDash
  publishes its own releases). You download the finished APK on the phone, and the
  companion app installs it to the scooter over the hotspot.
- Patience: Phase 1 is quick; Phase 2 is an iterate‑and‑test loop against the scooter.

---

## 6. Licensing, legal & safety

- **OpenDash is GPL‑3.0.** A fork must also be GPL‑3.0 and have its source published.
  That's fine — it just means Pulse‑on‑OpenDash is open too.
- Only ever on a **scooter you own**. It may affect your warranty.
- **Never** touch the motor controller, battery management, throttle or brakes. Pulse,
  like OpenDash, is a *screen* — it only asks the scooter's own software to do things
  the stock dashboard already does.
- Commands are only safe with OpenDash's gates in place (e.g. never lock/park on a speed
  reading alone). We keep those gates exactly as they are.

---

## 7. Credits

- **OpenDash** by abhijithvijayan — the engine we build on (GPL‑3.0).
- **S1Mods** by Asjohn720 and **Ola‑Tweaks / Prism** by Salman MP — the lineage and the
  original access/diagnostics research (itsmobsys, pitzel/axiom).
- "Ola", "S1", "MoveOS" are trademarks of Ola Electric, used here only to describe
  compatibility. This is an independent, unofficial project.

See `docs/opendash-data-contract.md` for the field‑by‑field wiring.
