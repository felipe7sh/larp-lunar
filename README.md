# Larp

A single-jar client patch for **Lunar Client** that unlocks cosmetics, emotes, sprays and badges locally,
persists your Lunar state across launches, adds the five **MineCon capes** (2011, 2012, 2013, 2015, 2016)
and the **51 Mojang/vanilla capes** (Mojang, Classic Mojang, Mojang Studios, Mojang Office, Migrator,
Vanilla, Founder's, pan, turtle, bacon...) to Lunar's cloaks tab, unlocks every special item in Lunar's
catalog (staff cloaks, event/creator capes, pets, shields, wings...), and enables Lunar's staff modules
(xray, bhop, nametags).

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
- Injects the five MineCon capes and the 51 Mojang/vanilla capes into the cloaks tab so you can preview and
  wear them; the cape textures are bundled in the jar and copied into Lunar's `dev_cosmetics` asset folder on
  first launch.
- Unlocks every special item in Lunar's local catalog — staff cloaks (Lunar Client Staff, Lunar Developer...),
  event/creator capes, event pets, rare shields, wings, auras and more, across 14 categories — by clearing
  their `special` flag, so each tab offers them like any other item.
- Unlocks Lunar's staff modules (xray, bhop, nametags) locally: their availability flags live in obfuscated
  classes, so the patch finds those classes by the shape of their class files at login and keeps the flags set
  (re-applied every second, because Lunar re-locks them on disconnect).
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

## Visibility and risks

- **Local only.** Unlocks, capes and saves live entirely in your client. No packet is sent to any server and
  nothing is synced back to Lunar's backend: other players and servers see your real account appearance (your
  real cloak, no fake cosmetics). The whole feature is for your own screen.
- **Server rules.** Modified clients and client-side cosmetics are banned or flagged by some servers' rules and
  anti-cheats. This patch changes nothing about the packets you send, but enforcement is server-side and varies
  from server to server — check each server's rules before using it online.
- **Lunar Client terms.** Patching Lunar Client's jar violates Lunar Client's terms of service. This project is
  not affiliated with Lunar Client, Mojang or Microsoft; use at your own risk.

## Update safety: how it fails

The patch is designed to **never crash your game**, even when a Lunar update moves its hooks:

- The mixin config is `required: false`: if a Lunar update renames or moves a hook, that mixin simply does not
  apply, the affected unlock silently turns off, and the game boots normally.
- Obfuscated classes and members are located by structure (method shapes, field types); when a shape changes,
  the loader logs what it could not find and skips that feature.
- The cloak store is wrapped so Lunar's catalog reloads can never leave a dangling cosmetic id in front of the
  renderer — the one failure mode that ever crashed in early versions.
- If stage 0 cannot start at all, it logs `larp: off for this launch` and Lunar runs untouched.

Worst case: a feature is off and a log line explains it — not a crash.

## Where things live at runtime

| Path | Content |
|---|---|
| `%APPDATA%\.minecraft\larp\lunar\*.bin` | Your saved Lunar state (outfits, emotes, sprays, badge, colors) |
| `%APPDATA%\.minecraft\larp\logs\*.log` | INFO/WARN/ERROR diagnostics |
| `~/.lunarclient/textures/assets/lunar/dev_cosmetics/cloaks/larp_minecon_*.png` | The MineCon cape textures copied from the jar |
| `~/.lunarclient/textures/assets/lunar/dev_cosmetics/cloaks/larp_mojang_*.png` | The Mojang staff cape textures copied from the jar |

There is **no configuration file and no config properties**: the capes are always on, and the save folder is
always `%APPDATA%\.minecraft\larp\` (`~/.local/share/larp` on Linux, `~/Library/Application Support/larp` on
macOS).

## How it works (short)

- The installed jar is also the loader: a stage-0 hook per platform (LaunchWrapper tweak class, ModLauncher
  transformation service, Fabric entrypoint, NeoForge locator) starts `Bootstrap`, which puts the jar on the
  game's class path, registers the mixin config (`larp.mixins.json`) and calls the patch entry point.
- The patch overwrites Lunar's protobuf service stubs (cosmetic/emote/spray/badge login and equip calls) so the
  unlocks and the saves happen through Lunar's own code paths.
- The capes are injected into Lunar's cosmetics manager store map under ids `900001..900005` (MineCon) and
  `900011..900061` (Mojang/vanilla). Lunar's catalog reload clears that map, so the store map is wrapped in a map that
  refuses to lose those ids: reloads and logins rebuild the catalog from a store that still contains the capes,
  and no dangling cosmetic id ever reaches the cloak renderer.
- Lunar's special items (staff cloaks, event/creator capes, pets, shields, wings...) ship in the local catalog
  flagged `special`, which keeps them out of the tabs. The patch clears that flag on **every** store entry
  (the flag's obfuscated field is located by probing: the boolean whose temporary clear makes `isSpecial()`
  report false), so the tabs offer them normally — and items flagged `special` by future Lunar updates are
  unlocked automatically.
- Obfuscated Lunar classes and members are located by structure (method shapes, field types), not by name. The
  only mixins target Lunar's protobuf service stubs, whose names are stable across Lunar versions - that is what
  keeps the patch working across Lunar updates.

## Compatibility notes

- Tested against Lunar Client's multiver jar on Minecraft 1.8.9 (Forge/LaunchWrapper) and 26.x (Fabric).
- Minecraft version range = whatever Lunar Client's multiver jar supports; this patch rides on top of it.
  Lunar's legacy bundle reaches back to 1.7.10, but this patch is only tested on the versions above; on older
  versions the patch degrades gracefully (features log and skip, the game still boots).
- ModLauncher 2-8 (Forge 1.14-1.16) is not supported; everything newer is.
- A Lunar update that renames an obfuscated class or method only degrades the unlock mixins (the one place names
  are assumed); the capes, saves and loader keep working through structural discovery. See "Update safety" above.

## License

AGPL-3.0-or-later.
