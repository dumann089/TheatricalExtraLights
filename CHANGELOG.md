# Changelog

## Version 1.5.9 (Released) — mc 1.20.1
- Gobo Wheel: Added the `indexedGoboWheelAnimation` config option to enable or disable indexed gobo wheel animation (default: `true`).

## Version 1.5.8 (Unreleased) — mc 1.20.1

Crowd menu key is now J (K stays with the Show Recorder).

- Lens flare on the horizontal scroller, vertical scroller, big scroller and DWT panel (one flare per cluster of lenses).
- Camera depth of field rewritten: it now uses the real scene depth (it was being cleared before the effect ran), a thin-lens blur that grows with zoom and aperture, and a focus target (lock on entity or block, manual, or autofocus). New keys G/H/V/B/N/M; focus and aperture are synced so the jumbotron and switcher show the same focus.
- Camera zoom and exposure are restored when you operate a camera again (and saved with the entity).
- Jumbotron keeps updating while you operate the camera it shows, and its frame rate no longer drops with distance.
- Lens flare on the big, horizontal and vertical scrollers and the DWT panel is now drawn per lens quad (was one per cluster).
- Gel scroller modes (big, horizontal, vertical): lens colour/intensity and the projected light now fade smoothly with the same speed as the other fixtures (Colour Transition Speed), instead of jumping when the gel changes.
- Gobo wheel follows the DMX value continuously (`goboPos`): each gobo is whole and static at its DMX point (`slot * 255 / (n - 1)`), and between two gobos part of each is shown. The integer slot (`getGobo()`) is unchanged. Fixtures without `goboPos` (Par56, LED Fountain) keep the timed animation. The Par Scroller colour wheel follows its DMX channel the same way.
- Gobo wheel: the volumetric beam of the Scan, Mini Scan, Pro Spot, VL6C, Mini Spot, Profile 3 and Iris 700 also follows `goboPos` now (only the floor projection did before).
- Video switcher cut is a true step: the new camera's zoom and exposure apply from the first frame.

