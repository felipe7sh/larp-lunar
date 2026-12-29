# Unlock All Special Items Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Clear the `special` flag on every entry in Lunar's cosmetics store (all 14 categories, ~304 items) instead of the 11 hardcoded staff cloak ids, and ship it as 0.3.0.

**Architecture:** Generalize the existing `unlockStaffCloaks` probe-and-flip mechanism in `LarpRuntime` to iterate `store.values()` instead of `STAFF_CAPE_IDS`; delete the id list. Everything else (probe cache, catalog-loaded check, retry loop, ProtectedStore) stays as in 0.2.2.

**Tech Stack:** Java 8 (`--release 8`), Maven, reflection only (no new dependencies), JUnit 4 (existing tests must keep passing).

**Spec:** `docs/superpowers/specs/2026-12-29-unlock-all-special-items-design.md`

## Global Constraints

- Never crash the game; every failure path logs and skips (mixin config stays `required: false`).
- No config files, no properties, no JVM args; single jar `larp.jar`; packages `gg.larp.*`.
- Obfuscated members located by structure/probing only; `isSpecial()` (stable public method on the store entry) is the only name assumed.
- Code without inline comments (javadoc-style method docs as already present are fine); logs and docs in English.
- Version becomes `0.3.0` in `pom.xml`; tag `v0.3.0`; release published with the jar asset.

## Review Focus

