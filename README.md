# Immersive Portals Continued

> **The most up-to-date, actively maintained fork of Immersive Portals**, updated and stabilized for modern Minecraft (**26.1**, **26.2**, **26.3** & **26.4**) with **Fabric**, **NeoForge**, and **MinecraftForge** (`26.1`–`26.3`), Blaze3D/RenderPearl (OpenGL & Vulkan), Sodium, and Iris support.

Immersive Portals rend les portails transparents : on voit la destination à travers le
portail, et on traverse une dimension sans écran de chargement.

## Le portage

Ce dépôt est un fork de Killian (PandaRouxGK). La branche de travail est `port/26.4`.
Elle porte le mod de Minecraft 26.3 vers Minecraft 26.4 sur Fabric. Rien n'est fusionné
dans la branche par défaut (`main`). Le dernier tag de cette branche est
`v26.4.0-beta.2`.

Le README d'origine de l'amont reste lisible ici :
https://github.com/TIGXR/ImmersivePortals-

## L'amont

- Mod d'origine : Immersive Portals, par qouteall et iPortalTeam, licence Apache-2.0
  (voir `LICENSE`).
- Projet repris : `TIGXR/ImmersivePortals-` (Immersive Portals Continued), avec les
  ports 26.x de Dynamotivation, CaseBacon et Kurokekkon, maintenus par TIGXR Labs.
- Repris tel quel : les portails traversables, les miroirs, les sons et interactions à
  travers un portail, le Portal Wand, la Dimension Stack, le World Wrapping et les
  commandes `/portal`. DimLib 1.2.0 reste embarqué.

## Versions du parc

Minecraft 26.4, Fabric Loader 0.20.1, Loom 1.19.7, Fabric API 0.169.3+26.4, Sodium
mc26.4-0.9.4-fabric, Java 25, backend Vulkan, GPU Intel Arc A750.

Le dépôt contient aussi les modules NeoForge et Forge. Ce port et ses tests concernent
Fabric 26.4.

## Build

```sh
./gradlew :fabric:build
```

Les jars sortent dans `fabric/build/libs/`. Le build complet des trois loaders est
`./gradlew clean test build`.

## Le jar

- Fichier : `fabric/build/libs/immersive-portals-26.4.0-beta.2-mc26.4-fabric.jar`
- Taille : 3 757 228 octets
- SHA-256 : `393a0e7eaae7bfd246974a1b11878f6478aec5fbf8256248ac4d0f4b9a21363e`

Le jar est déjà construit. Il n'a pas été reconstruit pour ce README.

## Changements du port

- `b19c7183` — garde une traversée quand le serveur tient encore l'ancienne position :
  le client envoie son point d'arrivée, le serveur l'utilise, et une traversée valide
  annule le téléport vanilla en attente.
- `9a87ec6a` — écrit le résultat du correctif de traversée et comment le rejouer
  (`docs/measuring.md`).
- `2ba170b2` — débloque un portail quand l'entité atteint l'autre côté.
- `3f6b9d06` — garde la sortie du joueur côté serveur aussi.
- `4a93d8f6` — laisse un joueur se tenir dans le plan d'un portail.
- `c8d4deae` — sort à une demi-largeur après le plan, et non à 0,6 bloc.

## Tests en jeu

Cas du rapport : un joueur traverse, voit l'autre dimension, puis revient sans rien
toucher. Le monde de test a été reconstruit à la géométrie du rapport, Overworld
(216,0 ; 69,5 ; −255,5) vers Nether (26,0 ; 79,5 ; −35,5), avec le jar final.

- Allers-retours à pied sur le bloc de portail : 22 sur 22.
- Traversées dans le journal : 52 (`IPEXIT player` 52).
- `IPEXIT server exit` : 52, toutes `source=client delta=0.000`.
- `stuck=true` : 0. `has awaiting teleport` : 0. `Loading terrain` : 0.
- `Client Changed Dimension` : 55, soit 52 traversées et 3 `/portal tp` du montage.
- Une flèche invoquée en Overworld à (216 ; 70 ; −253) se retrouve dans le Nether à
  (26,0 ; 77,05 ; −38,66), au sol.
- Un zombie invoqué à (216 ; 67 ; −253,6) se retrouve à (24,76 ; 77,0 ; −40,22),
  `OnGround: 1b`.
- Chemin `stuck=true` prouvé dans le monde `ip-perf` : 4 traversées, puis
  `source=client delta=0.263` et `delta=0.048`.

Non testé : la sauvegarde réelle du rapport (`saves/IP`) est sur un PC Windows et
absente de cette machine. Le résultat vient d'une reconstruction de la géométrie.

Le cache de vue de destination a été mesuré puis retiré : six tours de 30 s, cache
off/on/off/on/off/on, médiane des médianes 5,792 ms contre 5,998 ms, soit −3,6 %. Les
tours se recouvrent, donc le gain n'est pas démontré.

## Ce qui reste ouvert

- Le cache de vue n'est pas prouvé et a été retiré. Le coût de la vue de destination
  reste à mesurer sur une scène stable.
- La sauvegarde du rapport reste à rejouer sur la machine d'origine.
- Les modules NeoForge et Forge ne sont pas testés par ce port sur 26.4.

## Rappel

Rien n'est fusionné dans la branche par défaut. Ce fork vit sur `port/26.4`.

## Credits & License

Licensed under the **Apache License 2.0** (see [LICENSE](LICENSE)).
Original mod by **qouteall** & **iPortalTeam**, prior 26.x porting by **Dynamotivation**, **CaseBacon**, and **Kurokekkon**, maintained by **TIGXR Labs**.
