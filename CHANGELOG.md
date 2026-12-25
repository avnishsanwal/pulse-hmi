# Pulse HMI — Changelog

A custom instrument cluster for the Ola S1 Pro (Gen 3, MoveOS 5.x), built as a
local Android WebView app. Each entry is one build; the newest is on top.

## v0.23 — 2026-12-26
- **Doomsday theme, rebuilt for real** — an armored "overlord" look, not a recolor: gunmetal steel
  plating with brushed texture, brass corner rivets on every panel, an emerald-green signature with
  a heavier glowing speed dial, and a dark vignette with a slow menacing pulse.
- **Boot/trunk button is now open-only** — the real boot sensor (not a tap) sits the icon back down
  when you shut the dicky; tapping again while it's open just says "Boot is open".
- **Rock-solid ride-mode handling** — a stray/non-string mode value can no longer break the live Ride
  Modes render (guards in applyMode and modeRange).
- **Crisper panel** — the WebView now honors the device viewport (width=device-width) for 1:1 rendering
  on the 1280×768 Gen-3 cluster; final sharpness is set by panel density at install (as OpenDash does).
- **Deferred on purpose (safety):** on-screen passcode unlock and the Hazard / Smart-DRL toggles send
  commands TO the scooter — they will be wired only after the exact codes are confirmed against your
  firmware, never guessed. The lock screen already reflects the real locked state and returns home the
  moment the scooter is unlocked by key/app.

## v0.22 — 2026-12-26
- OTA self-test build (version bump only) to verify the over-the-air update flow end to end on the
  scooter: check → download → install. No feature changes.

## v0.21 — 2026-12-26
- **Over-the-air updates.** The app now checks this repo's public Releases on launch (and from
  Settings → About → "Check now") and can download and install a newer build itself — you still
  confirm in the system installer. No account or token needed.
- **Settings → About** shows the real Pulse version and a working update check, with an on-screen
  update card when a newer build is available.

## v0.20 — 2026-12-25
- **Speed-gauge ring.** The dial ring now starts near 1% at rest and fills
  smoothly with speed, reaching 100% at the scooter's top speed (default
  127 km/h for the S1 Pro Gen 3; it auto-extends if a higher speed is ever seen,
  so it never overflows on faster models).
- **Headlight telltale follows the real light.** No more random icon. While
  riding it shows only two states — Low beam (green) and High beam (blue). While
  parked it shows three — off (grey), Low (green), High (blue) — all driven by
  the scooter's actual beam channel. The old manual tap-cycle is gone.
- **Power gauge scales to the model's peak.** Full-scale is now the model's peak
  motor power (default 11 kW; Pro+ ~13 kW) instead of a fixed number, so the bar
  reads correctly per model.
- **Current Trip uses the scooter's own distance.** It now reads the vehicle's
  real trip value (matches the stock dash) instead of an estimate, so the decimal
  is accurate.
- **DRL + Hazard wired to real channels.** The position lamp (DRL) and hazard
  state are now read from the vehicle and shown correctly in the control center.
- **Hill Hold → Open Boot.** The Hill Hold button is replaced with Open Boot,
  which opens the seat/boot (blocked while the scooter is moving).
- **Stand icon re-centered** in the dial.

## v0.19 — 2026-12-25
- Removed the "+" from the power/regen readout (kept the colour).
- Current Trip shows a decimal instead of whole kilometres.
- Swipe down from the top of the dial opens the control center.
- Brightness slider and auto-brightness now actually dim the screen.
- Lock button opens the lock screen.
- Apps screen made denser (6 columns); smoother transitions and scrolling.
- Added the Android HOME category so Pulse can be set as the home app.

## v0.18
- Bundled the fonts into the app (no network needed).
- Stand-icon adjustments.

## v0.17
- Ride Modes and Home screen polish.
- Trunk icon closes automatically when the boot is closed.
