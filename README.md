# Immersive Portals Continued

> **The most up-to-date, actively maintained fork of Immersive Portals**, updated and stabilized for modern Minecraft (**26.2** & **26.3**) with Fabric, Blaze3D/RenderPearl, Sodium, and Iris support.

See through portals, walk across dimensions with zero loading screens, and build non-Euclidean spaces — with full support for modern Fabric, Sodium, and Iris shaders.

![See-through Nether portal in Minecraft with shaders](docs/images/immersive-portals-showcase.jpg)

## Links

- **Download on Modrinth:** https://modrinth.com/mod/ipc
- **Discord (Support, Releases & Bug Reports):** https://discord.gg/jbpVurfmjn
- **Wiki:** Coming soon (meanwhile, see the [original Immersive Portals Wiki](https://qouteall.fun/immptl/wiki/))
- **Patreon:** https://www.patreon.com/c/TIGXRLabs

> Additional Minecraft versions and mod loaders will be supported if there is enough demand.

## What's New in 26.2 & 26.3

- **Blaze3D & RenderPearl Portal Renderer:** Rebuilt for Minecraft 26.2's Blaze3D pipeline and updated for Minecraft 26.3's RenderPearl API (OpenGL & Vulkan), with Reverse-Z projection, oblique near-plane clipping, dynamic ring-buffer growth, and nested portal/mirror rendering.
- **Modern Shader & Mod Compatibility:** First-class compatibility with **Sodium 0.9.x**, **Iris 1.11.x** (pooled per-dimension shader pipelines & shaderpack support), **Voxy**, **Euphoria Patcher**, **EntityCulling**, **Litematica**, **Fancy World Animations**, and **Sound Physics Remastered**.
- **Embedded DimLib:** Ships with DimLib bundled directly — no external MidnightLib dependency required.
- **All Core Features Intact:** See-through Nether & End portals, mirrors, seamless teleportation, cross-portal block/entity interaction, Portal Wand, Dimension Stack, World Wrapping, Reverse-Z Isometric View, and custom `/portal` commands.
- **Clean, Modern UX:** Legacy warnings, broken popups, and outdated 1.19–1.21 stubs removed.

## Requirements

- **Minecraft:** `26.2` / `26.3`
- **Mod Loader:** Fabric Loader (`>= 0.20.1`)
- **Dependencies:** Fabric API
- **Java:** 25

## Building from Source

```bash
./gradlew build
```

The packaged mod JAR will be output to `build/libs/`.

> ### ❤️ Thank You to the Original Creator
>
> **[Immersive Portals](https://modrinth.com/mod/immersiveportals)** by **[qouteall](https://modrinth.com/user/qouteall)** is easily one of the most groundbreaking Minecraft mods ever created.  
> Huge thank you to **qouteall** and the **iPortalTeam** for open-sourcing this incredible project under Apache-2.0 and making continued ports like this possible. 🙏

## Credits & License

Licensed under the **Apache License 2.0** (see [LICENSE](LICENSE)).  
Original mod by **qouteall** & **iPortalTeam**, prior 26.x porting by **Dynamotivation**, **CaseBacon**, and **Kurokekkon**, maintained by **TIGXR Labs**.
