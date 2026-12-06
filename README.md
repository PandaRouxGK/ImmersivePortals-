# Immersive Portals Continued

> **The most up-to-date, actively maintained fork of Immersive Portals**, updated and stabilized for modern Minecraft (**26.1**, **26.2** & **26.3**) with **Fabric**, **NeoForge**, and **MinecraftForge**, Blaze3D/RenderPearl, Sodium, and Iris support.

See through portals, walk across dimensions with zero loading screens, and build non-Euclidean spaces — with full support for modern Fabric, NeoForge & Forge, plus Sodium and Iris shaders (Fabric & NeoForge).

![See-through Nether portal in Minecraft with shaders](docs/images/immersive-portals-showcase.jpg)

## Links

- **Download on Modrinth:** https://modrinth.com/mod/ipc
- **Discord (Support, Releases & Bug Reports):** https://discord.gg/jbpVurfmjn
- **Wiki:** https://labs.tigxr.com/wiki/immersive-portals/
- **Patreon:** https://www.patreon.com/c/TIGXRLabs

> Additional Minecraft versions and mod loaders will be supported if there is enough demand.

## What's New in 26.1, 26.2 & 26.3

- **Multi-Loader (Fabric, NeoForge & Forge):** Clean multi-loader architecture (`common/`, `fabric/`, `neoforge/`, `forge/`, and multi-loader `dimlib`) shipping first-class Fabric, NeoForge, and MinecraftForge builds for Minecraft 26.1, 26.2, and 26.3.
- **Blaze3D & RenderPearl Portal Renderer:** Rebuilt for Minecraft 26.1/26.2's Blaze3D pipeline and updated for Minecraft 26.3's RenderPearl API (OpenGL & Vulkan), with Reverse-Z (26.2/26.3) and Standard-Z (26.1) oblique near-plane clipping, dynamic ring-buffer growth, VR/Vivecraft stereo camera fixes, and nested portal/mirror rendering.
- **Modern Shader & Mod Compatibility:** First-class compatibility with **Sodium 0.9.x**, **Iris 1.11.x & 1.12.x** (pooled per-dimension shader pipelines & shaderpack support on Fabric/NeoForge), **Voxy**, **Euphoria Patcher**, **EntityCulling**, **Litematica**, **Fancy World Animations**, and **Sound Physics Remastered**.
- **Embedded DimLib & Lightweight Config UI:** Ships with DimLib bundled via Jar-in-Jar on all three loaders (no external MidnightLib dependency). Fabric and NeoForge bundle Cloth Config, while Forge includes a lightweight built-in vanilla Minecraft config screen backed by the exact same `config/immersive_portals.json` file (no Cloth Config required on Forge).
- **All Core Features Intact:** See-through Nether & End portals, mirrors, seamless teleportation, cross-portal sounds, cross-portal block/entity interaction, Portal Wand, Dimension Stack, World Wrapping, Isometric View, and custom `/portal` commands.

## Requirements

- **Minecraft:** `26.1`–`26.1.2` / `26.2` / `26.3`
- **Mod Loader:** Fabric Loader (`>= 0.20.1`) + Fabric API, NeoForge (`>= 26.1` / `26.2` / `26.3`), **or** MinecraftForge (`26.1` / `26.2` / `26.3`)
- **Java:** 25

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
