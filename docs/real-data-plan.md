# Pulse HMI — Real-Data Plan (Milestone B)
*How we make the dashboard show your scooter's real numbers. Researched 23 Dec 2026.*

## The short version
**Yes — real data is fully reachable, and it's a complete match to your design.**

Your scooter's own stock dashboard runs as a background service called **HHMIS**. On your
**Gen 3 / MoveOS 5** scooter it's the app **`com.android.hmiserverapp`** (service
`VehicleParserService`). That service already streams every number your Pulse design shows —
speed, battery %, range, power, odometer, trip, gear, ride mode, charging, temperatures,
indicators, even per-mode daily distances. Our app can **subscribe** to it and feed those
values straight into the dashboard you already built.

The hard part — discovering that service and how to read it — has already been solved by the
open-source **OpenDash** project. We follow the same proven method.

## What's reachable (your design → real source)
| Your dashboard shows | Real value from the scooter |
|---|---|
| Speed | `INT_VEHICLE_SPEED` |
| Battery % | `INT_BATTERY_SOC` |
| Range | `INT_VEHICLE_RANGE` |
| Range per mode (Ride Modes screen) | `_rangeByMode` → [eco, normal, sport, hyper] |
| Power kW (regen / discharge) | `FLOAT_VEHICLE_VOLTAGE` × `FLOAT_VEHICLE_CURRENT` |
| Odometer | `INT_VEHICLE_ODO` |
| Trip distance / avg speed | `STR_VEHICLE_DISTANCE_COVERED` / `STR_VEHICLE_AVG_SPEED` |
| Gear (P / D / R) | `STR_VEHICLE_DRIVE_MODE` + side-stand + motor-on |
| Ride mode (Eco/Normal/Sport/Hyper) | `INT_MODE_UPDATE` |
| Cruise | `BOOL_CRUISE_CONTROL_STATUS` |
| Turn signals L / R | `BOOL_LEFT_INDICATOR_STATUS` / `BOOL_RIGHT_INDICATOR_STATUS` |
| Headlight high / low | `BOOL_HIGH_BEAM_STATUS` / `BOOL_LOW_BEAM_STATUS` |
| Side stand ("Side-stand up to ride") | `BOOL_SIDE_STAND_ICON_STATUS` |
| Charging state | `INT_CHARGE_STATUS` / `CHARGING` |
| Charge rate / pack voltage / current | `FLOAT_VEHICLE_VOLTAGE`, `FLOAT_VEHICLE_CURRENT` |
| Battery / motor temperature | `FLOAT_BATTERY_EFF_TEMP`, `FLOAT_MOTOR_TEMPERATURE` |
| Time to full (TO 80% / 100%) | `INT_BATTERY_TIME_TO_FULL_CHARGE_UPDATE` |
| Efficiency (Wh/km) | `STR_RIDE_EFFICIENCY_UPDATED_FOR_THE_DAY` |
| Today's distance per mode | `STR_VEHICLE_DISTANCE_COVERED_IN_{ECO,NORMAL,SPORT,HYPER}_MODE_FOR_THE_DAY` |

**Every screen you designed can run on live data. Nothing is missing.**

As a bonus, the same service also *accepts commands* (change theme/mode/volume, lock, reset
trip A/B, hazard, DRL, etc.) — so later your Control-Center buttons could actually control the
scooter, not just display state.

## How it connects (plain version)
1. Our app already runs on the scooter screen.
2. A small native piece inside it **connects to the stock service**
   (`com.android.hmiserverapp` → `VehicleParserService`) and says "tell me when anything changes."
3. The service streams the live values as they change.
4. We pass them into your dashboard through the exact pipe we already built —
   `OpenDashBridge.update({...})`.

The dashboard itself doesn't change at all — **we just swap the simulator for the real feed.**
(That's why the simulator is our test bench: it drives the same pipe.)

## Two possible paths
- **A. Subscribe to HHMIS on the scooter — recommended.** What OpenDash does, and what fits us,
  because our app is already on the head unit. Direct, low-latency, covers every field above.
- **B. Diagnostics service on TCP `:50005` (gRPC "wifican").** The channel S1Mods and off-device
  tools use; CAN-telemetry decoding researched by the Axiom project. Better for a phone/PC reading
  remotely. We'd only fall back to it if A is blocked on your unit.

We go with **A**.

## What we reuse vs build
- **Reuse (already done by OpenDash):** discovering the service, the connection handshake, the
  per-generation field "contracts" (we have your exact **Gen 3** one), decoding the stream, and
  reconnect / service-death / safety handling.
- **Build (our part):** add that connection into our app, translate the values to your dashboard's
  field names, and call `OpenDashBridge.update()`. Moderate, well-scoped work.

## Honest risks / unknowns
- **Must be built and tested on the scooter** — the connection only exists on the real device, so
  expect a few install-and-test cycles over the hotspot.
- **Version match:** the Gen 3 contract we have is HHMIS **7.1.30**; your firmware is MoveOS 5.6.4.
  These usually line up (OpenDash has fallback handling), but we confirm it on your unit first.
- **Permissions:** OpenDash binds this service as a normal sideloaded app (no root), so reading
  should work for us too — to be confirmed on your scooter.
- **Gear P/D/R** isn't a single value; it's derived from drive-mode + side-stand + motor state.
  Simple, just noting it.

## Licensing (matters only if you ever share the app)
OpenDash and S1Mods are **GPLv3**. For **your own personal use on your own scooter**, you can use
and adapt their code freely. **If you ever distribute the APK to other people**, GPLv3 requires you
to share your source code too. (The field contracts are facts about Ola's service; Axiom's CAN
research is the more permissive Apache-2.0.)

## Next steps
1. Add the HHMIS connection to the native app (adapt OpenDash's proven layer, GPLv3).
2. Map the events → your dashboard fields → `OpenDashBridge.update()`.
3. Build **v0.4**, install, and test live on the scooter over the hotspot (iterate a few times).
4. Then wire the remaining placeholder screens (Charging / Lock) to the live feed.

---
*References: OpenDash (`in.abhijithvijayan.opendash`, GPLv3) — proven HHMIS reader + Gen 3 contract.
S1Mods (Anand `@Asjohn720`, GPLv3) — install path + `:50005` diagnostics. Axiom (`pitzel/axiom`,
Apache-2.0) — CAN telemetry research. `itsmobsys/ola-s1-rea` — `wifican` gRPC protocol.*
