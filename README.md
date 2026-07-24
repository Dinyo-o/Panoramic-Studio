# Panorama Studio

Panorama Studio is a client-side Fabric mod for Minecraft Java 1.21.11. It captures a true six-face panorama without rotating the player entity, lets you browse, rename, and delete captures in game, and turns any capture into an automatically enabled title-screen resource pack.

## Requirements

- Minecraft Java 1.21.11
- Java 21 or newer
- Fabric Loader 0.18.1 or newer
- Fabric API 0.141.5+1.21.11
- Mod Menu 17.0.0 or newer

Fabric Loader treats Fabric API and Mod Menu as required dependencies and shows its normal missing-dependency startup error if either is absent. The mod is client-only and does not need to be installed on a server.

## Use

1. Join a world or server.
2. Press `J` to open Panorama Studio, or open **Mods → Panorama Studio** in Mod Menu.
3. Choose **Capture** and wait while the six square faces and preview are processed.
4. Select a capture. Click its thumbnail for the full-screen drag-to-look panorama viewer.
5. Rename it, delete it with confirmation, or choose **Make title pack**.
6. Enter a resource-pack name. The mod creates `<name>.zip` under `resourcepacks/` and enables it automatically by default.

`J` is the mod's only key binding and is configurable in Minecraft's normal controls screen. Capture is only started from the gallery. Settings cover face resolution, supersampling, per-face warm-up renders, and automatic pack enabling; each option has an explanatory hover tooltip.

The gallery can sort by newest/oldest capture date and filter by dimension or server/single-player world.

Captures are stored in:

```text
screenshots/panorama_studio/<capture-id>/
  face_0.png ... face_5.png
  preview.png
  metadata.json
```

Generated packs contain the six square vanilla title panorama textures:

```text
assets/minecraft/textures/gui/title/background/panorama_0.png ... panorama_5.png
```

## Why this does not trip rotation checks

Minecraft's built-in 1.21.11 panorama method rotates the `LocalPlayer` six times. Panorama Studio deliberately does not call that method. It reproduces the same engine-native rendering path while changing only the protected render `Camera` rotation. Player yaw, pitch, previous yaw, and previous pitch are never written, so the cube-face directions cannot become player movement/rotation packets.

The mod still uses:

- Minecraft's panoramic screenshot mode for a hidden hand and consistent atmospheric fog;
- the existing main render target, temporarily made square;
- `GameRenderer.renderLevel`, so normal world-render hooks and shader passes participate;
- Minecraft's GPU screenshot readback and supersampling downscale.

All six directions are rendered and submitted in one main-thread burst, matching Minecraft's own panorama capture structure. No client tick or packet application can occur between faces, so entities, clouds, particles, weather, animated textures, and celestial time use one render-visible snapshot. The server is never paused or modified; packets received during the brief burst are applied normally afterward.

Capture uses a roughly 96.7° overscan and crops its center back to the exact 90° cube projection. This gives screen-space shader effects pixels beyond the saved edge instead of forcing them to sample the framebuffer border. Matching outer texels on every edge and three-face corner are then reconciled so the saved cube has identical borders. The temporary square render target, overscan FOV, and camera override are restored once all six GPU copies have been submitted. PNG cropping, seam reconciliation, and encoding run on Minecraft's I/O pool.

## Renderer compatibility

| Mod | Behaviour |
| --- | --- |
| Iris | Uses the normal Iris world/shader pipeline. Iris's time uniforms stay fixed for the burst while a fail-soft compatibility hook refreshes camera-dependent uniforms for every face. |
| Sodium | Supported; Panorama Studio enables the standard FREX “flawless frames” mode during capture. |
| Bobby | Cached chunks render normally; flawless-frames mode asks Bobby to finish loading ready cached chunks. |
| Voxy | Uses its normal main-target render path and flawless-frames queue draining. Voxy itself requires hardware/driver support that macOS does not provide. |
| Distant Horizons | Its normal `GameRenderer` hooks and LOD passes participate. A warm-up render is performed for each direction. |
| Entity Culling | Entity and block-entity culling are bypassed in memory only during the six renders and restored immediately afterward. |
| Freecam by Hashalite | The capture and its saved coordinates use Minecraft's active render camera, including Freecam and tripod camera positions. |

All compatibility integrations are optional and fail soft. Panorama Studio can only capture chunks or LOD data the client already has loaded or cached; it cannot invent terrain the server never sent. If an optional renderer is disabled or unavailable, the ordinary rendered world is captured.

## Resource-pack behaviour

Packs target resource format 75.0 for Minecraft 1.21.11 and are published as atomic `.zip` files. The ZIP and Resource Packs screen name follow the user-entered name, with only characters unsafe on Windows/macOS replaced. The description records the server or single-player world, dimension, and that the pack was made with Panorama Studio.

Enabling a new Panorama Studio pack deselects older packs carrying Panorama Studio's generated-pack marker so the latest background has deterministic priority; the older pack ZIPs are not deleted. Success is reported after Minecraft finishes a single resource reload.

Turn off **Auto-enable generated packs** if you only want the pack added to the resource-pack folder.

## Build

```bash
./gradlew clean build
```

The distributable JAR is written to `build/libs/panorama-studio-1.3.1.jar`.

## Publishing and updates

The release JAR embeds `Panoramic Studio.png` as its Fabric/Mod Menu icon and explicitly enables Mod Menu's Modrinth update checker. Upload the exact remapped JAR from `build/libs` as the primary Modrinth version file and give the Modrinth release the same version number shown by the mod. Modrinth, Mod Menu, and supported launchers can then identify the published file by its content hash and find newer compatible Fabric versions.

The project icon shown on the Modrinth website and for launcher installs sourced from the Modrinth project is managed separately by Modrinth. Upload `Panoramic Studio.png` as the project icon when creating the listing.

Run the test suite with:

```bash
./gradlew test
```

The project uses Java 21, official Mojang mappings, Fabric Loom 1.17.16, Fabric API 0.141.5+1.21.11, and Mod Menu 17.0.0.

## Known caveats

- High supersampling and heavy shader packs can use substantial VRAM. The internal render size is capped at 4096×4096.
- Six readback buffers can be outstanding during the atomic burst. At the 4096×4096 cap this matches vanilla panorama capture's roughly 384 MiB of raw GPU staging data before overhead.
- Arbitrary shader-pack temporal history, screen-space reflections, or stochastic effects cannot be made mathematically seamless for every shader, although atomic rendering and overscan remove the common movement/time and framebuffer-edge causes.
- High-resolution captures can briefly freeze the client while its render thread submits every face. This does not pause or alter a multiplayer server.
- macOS supports the mod, Iris, Sodium, Bobby, and compatible Distant Horizons builds; Voxy's own OpenGL 4.6 requirement prevents Voxy from running on macOS.

Licensed under the MIT License.