- Lens core (the whitish centre in the lens hole): the pure-colour quad keeps the Shimmer bloom, and the lighter core (same colour, much lighter, same size, no bloom) is now queued and drawn at the end of the frame. Before, it lived in the beam buffer, which the raymarch pass flushes before drawing (so the core was covered), and which depended on lazy-renderer order (distance) in slice beams.
- Same lens core fix for the big, horizontal and vertical scrollers (each lens quad).
- Lens flare size no longer changes with distance: it has a fixed world size (lens size x the Size option) instead of scaling with distance after a few blocks.
- Lens flare Size option goes up to 10x (was 3x).
- Shimmer bloom is softer (no more pixelated look): the mod swaps Shimmer's bloom post chain for `bloom_unreal_smooth.json` (bilinear first pass, two blur passes per level) with a composite that upsamples the low-res levels with a 3x3 tent filter.
- Jumbotron picture no longer changes with the game window size: the feed pass uses a fixed 16:9 projection and copies the whole frame (before, a window narrower than 16:9 cropped and zoomed it). A camera you are operating still shows your own 16:9 crop.
- Shimmer bloom blurrier: bigger blur radii, 1.5-texel tent upsample, and the bloom source (`HighLight`) is no longer pasted with a hard, stair-stepped edge (5x5 tent, alpha-weighted).
- **Show Master is now the single animation tool** (Animation Synchronizer + Show Master merged). Click opens a menu with three tabs, each with play/stop: Cameras (pick each camera's recording, as before), Switchers (play/stop each video switcher's recorded sequence) and Crowd (the crowd's recorded sequence), plus Play all / Stop all for everything in the same server tick. Shift+click stops everything without opening the menu. The `animation_synchronizer` id is kept as a hidden alias of the same tool so existing items keep working.
- Camera recordings now also save depth of field: focus mode (auto / target / manual distance), the focus target and the aperture, on every frame. A target (entity or block) is recorded as its world position and followed on playback, both in the camera menu playback and in the Show Master's synced playback. Old recordings still load (autofocus, f/2.8). Frames grew from 9 to 15 columns, so playback chunks are 450 frames (was 700) to stay under the packet size limit.



- **Show Master (item)**: um clique dá play em todas as animações de uma vez (câmeras armadas, sequências de todos os Video
  Switchers carregados e a sequência do público); agachado + clique para tudo.
- **Depth of field nas câmeras**: desfoque com foco automático na câmera do operador, no feed do jumbotron e na mesa de corte.
  Liga/desliga e intensidade na tela de configurações.
- **Lens flare** agora é ocultado por blocos, entidades e qualquer coisa à frente (teste de profundidade).
- **Público** é desenhado antes das beams (slice e raymarch), então elas não ficam mais atrás da multidão.
- **Público (bloco Crowd Member)**: bloco com modelo de jogador, skin aleatória a cada colocação (48 skins), animações
  individuais e dessincronizadas (tranquilo, música calma, festa, frenesi; em pé ou sentado), transição suave entre elas, olhar
  fixo em jogador/entidade e menu global (tecla J) com gravador de sequências (REC/PLAY/LOOP), no molde do Video Switcher.
- **Público em grupos (GPU)**: cada seção de chunk vira um buffer estático animado no shader (`crowd_gpu`), sem reenviar
  vértices por quadro. Recebe a projeção do **gobo** e as luzes do **Shimmer**. Se falhar ou houver shader pack, volta ao
  caminho por block entity (com lote único por quadro).
- **Lens flare**: estrela de 8 raios nas lentes (cor/intensidade da fixture) com o bloom do Shimmer. Só aparece quando a câmera
  olha direto pra lente (dentro do cone do feixe, lente perto do centro da tela, sem blocos no caminho). Configuração:
  `lensFlare*` no JSON de config.

## Version 1.5.7 (Unreleased) — mc 1.20.1

- New Curtain System with Images (With Roll and Wipe Modes)
- New firework: AirBurst
- A "Show Recorder & Playback" menu for recording DMX signals and playing them back in-game (press the 'K' key to open the menu)
- The Fixture Wrench can now move fireworks

## Version 1.5.6 (Unreleased) — mc 1.20.1
- New beam raymarch effect called "Raymarch 2"
- New 9-channel mode (Intensity, Color Wheel, Strobe/Shutter, Focus, Pan, Tilt, Gobo, Zoom, and Gobo Rotation) for gobo fixtures
- Fixtures that use a color wheel feature 8 colors (White, Red, Blue, Green, Yellow, Orange, Cyan, and Magenta) and also support "split" color slots
- New tool: Fixture resizer – changes the size of fixtures (visual only; it does not alter the size of the illumination radius).

## Version 1.5.5 (Unreleased) — mc 1.20.1
- Cameras (Broadcast, shoulder and Jib Camera), Animation Synchronizer, Video Switcher and Jumbotron system
 (see the Docs folder within the Guides folder to understand how they work)


## Version 1.5.4 (V3 - Unreleased) — mc 1.20.1
- The fixture tracker now correctly saves data for the Actor from the BBS FS mod.
- LensBloom now renders correctly in the BBS FS movie player.


## Version 1.5.4 (V2 - Unreleased) — mc 1.20.1

### Gobo lighting

- Optimized the Gobo Direct Projector system with improved tile culling, GPU data alignment and texture uploads.
- Improved projector data handling to support multiple overlapping gobos without artificial per-tile limits.
- Added **zoom-dependent light attenuation** for all fixtures using the Gobo projection system.
- Narrower beam angles now produce more concentrated lighting, preserving brightness over longer distances.
- Wider beam angles progressively lose intensity with distance, creating a more natural lighting response.
- Improved distance fading with a smoother transition based on the actual beam angle.
- Applied consistent zoom-dependent attenuation to both **vanilla and Sodium/Embeddium shader paths**.
- Restored **Shimmer-based lighting** for **BigScroller, HorizontalScroller and VerticalScroller**. These fixtures no longer use the Gobo projection system.
- **PARScroller** continues to use the Gobo projection system.
- Shimmer and the projection system now illuminate the models/characters from the BBS FS mod.
- The pivot issue with the Fixture Wrench was resolved.

### Fixture tracking and movement

- Added a shared, per-fixture **Pan/Tilt interpolation system** to improve movement smoothness across moving fixtures.
- Replaced abrupt one-tick angle transitions with continuous, time-based interpolation that preserves movement continuity between updates.
- Improved synchronization between fixture model rotations and delayed beam/gobo rendering.
- Prevented tracking updates from restarting visual interpolation, reducing jitter caused by frequent DMX and network updates.
- Kept the Followspot's dedicated interpolation behavior to avoid applying smoothing twice.
- Preserved individual fixture pivots, mounting transforms and rotation orientations.


## Version 1.5.4 (Unreleased) — mc 1.20.1

### Gobo lighting
- Optimized the Gobo Direct Projector system with improved tile culling, GPU data alignment and texture uploads.
- Improved projector data handling to support multiple overlapping gobos without artificial per-tile limits.
- Restored **Shimmer-based lighting** for **BigScroller, HorizontalScroller and VerticalScroller**. These fixtures no longer use the Gobo projection system.
- **PARScroller** continues to use the Gobo projection system.


## Version 1.5.3 (Unreleased) — mc 1.20.1

### Gobo lighting
- **BigScroller, HorizontalScroller, VerticalScroller, PARScroller and PAR1000** now use the gobo projection system instead of Shimmer for their projected textures.
- **PARScroller** now uses a dedicated color wheel based on `GoboWheelAnimator`, with slower transitions to simulate a physical gel scroller.
- Added a dedicated `PARSCROLLER_COLORWHEEL` library with eight color slots, allowing custom color gobo textures.
- **PARScroller DMX Channel 2** now controls the color wheel position, with linear slot transitions.
- **PARScroller** and **PAR1000** now use a single fixed gobo slot instead of multi-slot gobo wheels.
- **PAR1000** and its color variants retain independent gobo projection and Field Angle controls.
- Updated the gobo projection to preserve the RGB colors of color wheel textures during transitions.

## Version 1.5.2 (Unreleased) — mc 1.20.1

### Gobo lighting
- **Par56 and LEDFountain** now use the legacy gobo projection system, preserving gobo projections on particles.
- Updated the new gobo projection system to no longer collide with blocks from **Extra Lights** or **Theatrical**, allowing projections to pass through them.

### Laser rendering
- **LaserMirror** now uses the new laser rendering system for improved visual quality and more realistic laser effects.

## Version 1.5.1 (Unreleased) — mc 1.20.1

### Gobo lighting
- Reworked the direct-lighting projector system to support up to **2,048 simultaneous projectors**, removing the fixed 16-projector-per-tile limit.
- Added dynamically sized per-tile projector lists and spatial screen-tile culling, ensuring each fragment processes only projectors affecting its area. Reusable buffers and dynamic GPU index textures help reduce overhead with large numbers of lights.
- **Particle lighting is not yet supported:** Gobo projections currently illuminate terrain, but particles are not affected by the new direct-lighting system.

### Renderer compatibility
- Added direct-lighting compatibility with **Sodium** (Fabric) and **Embeddium** (Forge).
- **Compatibility notice:** This integration may still cause rendering issues, visual glitches, or conflicts with other rendering mods and shader pipelines. Compatibility should be thoroughly tested across different mod combinations, as unexpected errors may occur.

## Version 1.5.0 (Unreleased) — mc 1.20.1

### Improvements & fixes
- **Gobo Shader** improved: corrected lighting and projection behavior. Gobos now produce a proper spotlight effect instead of looking like a flat painting or stain.
- **Oculus Unlocked compatibility** added (Forge only), improving compatibility with the gobo rendering system.
- **Waterlogged fixtures:** **PAR56** and **LEDFountain** modified to support waterlogged states.
- **Fixture Wrench:** corrected fixture rotation handling and orientation.


### New fixtures
- **Showtec Stage Blinder 200 Blaze** (4ch dimmer / RGB).
- **Dense RGB Bar**, **Dense Vertical RGB Bar** and **Dense Moving RGB Bar**: one LED per pixel, with their own head models. The RGB, vertical and moving bars also get pixel modes (28ch and 36ch) and a 1x2 blinder joins the blinder family.
- **Atomic Strobe** rebuilt around an Atomic-style engine (intensity, flash duration, rate, effects) with 4, 8, 10, 40 and 400 channel modes, and new **Atomic Tilt** modes (6ch and 9ch Atomic, with a focus channel).
- **LED Panel 2** pixel modes (4x4 and 8x8), with grandMA2 profiles for the 4ch and pixel modes, plus grandMA2 profiles for the Atomic strobe modes.

### Lasers
- Realistic laser engine (analytic haze scattering, dust motes, striations, aperture glare, 512-segment figures, detail slider) and the Ether Dream DAC projector built on it.

### Rendering
- **Flames**: realistic particle flames with an additive glow on the flame thrower and flame projector, an optional raymarched volumetric flame with heat distortion, a *Flames* tab in the settings and a Jet / Burst style button on each machine.
- **Flow2Jet CO2**: volumetric plume matched to stage photos, seamless loop sample, smooth dissipation, `co2JetReach` slider.
- **Blinders**: hot lamps, bloom, glare and a wide, white dynamic light on every blinder.
- **LED bars**: haze sheets that fuse neighbouring bars, per-pixel colour ramp, `rgbBarBeamIntensity` and `rgbBarBeamLength` options (volumetric bar beams follow the length).
- **Strobes**: additive glow, hot core and haze halo on flashes; coloured strobe halos keep their colour.
- Performance pass on glows, beam shadows (shared occupancy grids, stale-rebuild budget) and raymarch proxies (oriented hull instead of the world-aligned box).

### Fixes
- **Atomic Tilt (6ch / 9ch Atomic modes): the dimmer now lights the head steadily when the flash rate is 0** instead of staying dark until the strobe channel was raised (issue 47). The strobe only adds flashing on top of the dimmer level.
- **Blinders**: manual pan/tilt now moves the pool of light to where the head is aimed (and follows the DMX pan/tilt channels where the personality has them) instead of leaving it pinned to the block.
- **Gobo profile heads**: removed the old plain Theatrical/Shimmer light pool. The GPU-projected spot is now the only one, so gobos, frost, animation wheels and framing shutters are what you see on the floor.
- **Hanging fixtures**: Concert Stage Craft trusses are recognised as supports, so fixtures placed under them get the same automatic mount height as on a Theatrical truss (still centred on the block) without a fixture-wrench offset.
- **Beams on stage decks**: blocks that do not occlude ambient light (such as SEF's stage floor, collision parts and stage stairs) are now included in beam shadows, so washes and other fixtures no longer shine through the deck or leak past stair treads.
- **Flow2Jet:** the valve now follows the raw DMX channel and the plume front stops growing the moment DMX closes, so fast songs no longer get gas still coming out during the next hit. The cloud already in the air detaches from the nozzle and fades out in 0.7 s max instead of vanishing or lingering for seconds.
- LED fountain uses the smoothed colour and dimmer like the other fixtures.
- Forge: single client entry point and keybind registered before `RegisterKeyMappingsEvent`.
- French translations for the gobo settings.

## 1.4.12 (mc 1.20.1)

### Ether Dream laser projector
- New **Ether Dream Laser Projector** block driven by a virtual Ether Dream DAC instead of DMX. The client advertises itself on UDP 7654 and accepts one control connection on TCP 7765, so MadMapper, LaserOS, CloudLase or any Ether Dream capable software on the LAN can draw ILDA frames into the world. Scan angle, projection scale and DAC binding are set in the projector screen.
- Config `etherDreamEnabled` (default on) plus bind address, ports, buffer size, max point rate and `laserDac*` rendering options.
- New **Color Block DB4 (12ch)** fixture.

### Gobo moving heads
- Profile personality is now **29ch - Profile 16bit**: two new channels after the prism rotation for an **animation wheel** (11: out / flames / water / clouds / breakup, 12: indexed orientation or continuous scroll in both directions). The effect texture scrolls in front of the gate and modulates both the volumetric beam and the projected gobo. Channels 13-29 shift by two (frost, zoom, focus, pan/tilt 16 bit, speed, framing shutters).

### Rendering
- **Shadows in the beam and on the projected spot.** Blocks and entities that cross the cone now cut the light behind them: an occupancy grid of the blocks around each beam (rebuilt every half second or when the beam leaves it) plus up to 8 entity boxes are tested in both the volumetric and the gobo projector shaders. Config `beamShadows` (default on).
- Raymarch **sample LOD** when the camera is inside or next to a cone: fewer steps per ray (and cheaper haze) so close-up beams no longer stall the GPU, including on Low. Energy is kept by scaling with step size. Distant beams still drop samples as before.

### Fixes
- The **O** key (Open Configuration Menu) now opens the real settings screen instead of the empty legacy one.
- Custom gobos larger than one network chunk are reassembled before decoding, so players fetching them from the server get the image.
- Profile card waiting text no longer says "28ch".

### Docs
- New VitePress wiki under `docs/` (guides, full fixture reference, grandMA2 files); grandMA2 generator and XML files added under `tools/grandma2/`.

## 1.4.11 (mc 1.20.1)

- Fixed a client crash with Shimmer when a Profile head had its shutter closed (dynamic light registered without an emission position).
- Beam haze is now anchored in world space: moving a head sweeps the beam through the haze instead of dragging the haze along.
### Gobo moving heads
- New **27ch - Profile 16bit** personality on the 8 gobo heads: shutter (0 closed, 1-254 strobe 0.5 to 10 Hz in whole ticks, 255 open), 16-bit dimmer, RGB, gobo wheel and rotation, 3-, 6- or 9-facet prism with indexed or continuous rotation, shown in the gobo preview, frost, zoom, focus, 16-bit pan/tilt, pan/tilt speed, framing shutters.
- Heads now travel to their target with a motor model (720 to 25 deg/s with easing) instead of jumping; the speed channel sets the pace, 0 = tracking.
- Prism splits the volumetric beam and the projected gobo into three facets; frost softens the projected spot.

### Followspot console
- 8 position presets (pan, tilt, intensity, focus): keys 1-8 recall, Shift+1-8 store in control mode; click / Shift+click in the console screen; preset strip in the HUD.

### Cleanup
- Removed the laser block entity debug logging.
- Fixed the one-frame beam flicker on every DMX change (block entity data is now sent without a chunk rebuild).

## 1.4.10 (mc 1.20.1)

- 19ch framing-shutter personality (A/B blades, frame rotation) on gobo heads, clipping the raymarch beam and the projected spot.
- Redesigned config screens (TelUi), custom gobo screen, GUI-scale fit; DMX-driven heads no longer show pan/tilt faders.
- Laser screen with emergency stop; pyro screen with arm/disarm key; every block moved off the generic DMX screen.
- Gobo & framing-shutter live preview in the gobo head screen.
- Followspot console rework: mouse aiming, operator HUD, screen-space aim mapping, camera aligned with Theatrical's real light direction on hung fixtures.
- Iris/Oculus probe cached instead of reflecting every frame.
- Fixed z-fighting on the gobo spot, StackOverflowError when opening the config screen.
