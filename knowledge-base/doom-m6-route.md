# Doom M6 route reference notes

Date: 2026-11-25. Branch: `feature/doom-port`.

Reference read-only clone: `/tmp/doom-refs/chocolate-doom` (Chocolate Doom,
GPL-2.0; not vendored). Findings are semantic citations only; no source copied.

## Doom semantics used

- `PLAYERRADIUS 16*FRACUNIT`, `USERANGE 64*FRACUNIT`:
  `src/doom/p_local.h:43,53`.
- `P_TryMove` blocks on `tmceilingz - tmfloorz < height` (player height 56)
  and step up >24: `src/doom/p_map.c:478-545`; `P_CheckPosition`
  `p_map.c:402-470`; `PIT_CheckLine` `p_map.c:206-280`.
- `P_UseLines` traces 64 along facing, front side, first special:
  `p_map.c:1173-1190`; `PTR_UseTraverse` `p_map.c:1138-1166`.
- Door: `VDOORSPEED=2*FRACUNIT`, `VDOORWAIT=150`: `p_spec.h:361-362`;
  `EV_DoDoor` `p_doors.c:247-330`; `EV_VerticalDoor` `p_doors.c:329-570`.
  Types 1/28 normal, 28 red key, 31/103 stay open, 46 GR fire.
- Lift: `PLATWAIT=3`, `PLATSPEED=1*FRACUNIT`, downWaitUpStay speed 4/tick,
  wait 105: `p_spec.h:301-302`; `p_plats.c:45-230`. Types 62 S1, 88 W1.
- `P_CrossSpecialLine` `p_spec.c:513+`; `P_ShootSpecialLine`
  `p_spec.c:980-1035`; `P_UseSpecialLine` `p_switch.c:258-470`.

## Route model

State is `(sector, keys, open_gate_mask)`. Door/lift/floor lines are gates:
`USE`/`FIRE` stays in the sector and opens the target; `CROSS` moves and
opens. Movement requires opening >=56 and step <=24 unless the edge is an
open lift. E1M2 requires key sector 62 before red doors L527/L528, lift
L715/L869, and switch L777 (103 tag12) which opens sector 124 without
crossing it. String-pulling is capped at 32 units; clearance margin is 22.

## Deliberate limits

P0 implements the route subset: doors 1/28/31/103, lifts 62/88, W1 36/88,
GR 46, exit 11, key pickup. Door auto-close/wait timing, full lift timing,
HUD, sector damage and flash transition remain P1. `use_line` is 64 units and targeted; the legacy scanning `use()` remains 96 for
tape probes only.
