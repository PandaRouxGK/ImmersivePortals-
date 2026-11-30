# DimLib (subproject)

This directory is a fork of [iPortalTeam/DimLib](https://github.com/iPortalTeam/DimLib)
(adapted from the embedded 26.x port in `Kurokekkon/ImmersivePortalsMod` / upstream `1.21.3`
commit `467e83b5`), maintained in-tree as a Gradle subproject (`:dimlib`) for Minecraft 26.2.

Boundaries that are kept on purpose:

* It stays a separate Fabric mod: mod id `dimlib`, its own `fabric.mod.json`,
  entrypoints (`DimLibEntry`, `DimLibEntryClient`, `DimLibModmenuIntegration`)
  and mixin config (`dimlib.mixins.json`).
* It is built as the Gradle subproject `:dimlib` and nested into the
  Immersive Portals jar with Loom's `include`.
* Package `qouteall.dimlib` is unchanged, so the public `DimensionAPI` is unchanged.
* MidnightLib dependency was replaced with lightweight Gson persistence (`config/dimlib.json`)
  and a vanilla `DimLibConfigScreen` so DimLib adds zero extra runtime mod dependencies.
* `LICENSE` is the upstream Apache-2.0 license file.
