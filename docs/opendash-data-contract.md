# Pulse ⇄ OpenDash data contract

This is the glue. Every number Pulse shows must come from a real OpenDash event, and
every button Pulse offers must map to a real OpenDash command. This file lists those
mappings so the UI and the engine agree on names.

Two directions:

- **Read (telemetry):** OpenDash receives a named event from the scooter's HHMIS
  service and gives it to the UI. Read‑only, never gated — just display it.
- **Write (command):** the UI asks OpenDash to send something to the scooter. These go
  through OpenDash's **safety gates** (see bottom) and some are **refused outright**.

Names below are the stock `ClientCmd` / `ServerCmd` names OpenDash already uses
(confirmed from its `contracts/*.json` and `HhmisCmd`). OpenDash translates each name to
this scooter's firmware number for us, so Pulse only ever deals in names.

---

## Read — telemetry (Home, Charging, Lock, tell‑tales)

| Pulse element | OpenDash field | Notes |
|---|---|---|
| Speed dial number | `INT_VEHICLE_SPEED` | km/h; also drives the dial ring |
| State word (PARKED / READY / …) | `INT_VEHICLE_STATE` | LOCK, ALARM, PASSCODE, PARK, MOTOR_ON, REVERSE, CHARGING, PARK_ASSIST |
| Ride‑mode label + accent colour | `INT_MODE_UPDATE` | Eco / Normal / Sport / Hyper → your theme accent |
| Battery % (the big 64%) | state of charge event | SOC from the BMS stream |
| Power meter (bipolar −2.3 / regen‑discharge) | motor power (controller stream) | negative = regen (left/green), positive = discharge (right/ember) |
| Range (km) | `_rangeByMode` | per‑mode range `[eco, normal, sport, hyper]` |
| Odometer / Trip A / current trip | odometer + trip events | |
| Left / right indicator tell‑tales | `BOOL_LEFT_INDICATOR_STATUS`, `BOOL_RIGHT_INDICATOR_STATUS` | blink state |
| Headlight tell‑tale (low/high/off) | high/low‑beam status | |
| Side‑stand ("Side‑stand up to ride") | `INT_SIDE_STAND_STATUS` | |
| Screen on/off (blank the cluster) | `BOOL_HEAD_UNIT_POWER_FLAG` | false → sleep the UI |
| Charging %, rate, voltage, current, temp | charging + BMS events | your Charging screen's tiles |
| Time‑to‑80% / time‑to‑100% | charging estimate events | |
| Cell temperatures / pack voltage | per‑cell BMS stream | Diagnostics‑grade data |
| Lock‑screen notifications / MoveOS update ready | `_popupCommand`, `_fw` | firmware notice is **display‑only** (we never auto‑install) |

## Write — commands (Control Center, ride modes, lock)

| Pulse control | OpenDash command | Safety gate |
|---|---|---|
| Lock button | `INT_ESCL_LOCK_CMD` = 0 (CTA_LOCK) | **proven‑stopped**; waits for ESCL echo |
| Unlock (after passcode) | passcode flow → `INT_ESCL_LOCK_CMD` = 1 | passcode verified by stock service; Pulse never sees the PIN |
| Ride mode Eco/Normal/Sport/Hyper | `INT_MODE_UPDATE` | Eco is handlebar‑only on stock; confirm from live data |
| Regen Default/Low/High/Off | `REGEN_SETTINGS_UPDATE` | parked + proven‑stopped |
| Hazard toggle | `HAZARD_LIGHT_TOGGLE` | verified on the scooter |
| Hill Hold | `HILL_HOLD_TOGGLE` | |
| Smart DRL | `SMART_DRL_TOGGLE` | |
| Boost | `ADAPTIVE_POWERBOOST_TOGGLE` | |
| Open Trunk (dicky) | `VOID_UNLOCK_SEAT` | park‑only |
| Reset Trip A/B | `VOID_RESET_TRIPO_METER_A/_B` | |
| Brightness slider | dedicated brightness call | — |
| Volume slider | dedicated volume call | — |
| "Stock Dash" button | launch `com.olaelectric.hmiclient` | hand back to the stock dashboard |

## Never sent (blocked in the engine, do not wire a button to these)

- `VOID_CANCEL_DOWNLOAD`, `VOID_RETRY_DOWNLOAD`, `BOOL_INSTALL_ERROR_STAT`,
  `VOID_CHECK_INSTALL_ERROR_STAT` — anything that drives a **firmware download/install**.
- Firmware **download/install consent** is deliberately never sent — this is how the
  dashboard safely says "no" to an OTA. A rider who wants the update uses the stock dash.

---

## The safety gates (kept exactly as OpenDash has them)

1. **proven‑stopped** — a command that changes vehicle state only sends when speed is a
   *trusted* 0, never on a speed reading alone (a frozen feed must not look stopped).
2. **firmware contract** — if the scooter's software build hasn't been ridden/verified,
   commands are *held* until you allow it on screen; telemetry still shows.
3. **allow‑list** — the "never sent" commands above are refused even if a button asks.

Pulse must respect a "command refused / held / not connected" answer and show it to the
rider (your Control Center is the right place for that feedback).

---

### Still to confirm on a real scooter
A few exact event names for SOC, raw motor power, and the charging estimates differ
slightly by firmware. OpenDash already reads them; in Phase 2 we read the live names off
your scooter's build and finalise the three or four rows marked "stream" above.
