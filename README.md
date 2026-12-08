# Immersive Portals Continued — Sable sub-level transit

This repository is a fork of [Immersive Portals Continued](https://github.com/TIGXR/ImmersivePortals-)
(26.3 Fabric) with an integration for [Sable](https://github.com/ryanhcode/sable) sub-levels: a Sable
ship (a moving block structure) can pass through a Nether/Overworld portal with its passengers.

The transit is a **rigid hand-off**: when the ship's center crosses the portal plane, the ship is
serialized with Sable's own format, allocated in a free plot of the destination level and loaded
there. Its UUID, name, user data, pose and linear/angular velocities are preserved; entities standing
on it (and players tracking it) are teleported with Immersive Portals' seamless player teleportation.
The source ship is removed after the passengers have moved.

## What the fork adds

- `SableSubLevelTransit`: server-side detection of a sub-level crossing a portal plane and transfer
  of the ship + cargo to the destination level.
- `SableTransitClient`: clears the tracked sub-level on the client when the player changes dimension,
  before the next movement packet is sent in the old ship's plot coordinates.
- Conditional collision routing: when Sable is loaded, the cross-portal collision is applied from
  `Entity.collide` instead of `Entity.move` (both mods target the same call).
- Sable-compatible client plot allocation (`MixinSubLevelContainer_ClientAllocate`) and sub-level
  inclusive entity getters.
- A guard in IPC's client chunk storage: an undecodable Sable plot chunk received for a level the
  client is leaving is ignored instead of disconnecting the client with a network protocol error.
- A guard for Fabric's level-extraction listeners during portal views: listeners that require a
  level state (Create's schematic/track/value-box overlays) are skipped instead of throwing a
  NullPointerException every frame and leaving the portal view black.

## Requirements

- Minecraft **26.3**, Fabric Loader, Fabric API, Java **25**.
- **Sable** `2.0.6` for 26.3 (fabric) at runtime, with its companion/Veil dependencies. Without Sable
  the mod behaves like the upstream Immersive Portals Continued.
- To build, the Sable port's build outputs must exist at the paths used by `build.gradle`:
  `forks/sable/build/libs`, `forks/sable/companion/build/libs` and
  `forks/veil/build/libs` (sibling directories of this repository in the workspace).
  Alternatively, point the three `compileOnly files(...)` entries at your own Sable jars.

## Build and install

```bash
cd mods/ipc-sable
./gradlew build -x test --no-daemon
cp build/libs/immersive-portals-26.3.0-beta.1-mc26.3-fabric.jar <instance>/mods/
```

Install the Sable fabric jar in the same `mods` folder. No configuration is needed: the integration
is enabled automatically when Sable is present (`Sable sub-level portal transit enabled` in the log).

## In-game check

1. Build a Nether portal frame (the 2×3 opening works; larger frames are fine) and light it.
2. Assemble a Sable ship with `/sable assemble area <from> <to>` in front of the portal, on a floor
   aligned with the opening.
3. Stand on the ship, then push it through with
   `/sable physics impulse @e linear 0 0 100 global` (or a translation).
4. The log reports `Transferred sub-level <uuid> from ... to ... (N entities)`; the ship and the
   player arrive at the mapped position on the other side, and the client stays connected.

## Current limitations

- Rigid hand-off only: the ship is fully on one side at a time. There is no physical straddle where
  half the ship is in each dimension.
- A ship that is linked to other sub-levels (jointed structures) is not transferred.
- The ship must fit through the portal opening; a hull colliding with the frame stops at the frame.
- An observer standing next to the portal does not see the ship through the portal view; Sable only
  renders tracked sub-levels for the tracking player. The ship itself crosses correctly.
- Dimension stacking and other IPC features are unchanged and out of scope for this fork.

Upstream project and credits follow.

---

# Immersive Portals Continued

> **The most up-to-date, actively maintained fork of Immersive Portals**, updated and stabilized for modern Minecraft (**26.1**, **26.2** & **26.3**) with **Fabric**, **NeoForge**, and **MinecraftForge**, Blaze3D/RenderPearl, Sodium, and Iris support.

See through portals, walk across dimensions with zero loading screens, and build non-Euclidean spaces — with full support for modern Fabric, NeoForge & Forge, plus Sodium and Iris shaders (Fabric & NeoForge).

![See-through Nether portal in Minecraft with shaders](docs/images/immersive-portals-showcase.jpg)

## Links

- **Download on CurseForge:** https://www.curseforge.com/minecraft/mc-mods/ipc
- **Download on Modrinth:** https://modrinth.com/mod/ipc
- **Wiki:** https://labs.tigxr.com/wiki/immersive-portals/
- **Discord (Support, Releases & Bug Reports):** https://discord.gg/jbpVurfmjn
- **Patreon:** https://www.patreon.com/c/TIGXRLabs

> Additional Minecraft versions and mod loaders will be supported if there is enough demand.

## Extensive, Up-to-Date Wiki & Addon Ecosystem

- **Vast, Updated Wiki:** Check the [Immersive Portals Continued Wiki](https://labs.tigxr.com/wiki/immersive-portals/) for comprehensive, up-to-date documentation covering every feature in this release — multi-loader setup, Sodium & Iris shader pairing, Vivecraft VR, Portal Wand, Dimension Stack, World Wrapping, custom portal datapacks, `/portal` commands, and every config option.
- **Make Addons & Port Classic Addons:** We actively welcome community developers to build new addons or port classic Immersive Portals addons (such as scale, gravity, and gameplay extensions) to Minecraft `26.1`–`26.3`! Join the [Discord](https://discord.gg/jbpVurfmjn) or open a PR/issue here to get involved.

## What's New in 26.1, 26.2 & 26.3

- **Multi-Loader (Fabric, NeoForge & Forge):** Native **Fabric**, **NeoForge**, and **MinecraftForge** support across **Minecraft 26.3, 26.2, and 26.1 / 26.1.1 / 26.1.2** (`common/`, `fabric/`, `neoforge/`, `forge/`, and multi-loader `dimlib`).
- **Blaze3D & RenderPearl Portal Renderer:** Rebuilt for Minecraft 26.1/26.2's Blaze3D pipeline and updated for Minecraft 26.3's RenderPearl API (OpenGL & Vulkan), with Reverse-Z (26.2/26.3) and Standard-Z (26.1) oblique near-plane clipping, dynamic ring-buffer growth, VR/Vivecraft stereo camera fixes, and nested portal/mirror rendering.
- **Modern Shader & Mod Compatibility:** First-class compatibility with **Sodium 0.9.x**, **Iris 1.11.x & 1.12.x** (pooled per-dimension shader pipelines & shaderpack support on Fabric/NeoForge), **Voxy**, **Euphoria Patcher**, **EntityCulling**, **Litematica**, **Fancy World Animations**, and **Sound Physics Remastered**.
- **Bundled DimLib 1.2.0 & Lightweight Config UI:** Ships with **DimLib 1.2.0** bundled via Jar-in-Jar on all three loaders (no external MidnightLib dependency). **Cloth Config** is bundled on Fabric and NeoForge, while Forge includes a lightweight built-in vanilla Minecraft config screen backed by the exact same `config/immersive_portals.json` file (no Cloth Config required on Forge).
- **All Core Features Intact:** See-through Nether & End portals, mirrors, seamless teleportation, cross-portal sounds, cross-portal block/entity interaction, Portal Wand, Dimension Stack, World Wrapping, Isometric View, and custom `/portal` commands.

## Requirements & Compatibility

- **Minecraft:** `26.3`, `26.2`, and `26.1` / `26.1.1` / `26.1.2`
- **Mod Loader:** Fabric Loader (`>= 0.20.1`) + Fabric API, NeoForge (`26.1` / `26.2` / `26.3`), **or** MinecraftForge (`26.1`–`26.1.2` / `26.2` / `26.3`)
- **Java:** 25+
- **Memory:** 4 GB+ RAM recommended
- **Dependencies:** **DimLib 1.2.0** is bundled on all loaders (no MidnightLib required). **Cloth Config** is bundled on Fabric and NeoForge; Forge uses a built-in vanilla config screen.
- **MC 26.3 Sodium + Iris Pairing Note:** On Minecraft **26.3**, **Sodium `0.9.3+mc26.3` requires Iris `> 1.12.0`** — use **Iris `1.12.3+mc26.3`** (Iris `1.11.7` requires Sodium `0.9.2`).

## Building from Source

```bash
# Build and test all loaders (common, Fabric, NeoForge, and Forge)
./gradlew clean test build

# Build a specific loader only
./gradlew :fabric:build
./gradlew :neoforge:build
./gradlew :forge:build
```

The packaged mod JARs are output to:
- `fabric/build/libs/`
- `neoforge/build/libs/`
- `forge/build/libs/`

> ### ❤️ Thank You to the Original Creator
>
> **[Immersive Portals](https://modrinth.com/mod/immersiveportals)** by **[qouteall](https://modrinth.com/user/qouteall)** is easily one of the most groundbreaking Minecraft mods ever created.  
> Huge thank you to **qouteall** and the **iPortalTeam** for open-sourcing this incredible project under Apache-2.0 and making continued ports like this possible. 🙏

## Credits & License

Licensed under the **Apache License 2.0** (see [LICENSE](LICENSE)).  
Original mod by **qouteall** & **iPortalTeam**, prior 26.x porting by **Dynamotivation**, **CaseBacon**, and **Kurokekkon**, maintained by **TIGXR Labs**.
