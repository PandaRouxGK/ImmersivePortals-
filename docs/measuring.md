# Measuring and testing

Two JVM flags turn on diagnostics. Both are off by default and cost nothing when absent.

## Measure the cost of the destination view

`-Dip.fpslog=true` writes one line every half second:

```
IPFPS 269 frameTimeMs=3.717 viewMs=0.000 viewMsPerFrame=0.000 cache=true views=0
```

- `frameTimeMs`: average frame time of the last half second.
- `viewMsPerFrame`: time spent rendering the portal destination views, in milliseconds per frame. This is the number to compare.
- `cache`: true when the destination view cache is on.
- `views`: how many views were rendered in the last frame. **A sample with `views=0` measures nothing.**

`-Dip.portalViewCache=false` renders every view on every frame. Compare it with `true` (the default) to get the gain of the cache.

`-Dip.viewlog=true` adds one line per frame that says why a portal was dropped:

```
IPVIEW candidates=2 kept=0 cameraPos=(-15.30, 68.62, 17.30) range=192.0
       skipped=[... outside frustum, distance 7.8 ...]
```

Use it first when `views=0`: it tells you if the portal is missing on the client, outside the frustum, or out of range.

Procedure for a useful A/B/A/B:

1. Fixed scene: same world save, same player position, same camera rotation, same render distance, same simulation distance, vsync off and frame rate cap high (or the frame time shows the cap, not the work).
2. Check `views>0` before you record, on every round.
3. Run short alternating rounds (30 s), cache off / on / off / on / off / on. Each cache change needs a client restart because the flag is read at start.
4. Compare the median of `viewMsPerFrame` per round and the median of the round medians. If the rounds of the two conditions overlap, the result is "not shown", not "no gain".
5. Keep `frameTimeMs` as a second signal only: on a busy machine it moves for reasons that have nothing to do with the mod.

## Test entity transit

`-Dip.entlog=true` logs the non-player entity teleport path:

```
IPENT living Zombie[...] not moved through portal: lastEye=... nextEye=... dist=...
IPENT ... skipped: vehicle or player cluster
IPENT ... accepted for teleportation by portal <uuid>
IPENT teleportRegularEntity start Zombie[...] advanced=true
```

Use it to see which test rejected an entity. Projectiles add their velocity to `nextEye`, so they are detected one tick earlier than a walking mob.

A test that means something needs: a floor at the exact height of the portal opening on both sides, no player inside the portal (a player absorbs projectiles), and the entity read right after the crossing. A mob with AI on does not keep a `Motion` you set: either push it every tick, or build a corridor it has to walk through.

## Measured result: the destination view cache (removed)

Scene: world `ip-perf-2`, one 9x5 obsidian frame lit with flint and steel at
`(-5..3, 70..74, 40)` (7x3 opening), stone platform, camera at `(-1, 70, 50)`
looking at `(-1, 72.5, 40.5)`: the portal fills more than half of the screen.
Destination confirmed in the log: `dest minecraft:the_nether loadedChunks=289
visibleSections=834`. Client at 1280x720, render distance 12, simulation
distance 12, vsync off, three other Minecraft clients running on the same
machine (load average 4.6 to 7.1).

Six rounds of 30 s, cache off / on / off / on / off / on, `views>0` on every
sample (zero-view count 0 on all six rounds):

| round | cache | median viewMsPerFrame | MAD | min | max |
|---|---|---|---|---|---|
| a1 | off | 6.309 | 0.472 | 2.838 | 33.638 |
| b1 | on | 4.060 | 0.478 | 3.121 | 46.133 |
| a2 | off | 4.217 | 0.467 | 1.995 | 29.213 |
| b2 | on | 5.998 | 1.334 | 3.425 | 30.664 |
| a3 | off | 5.792 | 1.410 | 3.346 | 36.329 |
| b3 | on | 6.370 | 2.156 | 3.279 | 26.492 |

