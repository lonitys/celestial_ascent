# Bosses 2.0: real effects (Fx 2.0)

**Status:** approved by the user, 2026-11-29.

**User's request:**
- "Statt stumpfen Wasserpartikeln sollten richtige Wellen etc. auftauchen und Blitze und Schnee und Lava."
- Chosen approach: real geometry with the original textures, for all 10 bosses.

**Goal:**
- Elemental attacks look like the element itself:
  - water as moving, breaking water;
  - lava as glowing, flowing lava;
  - lightning as branching bolts;
  - snow as a real blizzard.
- They should no longer look like clouds of vanilla particles.
- Particles stay, but only as accents: spray, sparks, embers, glitter.

**Out of scope:**
- No gameplay changes. Hits stay zone-based on the server, and warning zones stay.
- The effects show what happens. They never decide what happens.

## 1. Architecture

### 1.1 Server side: describe, don't simulate
- A boss starts an effect with a small description:
  - the effect kind;
  - origin, direction and scale;
  - its length in ticks;
  - a colour or palette;
  - a random seed;
  - the game time it started.
- **API:** `CelestialBoss.fx(Fx2.Spec spec)` returns a handle, and `handle.stop()` ends it early.
  - Plain value builders: `Fx2.wave(...)`, `Fx2.funnel(...)`, `Fx2.bolt(...)` and so on.
- **Sending:** the server sends one packet, `BossFxPayload`, to every player tracking the boss.
  - Effects lasting longer than 40 ticks are kept in a per-boss list.
  - They are re-sent to players who start tracking later, with the elapsed time (the scene "newcomers" pattern).
  - The list is cleared on death and removal.
- **Determinism:** each effect is a pure function of its description and `(gameTime − start + partialTick)`.
  - Every client draws the same thing.
  - A late joiner sees the effect at the right moment, not from the start.
- **The same parameters drive the hit logic.** A wave's crest position at time t comes from the same shared function (`Fx2Shapes`) the server uses for its hit front. What players see moving and what hits them cannot drift apart.
  - `Fx2Shapes` is common code with no client imports.
  - It is unit-tested on the server.

### 1.2 Client side: one renderer, five primitives
- One client renderer (`client/fx/FxRenderer`) holds the active effects and draws them in `RenderLevelStageEvent` (after translucent blocks), with vanilla atlas sprites.
  - Sprites: `water_still`/`water_flow`, `lava_still`/`lava_flow`, `snow`, `ice`, `packed_ice`, `white_concrete_powder`, glass, the mod's own nebula and light sprites.
  - The sprites animate by themselves because the atlas animates them.
