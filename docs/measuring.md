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