Median of the round medians: off 5.792 ms, on 5.998 ms, gain -3.6 %. The
rounds overlap (best "on" 4.060 is under worst "off" 6.309, and the reverse),
so the result is "not shown". The total frame time stays at 8.4 to 8.8 ms
(about 119 fps) on every round: it is capped on this machine and cannot carry
the comparison, only `viewMsPerFrame` can.

Verdict: the cache is not proven, so it is removed (commit reverting
452bd885). The same measurement on the small 2x3 portal seen from 6 blocks had
given 0.4 to 0.7 ms per frame, which is too small to compare.

## Test result: a crossing keeps the dimension (fixed in b19c7183)

Reported defect: a player walks through a portal, sees the other dimension, and
then comes back to the first one without touching anything.

Cause, found in the log of the report:

- The client crossed on its own, then pushed its exit point (`shift=pushed`)
  while the server computed `shift=0` for the same crossing.
- A vanilla teleport was still pending. It answered `has awaiting teleport` and
  sent a position packet tagged with the dimension the player had just left, so
  the client obeyed it and went back.

Fix, commit `b19c7183` on `port/26.4`:

- The client sends its exact exit point, and the server uses it (up to
  `MAX_CLIENT_EXIT_DEVIATION = 3.0` blocks of difference).
- A valid crossing cancels the pending vanilla teleport.
- The client ignores a position packet from another dimension for 20 ticks after
  its own crossing (`EXIT_WINDOW_TICKS`).

Test, with the final jar only (md5 `7f18115c28257e409e864817abb9d09f`, commit
`b19c7183`), in a copy of the test world rebuilt at the geometry of the report:
Overworld `(216.0, 69.5, -255.5)` to Nether `(26.0, 79.5, -35.5)`, north and
south facing, both sides opened up:

| what | result |
|---|---|
| round trips on foot, on the portal block | 22 of 22 |
| crossings in the log | 52 (`IPEXIT player` 52) |
| `IPEXIT server exit` | 52, all `source=client delta=0.000` |
| `stuck=true` | 0 |
| `has awaiting teleport` | 0 |
| `IPEXIT ignore stale position packet` | 0 |
| `Loading terrain` | 0 (no loading screen on any crossing) |
| `Client Changed Dimension` | 55 = 52 crossings + 3 `/portal tp` of the test setup |

Three checks of the report in the same world:

- the view: the nether room is visible through the obsidian frame of the
  overworld side;
- an arrow summoned in the overworld at `(216, 70, -253)` is found in the nether
  at `(26.0, 77.05, -38.66)`, on the floor;
- a zombie summoned in the overworld at `(216, 67, -253.6)` is found in the
  nether at `(24.76, 77.0, -40.22)` with `OnGround: 1b`.

The `stuck=true` path was proven with the same jar in the world `ip-perf`:
4 crossings with `IPEXIT player ... stuck=true reason=solid-blocks` followed by
`IPEXIT server exit ... source=client delta=0.263` and `delta=0.048`. It could not
happen at the coordinates of the report: there the exit point always falls
inside the opening of the portal, and a solid block in that cell refuses the
crossing before the exit search runs (`NO CROSS`, no `IPEXIT` line).

**Not tested: the real save.** The world of the report (`saves/IP`) is on a
Windows PC and is absent from this machine. No save here has a world named `IP`,
none has the region `r.6.-8.mca` around `216 -255`, and the player UUID
`5db13137-99f6-4f86-ab97-2438a005987b` appears only in
`create-tabs-test/saves/CreateTabsTest`, which has no chunk at that place. The
result above comes from a rebuild of the geometry, not from his file.

To replay it if the defect comes back:

1. Copy the `saves/IP` folder into a Fabric instance with the final jar, on a
   port that is not in use.
2. Run `IP_PRESET=report python3 tools/ipdrive.py 20` (script in `tools/` at the
   root of the project, outside this repository). It walks the round trips on
   foot, repositions with `/portal tp` and prints `crossed` or `NO CROSS` for
   each leg.
3. Count the lines of the crossing in `logs/latest.log`:
   `grep -c 'IPEXIT server exit'` and `grep -c 'stuck=true'`.

