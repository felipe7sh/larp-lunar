# Changelog

## 0.3.0

- Unlocks **every special item** in Lunar's catalog, not just the 11 staff cloaks: ~304 entries across
  14 categories (event/creator cloaks, event pets, rare shields, wings, auras, glasses, neckwear,
  suits, shoes, hats, backpacks, bandanna, wristwear). The hardcoded id list is gone — special items
  added by future Lunar updates unlock automatically.

## 0.2.2

- Staff cloak unlock is no longer one-shot: if Lunar's catalog has not loaded the staff cloak entries when the
  patch first runs, it logs and keeps retrying every 5 seconds (up to 10 minutes) instead of silently staying
  locked. The `special` flag probe also restores the sample entry in a `finally` block, and every skip path now
  logs (the misleading "MineCon capes" strings became "larp capes").
- Staff-mod search no longer aborts on a single bad candidate class, and the smoke test covers the
  disambiguation rules (two boolean getters, extra name getters, missing instance fields).

## 0.2.1

- The jar now reports its own version in the boot log, together with the platform, JVM, OS and the Lunar jar
  in use (name, size, date) — one line to attach when reporting a problem.
- Fixed a few Mojang/vanilla cape names to match the official ones (Mojang (Classic), Mojira Moderator,
  Blueprint, Translator (Chinese), Translator (Japanese)).
- Added a smoke test for the staff-mod shape detection (`StaffModsTest`), run on every build.

## 0.2.0

- Adds the **51 Mojang/vanilla capes** (Mojang, Classic Mojang, Mojang Studios, Mojang Office, Migrator,
  Vanilla, Founder's, pan, turtle, bacon...) to the cloaks tab, ids `900011..900061`.
- Unlocks Lunar's own staff cloaks that ship in the local catalog by clearing their `special` flag.
- Unlocks Lunar's staff modules (xray, bhop, nametags) locally: the availability flags live in obfuscated
  classes, found by the shape of their class files and re-applied every second (Lunar re-locks on disconnect).
- Cape textures are converted to Lunar's 88x68 cloak frames and bundled in the jar. Some MineCon/Mojang cape
  textures were re-encoded (corner pixels) in this version; upgraders receive the new bytes automatically.

## 0.1.0

- First public release of **Larp**, a single-jar patch for Lunar Client.
- Unlocks all cosmetics, emotes, sprays and badges locally, plus Lunar+ and logo colors.
- Saves your Lunar state across launches (outfits, selected outfit, equipped emotes/sprays, badge, logo and
  Lunar+ colors) under `%APPDATA%\.minecraft\larp\`.
- Adds the five MineCon capes (2011, 2012, 2013, 2015, 2016) to Lunar's cloaks tab; textures are bundled and
  copied into Lunar's `dev_cosmetics` asset folder on first launch.
- Loader hooks for LaunchWrapper/Forge, ModLauncher, Fabric and NeoForge in one self-contained jar.
- No multiplayer, no relay, no server component, no telemetry, no configuration file.