- One bad store entry whose `isSpecial()` or field write throws must not abort the whole pass: skip it, keep unlocking the rest, log the skip count once. (Task 1, per-entry try/catch.)
- Store empty or catalog not loaded on first pass: must NOT settle; the existing 5s retry keeps going (unchanged from 0.2.2, keep the `staffWaitLogged`-style one-shot warning renamed). (Task 1.)
- Loaded catalog with zero special entries (all already unlocked, or Lunar shipped none): must settle (return true) and log one info line — not retry for 10 minutes. (Task 1.)
- `ConcurrentModificationException` if Lunar mutates the store mid-iteration (callback can run off the main thread when Lunar's helper fails): falls into the outer catch → logs, returns false → retried; acceptable, must not crash. (Task 1, no code beyond keeping the outer catch.)
- Non-cloak categories (pets/shields/wings...) may have an additional gate beyond the flag: they stay hidden, everything else still unlocks, nothing crashes — verified in-game by the owner, not unit-testable. (Out of code scope; Task 3 install step is the checkpoint.)

---

### Task 1: Generalize the special-items unlock in `LarpRuntime`

**Files:**
- Modify: `src/main/java/gg/larp/minecraft/lunar/util/LarpRuntime.java`
- Test: `src/test/java/gg/larp/minecraft/lunar/util/StaffModsTest.java` (untouched; must keep passing — nothing new here is unit-testable, the unlock is reflection against Lunar's live objects)

**Interfaces:**
- Consumes: existing `probeSpecialFlag(Class<?>, Object, Method)`, `specialFlagField` cache (with declaring-class guard), `findStoreField`, `storeEntryClass`, `CAPE_ID_BASE`, `Replies.reply` main-thread callback — all unchanged from 0.2.2.
- Produces (renamed members used by the rest of the file): `unlockSpecialItems(Map<Integer, Object> store, Class<?> entryClass) -> boolean`, `retrySpecialUnlock()`, fields `specialSettled`, `specialWaitLogged` (volatile). `STAFF_CAPE_IDS` is deleted.

- [ ] **Step 1: Delete the hardcoded id list**

Remove the `STAFF_CAPE_IDS` constant and its comment line from `LarpRuntime`.

- [ ] **Step 2: Rewrite `unlockStaffCloaks` as `unlockSpecialItems`**

Same signature shape `(Map<Integer, Object> store, Class<?> entryClass) -> boolean`. Keep: empty-store → `false`; `catalogLoaded` heuristic (any key `< CAPE_ID_BASE`) → `false` when not loaded; probe via `probeSpecialFlag` with the `specialFlagField` cache and declaring-class guard; probe failure → one warn, return `true` (give up gracefully).

Replace the `STAFF_CAPE_IDS` lookup loop with a full pass over `store.values()`:

```java
int flipped = 0;
int skipped = 0;
for (Object entry : store.values()) {
    try {
        if ((Boolean) isSpecial.invoke(entry)) {
            field.setBoolean(entry, false);
            flipped++;
        }
    } catch (Throwable ignored) {
        skipped++;
    }
}
```

Logs (exact strings):
- `flipped > 0` → `log.info("larp: %d special item(s) unlocked", flipped)`
- `skipped > 0` → `log.warn("larp: %d special item(s) could not be checked, skipped", skipped)`
- `flipped == 0 && skipped == 0` → `log.info("larp: no special items in Lunar's catalog, nothing to unlock")`
- return `true` in all the above cases.

Outer `catch (Throwable t)` → `log.warn("larp: special items unlock failed: %s", t.toString())`, return `false` (unchanged shape). Update the method javadoc: it now clears the flag on every special entry, every category.

- [ ] **Step 3: Rename the retry machinery and update strings**

- `staffSettled` → `specialSettled`, `staffWaitLogged` → `specialWaitLogged` (field declarations and all uses).
- `retryStaffUnlock()` → `retrySpecialUnlock()` (declaration + the call in `refresh()`).
- Inside `retrySpecialUnlock`, the one-shot wait warning becomes: `log.warn("larp: Lunar's catalog has not loaded the special items yet, will keep retrying")`.
- `reinjectCapes` call site: `if (unlockSpecialItems(store, entryClass)) { specialSettled = true; }`.
- Bootstrap loop: exit condition `capesSettled && specialSettled`; deadline warn becomes `log.warn("larp: gave up waiting for Lunar after 10 minutes (capes settled: %s, special items settled: %s)", capesSettled, specialSettled)`.

- [ ] **Step 4: Build and run the existing tests**

Run: `mvn -B clean package`
Expected: BUILD SUCCESS, `Tests run: 6, Failures: 0, Errors: 0`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/gg/larp/minecraft/lunar/util/LarpRuntime.java
git commit -m "Unlock every special item in Lunar's store, drop the hardcoded staff cloak ids"
```

---

### Task 2: Version 0.3.0 and docs

**Files:**
- Modify: `pom.xml`
- Modify: `CHANGELOG.md`
- Modify: `README.md`

**Interfaces:**
- Consumes: nothing from Task 1 beyond it being committed first.
- Produces: the shipped version string `0.3.0` (filtered into `core.properties` at build) that Task 3 verifies in the jar.

- [ ] **Step 1: Bump the pom**

`<version>0.2.2</version>` → `<version>0.3.0</version>`.

- [ ] **Step 2: CHANGELOG**

Add a `## 0.3.0` section on top:

```markdown
## 0.3.0

- Unlocks **every special item** in Lunar's catalog, not just the 11 staff cloaks: ~304 entries across
  14 categories (event/creator cloaks, event pets, rare shields, wings, auras, glasses, neckwear,
  suits, shoes, hats, backpacks, bandanna, wristwear). The hardcoded id list is gone — special items
  added by future Lunar updates unlock automatically.
```

- [ ] **Step 3: README**

- Intro paragraph: replace "unlocks Lunar's own staff cloaks that ship in the local catalog" with "unlocks every special item in Lunar's catalog (staff cloaks, event/creator capes, pets, shields, wings...)".
- "What it does" bullet about staff cloaks: same replacement, mentioning the `special` flag clearing now applies to all categories.
- "How it works" bullet about staff cloaks flagged `special`: update to say the patch clears that flag on **every** store entry (the probe is unchanged).

- [ ] **Step 4: Verify the build still passes and the version is filtered in**

Run: `mvn -B clean package`
Expected: BUILD SUCCESS, 6/6 tests.
Run: `python -c "import zipfile; print(zipfile.ZipFile(r'target/larp.jar').read('gg/larp/minecraft/loader/core/core.properties').decode().strip())"`
Expected: `version=0.3.0`

- [ ] **Step 5: Commit**

```bash
git add pom.xml CHANGELOG.md README.md
git commit -m "Release 0.3.0: unlock all special items"
```

---

### Task 3: Install, tag and release

**Files:**
- No source changes; verification + publication.

**Interfaces:**
- Consumes: `target/larp.jar` from Task 2's build (version `0.3.0` inside).
- Produces: the published GitHub release `v0.3.0` with the jar asset.

- [ ] **Step 1: Install the jar into both Lunar profiles**

```powershell
$j = "C:\Users\felip\Documents\larp\target\larp.jar"
Get-FileHash $j -Algorithm SHA256
Copy-Item $j "C:\Users\felip\.lunarclient\profiles\1.8\mods\forge-1.8.9\larp.jar" -Force
Copy-Item $j "C:\Users\felip\.lunarclient\profiles\26\mods\fabric-26.3\larp.jar" -Force
```

Expected: two copies, no errors; record the SHA-256 for the report.

- [ ] **Step 2: Push main and the tag**

```bash
git push origin main
git tag -a v0.3.0 -m "Larp 0.3.0"
git push origin v0.3.0
```

Expected: both pushes succeed; `git ls-remote --tags origin` shows `v0.3.0`.

- [ ] **Step 3: Publish the release with the jar**

Write release notes to a temp file (English), then:

```powershell
& "C:\Program Files\GitHub CLI\gh.exe" release create v0.3.0 "C:\Users\felip\Documents\larp\target\larp.jar" --title "Larp 0.3.0" --notes-file "<temp>\release-notes-0.3.0.md"
```

Notes content: every special item unlocked (14 categories, ~304 entries), hardcoded id list removed, future special items auto-unlock, everything from 0.2.x included, install line, safety line.

Expected: release URL printed.

- [ ] **Step 4: Report to the owner**

Summarize: what changed, the jar SHA-256, the release URL, and the in-game checklist (cloaks/pets/shields/wings tabs show special items; if a category stays hidden it has an extra gate — that category gets its own investigation, everything else still works).