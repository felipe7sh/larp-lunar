# Larp

A single-jar client patch for **Lunar Client** that unlocks cosmetics, emotes, sprays and badges locally,
persists your Lunar state across launches, and adds the five **MineCon capes** (2011, 2012, 2013, 2015, 2016)
to Lunar's cloaks tab.

**No multiplayer, no relay, no server component, no telemetry.** Everything happens inside your client;
nothing is ever sent to Lunar's backend or to any server of ours.

## Download

Grab `larp.jar` from the [Releases](../../releases) page, copy it into your Lunar profile's mods folder and
launch Lunar. That's the whole install. Building from source is optional and described below (it additionally
needs Lunar's own jar on your machine).

## What it does

- Unlocks all cosmetics, emotes, sprays and badges (the service login replies say "you own everything"),
  and unlocks Lunar+ colors and logo colors.
- Saves and restores your Lunar state yourself, in plain binary files: outfits, selected outfit, equipped
  emotes/sprays, badge, logo color and Lunar+ color.
- Injects the five MineCon capes into the cloaks tab so you can preview and wear them; the cape textures are
  bundled in the jar and copied into Lunar's `dev_cosmetics` asset folder on first launch.
- Works on Lunar Client's multiver jar across launcher platforms: LaunchWrapper/Forge (1.8.9), ModLauncher,
  Fabric and NeoForge. One jar per profile, no dependencies to install.

## Installing

1. Download `larp.jar` (release asset, or build it yourself - see below).
2. Copy it into the mods folder of the Lunar profile you play:
   - `~/.lunarclient/profiles/<profile>/mods/<loader>/` (e.g. `.../profiles/1.8/mods/forge-1.8.9/`)
3. Launch Lunar. That's it - there is nothing else to configure.

The jar is self-contained: it embeds its own loader, so no nested jars or caches are extracted anywhere.

## Building from source

Requirements: **JDK 21** (compiles with `--release 8`), **Maven**, and the Lunar multiver jar at
`~/.lunarclient/offline/multiver/lunar.jar` (used as a system-scope dependency for compilation only).

```powershell
mvn -B package
```

The artifact lands at `target/larp.jar`.

## Where things live at runtime

| Path | Content |
|---|---|
| `%APPDATA%\.minecraft\larp\lunar\*.bin` | Your saved Lunar state (outfits, emotes, sprays, badge, colors) |
| `%APPDATA%\.minecraft\larp\logs\*.log` | INFO/WARN/ERROR diagnostics |
| `~/.lunarclient/textures/assets/lunar/dev_cosmetics/cloaks/larp_minecon_*.png` | The MineCon cape textures copied from the jar |

There is **no configuration file and no config properties**: the capes are always on, and the save folder is
always `%APPDATA%\.minecraft\larp\` (`~/.local/share/larp` on Linux, `~/Library/Application Support/larp` on
macOS).

## How it works (short)

- The installed jar is also the loader: a stage-0 hook per platform (LaunchWrapper tweak class, ModLauncher
  transformation service, Fabric entrypoint, NeoForge locator) starts `Bootstrap`, which puts the jar on the
  game's class path, registers the mixin config (`larp.mixins.json`) and calls the patch entry point.
- The patch overwrites Lunar's protobuf service stubs (cosmetic/emote/spray/badge login and equip calls) so the
  unlocks and the saves happen through Lunar's own code paths.
- The capes are injected into Lunar's cosmetics manager store map under ids `900001..900005`. Lunar's catalog
  reload clears that map, so the store map is wrapped in a map that refuses to lose those ids: reloads and logins
  rebuild the catalog from a store that still contains the capes, and no dangling cosmetic id ever reaches the
  cloak renderer.
- Obfuscated Lunar classes and members are located by structure (method shapes, field types), not by name. The
  only mixins target Lunar's protobuf service stubs, whose names are stable across Lunar versions - that is what
  keeps the patch working across Lunar updates.

## Compatibility notes

- Tested against Lunar Client's multiver jar on Minecraft 1.8.9 (Forge/LaunchWrapper) and 26.x (Fabric).
- ModLauncher 2-8 (Forge 1.14-1.16) is not supported; everything newer is.
- A Lunar update that renames an obfuscated class or method only degrades the unlock mixins (the one place names
  are assumed); the capes, saves and loader keep working through structural discovery.

## License

AGPL-3.0-or-later.
