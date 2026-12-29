# Unlock all special items (0.3.0) — short design

## Intent and why

The mod's whole point is larping: pretending to own rare cosmetics the account never had. Today the
"special items" unlock covers only **11 hardcoded Lunar staff cloak ids**, but the local catalog ships
**304 `special: true` entries across 14 categories** — event/creator/charity cloaks (227), event pets
(42), rare shields (9), wings (4), auras (2), glasses, neckwear, suits, shoes, hats, backpacks,
bandanna, wristwear. The owner chose: unlock **all of them, all categories**, debug cloaks included.

## Goals

- Every `special` entry in Lunar's cosmetics store gets its flag cleared, in every category, on every
  launch — including special items added by future Lunar updates (no id list to maintain).
- Remove the `STAFF_CAPE_IDS` hardcoded list entirely (the code review flagged it as stale-prone).
- Keep the project's hard rules: never crash, graceful degradation, no config, single jar, Java 8,
  structural discovery only.

## Non-goals

- No per-category UI work; we only flip the flag the same way the staff cloaks already work.
- Not injecting the 2 remaining vanilla capes ("Unidentified" and the second "Cobalt" variant): their
  textures are not on the CDN and would need separate sourcing — future work if ever.
- No changes to cape injection, saves, staff mods, or the loader.

## Constraints

- The `special` flag's obfuscated field is located by probing (already implemented and cached in
  `specialFlagField`, with a declaring-class guard).
- The unlock must run only once Lunar's catalog has loaded into the store (existing `catalogLoaded`
  heuristic: any store key below `CAPE_ID_BASE`), and the bootstrap loop keeps retrying every 5 s up
  to 10 minutes until it settles (0.2.2 behavior).
- Other categories might gate special items with something beyond the flag (unknown until in-game
  test). Failure mode must stay graceful: items stay hidden, nothing crashes, log explains.

## Approaches

- **A (chosen): clear `special` on every store entry.** Iterate `store.values()`, flip the probed
  flag wherever `isSpecial()` is true. One pass, ~5.9k reflection calls, trivial cost. Future-proof:
  new special items are unlocked automatically. Replaces the 11-id list.
- **B: hardcoded id lists per category.** Rejected: 14 lists going stale on every Lunar update — the
  exact problem the review flagged.
- **C: forge ownership in service replies.** Rejected: login already answers "you own everything";
  there is no evidence of a separate ownership map for special items, and the flag is the only gate
  observed so far.
- **D: patch Lunar's web UI to stop filtering.** Rejected: the UI is an external bundle; patching it
  is fragile and breaks the never-crash simplicity.

## The change (how)

In `LarpRuntime`:

1. Rename `unlockStaffCloaks` → `unlockSpecialItems`; iterate **all** `store.values()` instead of
   `STAFF_CAPE_IDS`; keep empty-store check, `catalogLoaded` check, probe + cache, and the boolean
   return (settled). Log: `larp: %d special item(s) unlocked` (once, when flipped > 0).
2. Delete the `STAFF_CAPE_IDS` constant and its comment.
3. Rename `staffSettled` → `specialSettled`, `staffWaitLogged` → `specialWaitLogged`,
   `retryStaffUnlock` → `retrySpecialUnlock`; update the wait/warn log strings to say "special items".
4. `refresh()`, the bootstrap loop condition and the deadline warn keep the same shape.

Housekeeping: `pom.xml` → `0.3.0`; CHANGELOG 0.3.0 section; README bullet updated (staff cloaks →
all special items, 14 categories); build + existing 6 tests must pass; jar installed to both profiles;
commit, tag `v0.3.0`, release with the jar (same flow as 0.2.x).

## Testing

- `mvn -B clean package`: BUILD SUCCESS, 6/6 tests (nothing new is unit-testable — the unlock is
  pure reflection against Lunar's live objects; the probe logic is already covered by StaffModsTest
  patterns and real-world staff cloak use).
- In-game (owner): cloaks tab shows the 227 special cloaks; pet/shield/wing tabs show their special
  items; debug cloaks equippable. If a category stays hidden, that category has another gate and gets
  its own investigation (graceful until then).

## Left to the builder

- Exact log wording for the unlocked count.
- Whether to keep a one-line info log when a loaded catalog has zero special entries (diagnostics).