- **No entities are spawned** for these effects.
- **The five primitives:**
  1. **Sheet:** a deformable, textured grid mesh with displacement noise and animated UVs, plus an optional foam or glow band at its edge. Shapes:
     - **wave crest:** rises, travels, curls, breaks into a foam line, and drains;
     - **wall;**
     - **funnel:** a spinning cone, for whirlpools, gravity wells and eye walls;
     - **tube / jet:** follows a path;
     - **pool:** a flat disc with ripples, spreads and shrinks;
     - **dome / bubble.**
     - Materials: water (tinted by the biome's water colour), lava (full bright, with a pulsing glow), ice/frost (translucent, with a sparkle), nebula, light, void.
  2. **Bolt:** branching lightning.
     - Seeded midpoint displacement with 2–4 side branches.
     - A white core, a coloured glow, and a flicker over 2–8 ticks.
     - A short sky flash: a brighter sky and fog tint for 2 ticks near the strike.
     - Arcs between points, for chain lightning and zaps.
     - The colour is per boss: Storm white-blue, Seraph gold, Sentinel and Void violet.
  3. **Volume:** dense streak or flake fields drawn as instanced quads, not vanilla particles. Kinds:
     - blizzard snow, driven by wind;
     - rain sheets;
     - embers and ash, rising;
     - star dust;
     - void motes.
     - While the camera is inside a volume, a local fog and tint is applied (`ViewportEvent.RenderFog` / `ComputeFogColor`): blizzard whiteout, heat haze, void dark. Its strength is capped, so the arena stays readable.
  4. **Beam:** a textured beam with a scrolling texture, a glowing core and soft ends. Used for lasers, light pillars, void rays and repair beams.
  5. **Debris:** client-only chunks that follow arcs with gravity, drag, a bounce and a fade.
     - They are block-textured cubes or sprites: ice shards, rock, lava bombs (glowing, with an ember trail), feathers, armour pieces, star fragments.

### 1.3 Quality and performance
- **Client config** `fx.quality`: `low`, `medium`, `high` (default) or `ultra`.
  - It scales mesh resolution, volume density, debris count and bolt branching.
  - At `low`, every effect still shows its silhouette: a simplified sheet and a sparse volume.
  - Vanilla's "particles: minimal" setting lowers density by one more step.
- **Budget:** a per-frame vertex budget (e.g. 60k at `high`).
  - Effects farther than 64 blocks use their low form.
  - Effects outside the view frustum are skipped.
- **Target:** a full stage-3 fight with every effect running costs no more than 2 ms per frame at `high` on a mid-range GPU.
  - The showcase measures this with an `fx_perf` step, which logs frame times and fails above the budget.
- **Accessibility:** the flash can be turned off (`fx.flashes = false`). It is never full-screen white.

## 2. Effects per boss

### Frost Titan
- **blizzard:** a snow volume driven by wind over its radius, with whiteout fog inside it and a frost sheet creeping over the ground.
- **frost_breath:** an icy mist cone (a snow volume plus a short-lived frost sheet on the ground).
- **ice_spikes / slam spikes:** stay as solid displays. Their shatter becomes ice-shard debris.
- **avalanche:** falling ice debris along its line, with a snow burst sheet where it lands.
- **absolute_zero:** a frost sheet spreading over the arena floor, with ice crystals growing at the still-zones.
- **shatter:** ice-shard debris bursting from every frost artifact.
- **Scenes:**
  - the intro shell's burst becomes debris;
  - the stage changes get snow gusts;
  - the death gets ice debris and a snow puff.

### Tide Titan
- **tidal_wave and tsunami:** real wave crests travelling along their zone.
  - They rise with a gentle back and a steep concave face, curl into a thin lip over a barrel, and break (peeling along
    the crest) into rolling white water and spray, leaving foam on the draining water.
  - The crest position equals the server's hit front.
  - The tsunami's wave is wall-high, and its gaps are drawn as gaps.
- **whirlpool:** a whirlpool (`Fx2.whirlpool`): a wide, shallow bowl on the ground sloping into a dark eye, spiral foam
  arms turning on it, a narrow spout rising from the eye.
- **water_jet:** a water tube from the trident to the target point.
- **undertow:** ground water flowing inward toward the titan.
- **rising tide:** splash sheets where the water rises (the pool itself is real water blocks).
- **bubble_prison:** a water dome.
- **trident_volley:** water trails behind the tridents.
- **Scenes:**
  - intro: a water vortex;
  - death: the body collapses into water as a draining sheet.

### Storm Titan
- **Every strike** becomes a branching bolt: lightning_call, sky strikes, rod strikes, static field and tempest. The vanilla visual bolt is replaced, so colour and branches are controlled.
- **chain_lightning:** arcs from link to link.
- **Stage 2–3:** a dark storm-cloud ceiling over the arena, a rain volume, and wind streaks on gusts.
- **eye_of_storm:** a rotating cloud-wall funnel that closes with the moving zone.
- **thunder_clap:** a shock ring of dust and flash.

### Magma Titan
Not converted yet, so it gets Fx 2.0 from the start.
- lava pools and lava waves (sheets);
- eruptions and lava fountains (a tube plus lava-bomb debris);
- an embers volume and heat haze;
- molten rock debris;
- its arena edits use real lava only where the guide allows. Sheets are preferred, because they leave no blocks behind.

### Sentinel Construct
- Lasers and the sweep become beams.
- The overload is a full-circle beam sweep.
- Pylon zaps and drone tethers become violet arcs.
- The repair beams become beams.
- The mortar shells leave smoke trails and burst as debris.

### Ender Colossus
- ender_beam: a void beam.
- Rifts: swirling void-sheet discs.
- gravity_well: a dark funnel.
- inversion: void motes.
- Scenes:
  - intro: stepping out of a rift sheet;
  - death: void collapse plus end-stone debris.

### Void Sovereign
Not converted yet, so it gets Fx 2.0 from the start: void tendrils (sheets and tubes), darkness volumes, void beams and rift sheets.

### Astral Seraph
- light_lances: falling light beams.
- judgement_beam: a light pillar beam.
- feather_storm: feather debris.
- halo_disc: a glowing disc sheet.
- radiant_nova: a light ring sheet.
- crystal_choir: light beams from the crystals.
- Scenes: light and feather debris.

### Nebula Leviathan
- nebula_breath: a coloured nebula volume.
- star_rain: falling star fragments with trails.
- gravity_tide: nebula wave sheets.
- burrow: debris where it breaks the surface.
- devour: a nebula funnel.

### Sun Herald
Not converted yet, so it gets Fx 2.0 from the start: sun-fire sheets, solar flares, sun beams, an embers volume, and heat haze.

## 3. Order of work
1. **FX-1 (base):** the core system.
   - `Fx2` API, payload, resend to newcomers, `FxRenderer`, `Fx2Shapes` with unit tests.
   - The **Sheet** primitive (wave, wall, funnel, tube, pool, dome) and the **Bolt** primitive.
   - The water, lava, ice and light materials.
   - An `fx_gallery` showcase step for each shape and material.
   - The quality config.
2. **FX-2 (base):** the **Volume** primitive (snow, rain, embers, star dust, void) with local fog and tint, **Beam**, **Debris**, the sky flash, the `fx_perf` step, and the accessibility switches.
3. **Lanes, stage c ("effects pass"):** each converted boss gets its effects from §2, its old particle clouds become accents, and its showcase shots are retaken.
   - Bosses not yet converted (Magma, Void, Herald) use Fx 2.0 in their own stage b.
   - The Frost Titan, which belongs to no lane, gets its pass from a base agent.
4. **Review:** every FX task and every stage c gets the usual spec and quality reviews, and every shot is looked at.

## 4. Risks
- **Port pass:** the client rendering API changes a lot between Minecraft versions (1.21.5+ render pipelines, 26.x). `FxRenderer` is the main port effort. Keep it isolated behind a small interface: `FxBackend` (draw a quad strip, a beam, a cube, set fog).
- **Shaders (Iris/Oculus):** translucent custom geometry must render correctly with common shader packs. Test with one if available; otherwise note it as a known risk.
- **Readability:** effects must never hide the warning zones. Zones stay drawn on top of sheets and volumes, and volumes thin out around warning zones.