## Test result: a crossing refused by the arrival lock (fixed in acd5ea5e)

Reported defect: sometimes the player goes through the portal plane and the
dimension does not change. It happens more often when crouching, when jumping,
and when crossing several times quickly in a row.

Cause, found in the crossing code and confirmed by the test below:

- The arrival lock (`PortalTeleportLock`) was tested before the crossing
detection. On the frame where the eye passed the plane but stayed less than
5 cm past it, the lock refused the crossing and the frame still moved its
start point (`lastPlayerEyePos`) past the plane. The next frame no longer
segments the plane, so that crossing was lost for good.
- The lock measured its side from the eye. The eye height changes with the
pose (lower when crouching), so the same crossing did not see the same side
when sneaking.
- The portal cooldown was not the cause: every refused frame in the log had
`cooldown=0`.

Fix, commit `acd5ea5e` on `port/26.4`:

- A detected crossing refused by the lock is kept: `crossingRefusedByLock`
freezes `lastPlayerEyePos` until the lock lets the crossing through or the
player walks back out of the plane.
- The lock side is measured from the centre of the body
(`getBoundingBox().getCenter()`), not from the eye, and `arm` projects the
plane point onto the body centre.

Test, in the test world `ip-killian` (internal name `ip-perf`) rebuilt at the
geometry of the report: Overworld `(216.0, 69.5, -255.5)` to Nether
`(26.0, 79.5, -35.5)`, 2x3 portals with opposite normals, floors on both sides,
client driven through mcpfabric on port 25991. A passage is lost only when the
player stays on the far side of the plane for 6 ticks without a dimension
change. The same script ran on the old jar (b3f305a6, sha256 `393a0e7e...`) and
on the fixed jar (commit `acd5ea5e`, sha256
`022e276ab557b055d684aee1f3e7050ac9eb9cdf02d609dd2a60174f7a4408fb`, 3 757 442 o):

| gesture | old jar | fixed jar |
|---|---|---|
| normal sprint, 20 round trips (40 passages) | 40 passages, 40 changes, 0 lost | 40 passages, 40 changes, 0 lost |
| sneak-sprint, 15 passages target | 18 passages, 15 changes, 3 lost | 15 passages, 15 changes, 0 lost |
| jump-sprint, 15 passages target | 16 passages, 15 changes, 1 lost | 15 passages, 15 changes, 0 lost |
| quick back-and-forth across the plane | 0 lost | 0 lost |

Final campaign with the fixed jar, all four gestures together:

| what | result |
|---|---|
| `IPEXIT player` | 88 |
| `IPEXIT server exit` | 88, all `source=client` |
| `Client Changed Dimension` | 92 = 88 crossings + 4 `/portal tp` of the setup |
| lost passages | 0 |
| `stuck=true` | 0 |
| `Loading terrain` | 0 |
| passages in one wall-clock second | max 7 (normal), 6 (sneak); 8 seconds with at least 5 |

The client and the server agreed at the end (both Nether `(26.0, 77.0, -31.45)`).
The cause was reproduced on the old jar only when sneaking (3 of 18)
and jumping (1 of 16): the normal sprint run did not lose a passage in this
test, so the bug is rare and the old counts are not a fixed rate.

**Not tested: the real save.** The save of the report (`saves/IP`) is still on
the Windows PC and absent from this machine; this result comes from the rebuilt
geometry. The two portals are entities and do not survive a client stop
without a save, so `tools/ipsetup.py` rebuilds them before each campaign.

To replay the test:

1. Start a Fabric instance with the jar and the mcpfabric bridge on port 25991
   or 25992 (not 25651, 25671 or 25681).
2. Join `sp:ip-killian`, then `python3 tools/ipsetup.py`.
3. Run `python3 tools/ipfast.py <normal|sneak|jump|wiggle> <passes> <tag>` for
   each gesture, then count `IPEXIT player`, `IPEXIT server exit`,
   `Client Changed Dimension`, `stuck=true` and `Loading terrain` in
   `logs/latest.log`.
