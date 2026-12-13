# Rail Converter — Progress Report

**Last updated:** 2026-12-05  
**Status:** Core conversion implemented, needs real-world test

---

## 1. Project Goal

Convert narrow-gauge railways → standard-gauge in Minecraft 1.20.1 worlds (Create 0.5.1 Fabric + Steam 'n' Rails 1.6.4).

**Scope:** Offline tool, reads/writes NBT + region files, transactional backup/rollback, no Minecraft runtime.

---

## 2. What Works Now

✅ **Build system:** Gradle 8.5 with JitPack repository  
✅ **Registry:** 16 materials, 20 blocks, 2 bogey styles verified  
✅ **Validation:** DataVersion 3465, session.lock, file structure  
✅ **Custom MCA reader:** MC 1.20.1 format (root sections/block_entities), lazy parse, copy-untouched optimization  
✅ **Region conversion:** block palette, track BE materials, bogey BE id+style, buffer properties, generic crossing  
✅ **Data file conversion:** `create_tracks.dat` graph edges, train bogeys, contraption palettes  
✅ **Atomic writes:** temp file + verify + rename for all mutations

---

## 3. What Remains

🔴 **Not yet implemented:**
- Multi-dimension region scan (`entities/`, `DIM-1/region`, `DIM1/region`, `dimensions/**/region`)
- Player inventory conversion (`playerdata/*.dat`, `level.dat` player data)
- Post-conversion scan (assert zero `*_narrow` remaining)
- Conditional backup (only modified files)
- Rollback for `create_tracks.dat`

---

## 4. Build & Test Commands

### Compile & test
```powershell
.\gradlew.bat build
```

### Run conversion (after testing on copy)
```powershell
.\gradlew.bat run --args="<world-path>"
```

### Manual test on save copy
```powershell
$src = "$env:APPDATA\.minecraft\versions\CSTMGames' Creative Tendencies 1.5.2\saves\Nyepur lagi 2"
$dst = "C:\Users\ASUS\Downloads\rail-replacer-fabric-1.20.1-source\TEST_WORLD"
Remove-Item -Recurse -Force $dst -ErrorAction SilentlyContinue
Copy-Item -Recurse $src $dst
.\gradlew.bat run --args="TEST_WORLD"
```

---

## 5. Verified Against Real Save

**Path:** `%APPDATA%\.minecraft\versions\CSTMGames' Creative Tendencies 1.5.2\saves\Nyepur lagi 2`

| Item | Count |
|---|---|
| Overworld regions | 479 files |
| Narrow track edges (graph) | 2,560 (2,528 oak, 20 spruce, 12 tieless) |
| Narrow bogeys (trains) | 11 (5 double_scotch, 4 small, 2 scotch) |
| Trains | 6 |

---

## 6. Architecture Decisions

| Decision | Rationale |
|---|---|
| Custom MCA reader | querz 6.1 reads MC 1.16 format (`Level.*`), not 1.20.1 root layout |
| Lazy chunk parse | Only parse chunks we modify, copy others byte-for-byte |
| Atomic writes | temp + rename prevents partial writes |
| session.lock check | Prevents corruption from concurrent Minecraft access |

---

## 7. Key Files

| File | Status | Notes |
|---|---|---|
| `registry/ConversionRegistry.java` | ✅ Working | 16 materials, 20 blocks, 2 styles |
| `mca/McaFile.java` | ✅ Working | Custom MC 1.20.1 reader/writer |
| `processor/RegionProcessor.java` | ✅ Working | Raw `CompoundTag` on 1.20.1 layout |
| `processor/DataFileProcessor.java` | ✅ Working | `create_tracks.dat` edges + trains |
| `validator/WorldValidator.java` | ✅ Working | DataVersion + session.lock + structure |
| `executor/ConversionExecutor.java` | ⚠️ Partial | Only overworld regions + `create_tracks.dat` |

---

## 8. Next Session

1. **Test on real save copy** — verify all 2,560 edges + 11 bogeys convert
2. **Add multi-dimension scan** — `entities/`, `DIM-1`, `DIM1`, `dimensions/**/region`
3. **Add inventory conversion** — `playerdata/*.dat`, `level.dat`
4. **Add post-scan** — grep all files, assert zero `*_narrow`
5. **Load in Minecraft** — verify trains run on converted tracks

---

## 9. Shortcuts Taken (shortcut: comments in code)

| Location | Shortcut | Upgrade When |
|---|---|---|
| `NBTProcessor:28` | Depth hardcoded to 512 | Nested contraptions fail to parse |
| `McaFile:60` | Store raw bytes for untouched chunks | Memory pressure on huge regions |
| Executor | Only overworld + `create_tracks.dat` | Multi-dim or inventory items found |
| Backup | All files backed up even if unchanged | Disk space matters |

---

**Current state:** Core pipeline compiles and builds. Ready for real-world test on save copy.

---

## 1. Project Goal

Convert narrow-gauge railways → standard-gauge in Minecraft 1.20.1 worlds (Create 0.5.1 Fabric + Steam 'n' Rails 1.6.4).

**Scope:** Offline tool, reads/writes NBT + region files, transactional backup/rollback, no Minecraft runtime.

---

## 2. What is Decided & Verified (don't re-research)

| Item | Answer | Source |
|---|---|---|
| **Narrow materials** | `railways:oak_narrow` → `railways:oak` (19 total) | `CRTrackMaterials.NARROW_GAUGE` bytecode |
| **Track blocks** | `railways:track_oak_narrow` → `railways:track_oak`<br>`railways:track_create_andesite_narrow` → `create:track` | `CRBlocks` bytecode |
| **Bogey blocks** | `railways:narrow_small_bogey` → `create:small_bogey`<br>`railways:narrow_scotch_bogey` → `create:large_bogey`<br>`railways:narrow_double_scotch_bogey` → `create:large_bogey` | `CRBlocks` |
| **Bogey BE id** | `railways:bogey` → `create:bogey` | `CRBlockEntities` |
| **Bogey styles** | `railways:narrow_default` → `create:standard`<br>`railways:narrow_double_scotch` → `create:standard` | `CRBogeyStyles` |
| **Buffer block** | `railways:buffer_narrow` → `railways:buffer` | `CRBlocks` |
| **Buffer blockstate** | `style="mono"` → `style="standard"` | Reverse-engineering |
| **Buffer BE `Material`** | Decorative `BlockState` (e.g. `minecraft:spruce_planks`) — **NEVER TOUCH** | `WoodVariantTrackBufferBlockEntity` bytecode |
| **Generic crossing** | BE `railways:generic_crossing`, NBT keys `PrimaryMaterial` / `SecondaryMaterial` (both material IDs) | Bytecode + world audit |
| **Track material location** | `create_tracks.dat` → `data.RailGraphs[].Nodes[].Connections[].EdgeData.Material` (string) | World NBT parse |
| **`Points` buckets** | `railways:buffer`, `create:signal`, `railways:switch`, etc. — **NEVER TOUCH** (pathfinding keys, not materials) | World audit |
| **Chunk format (MC 1.20.1)** | Root `sections[].block_states.palette[]` (list of `{Name, Properties}`)<br>Root `block_entities[]` (list of BE compounds) | Chunk NBT inspection |
| **querz-nbt 6.1 MCA limitation** | `MCAFile`/`Chunk` hardcoded for MC 1.16 (`Level.Sections`, `Level.TileEntities`) → **cannot use**, write custom reader | `javap -c` bytecode inspection |

---

## 3. Real-World Audit (Target Save)

**Path:** `C:\Users\ASUS\AppData\Roaming\.minecraft\versions\CSTMGames' Creative Tendencies 1.5.2\saves\Nyepur lagi 2`

| Item | Count |
|---|---|
| Overworld regions | 479 files (826.8 MB) |
| Entity regions | 142 files |
| Narrow track **edges** (in graph) | **2,560** (2,528 oak, 20 spruce, 12 tieless) |
| Narrow **bogeys** (in trains) | **11** (5 double_scotch, 4 small, 2 scotch) |
| Trains | 6 |
| Track blocks in region | `track_oak_narrow` ×1,364, plus spruce/tieless variants |
| Buffer blocks | `buffer_narrow` ×12 |

---

## 4. What Exists on Disk

### Code (src/main/java)

**Two competing paths — MUST CONSOLIDATE:**

**Path A (newer, uses slf4j logging):**
- `Main.java`
- `world/WorldIO.java`, `world/WorldContext.java`
- `validator/WorldValidator.java`, `validator/ValidationResult.java`
- `processor/RegionProcessor.java`
- `executor/ConversionExecutor.java`
- `nbt/NBTProcessor.java`
- `registry/ConversionRegistry.java` ✅ **WORKING** (compiled + tested)

**Path B (older scaffold, no logging):**
- `core/WorldIO.java`, `core/WorldValidator.java`
- `process/ConversionExecutor.java`
- `scan/WorldScanner.java`
- `backup/BackupManager.java`
- `nbt/TrackBEHandler.java`, `nbt/BogeyBEHandler.java`, `nbt/TrainNBTHandler.java`
- `cli/RailConverterCLI.java` (validation-only stub)

**Shared:**
- `registry/ConversionRegistry.java` — **ONLY CODE PROVEN TO WORK** (compiled with `javac` + `nbt-6.1.jar`, verified via `QuickTest`)

### Docs

- `docs/architecture/` — **TWO DUPLICATE SETS** (01–08 overview/modules/data-model/pipeline/nbt/validation/testing/notes + 01–08 system-overview/…/deployment-guide)
- `README.md`, `REVERSE_ENGGINEERING.md`

### Build

- `nbt-6.1.jar` (90,063 B, from JitPack) ✅ downloaded
- `build.gradle` + `build.gradle.kts` ❌ both broken (ask Maven Central for querz-nbt → 404)
- `gradlew.bat` (Gradle 8.5 wrapper) ✅ present
- `build/classes/` — only `ConversionRegistry`, `QuickTest`, `RailConverterCLI` (stub), `TestDataParser` compiled

### Test World

- `2026-05-31_20-34-44_Nyepur lagi 2.zip` (1.9 GB) — partial save fragment, no `level.dat`
- `2026-05-31_20-34-44_Nyepur lagi 2_TEST/` — incomplete extraction (no level.dat) ❌ **DON'T USE**

---

## 5. What is Broken / Blocking

### 🔴 Critical (stops build)

1. **Gradle dependency resolution fails.** Both `build.gradle` and `build.gradle.kts` ask for `com.github.Querz:NBT:6.1` or `net.querz:nbt:6.1` from Maven Central → 404. Jar is already local.
   - **Fix:** Keep `build.gradle` only, add `repositories { flatDir { dirs '.' } }` + `implementation name: 'nbt-6.1'` (or add `maven { url 'https://jitpack.io' }`).
   - **Delete:** `build.gradle.kts`, `settings.gradle.kts`.

2. **`net.querz.mca.MCAFile` cannot be used.** Confirmed via bytecode: reads MC 1.16 format (`Level.Sections`, `Level.TileEntities`). MC 1.20.1 uses root `sections` / `block_entities`. Query's `Chunk.deserialize()` will not parse 1.20.1 chunks.
   - **Decision:** Write custom `mca/McaFile.java` (4 KiB header + zlib per chunk, use `net.querz.nbt.io` for NBT only).

3. **querz 6.1 API gotchas.** `ListTag` has no `getCompound(i)` → use `list.asCompoundTagList().get(i)`. All `get*Tag()` methods are nullable.

4. **Two `ConversionExecutor` / `WorldIO` / `WorldValidator` variants.** `process/ConversionExecutor` calls `registry.bogeys()` — method doesn't exist on current registry API, so Path B doesn't compile.

5. **Path A's `RegionProcessor` written against APIs that don't exist.** `chunk.getSections()`, `ListTag.getCompound(i)` — doesn't compile.

6. **Missing slf4j jars.** Path A code uses `org.slf4j.Logger` but no jars in repo (Gradle would download, but Gradle is broken). Can't compile Path A without fixing #1 first.

7. **Never run end-to-end.** No conversion ever executed, not even on a test copy. Only `ConversionRegistry` + `QuickTest` have run.

---

## 6. Next Session Plan (in order)

### Step 1: Consolidate codebase
- **Keep:** Path A structure (`world/`, `validator/`, `processor/`, `executor/`), plus `registry/ConversionRegistry.java`
- **Delete:** Path B (`core/`, `process/`, `scan/`, `backup/`, `nbt/` handlers, `cli/RailConverterCLI` stub)
- **Delete:** Duplicate docs (keep `01-system-overview … 08-deployment-guide`, remove `01-overview … 08-implementation-notes`)
- **Delete:** `build.gradle.kts`, `settings.gradle.kts`, `sources.txt`

### Step 2: Fix Gradle build
```gradle
repositories {
    mavenCentral()
    flatDir { dirs '.' }  // local nbt-6.1.jar
}
dependencies {
    implementation name: 'nbt-6.1'
    implementation 'org.slf4j:slf4j-api:2.0.9'
    implementation 'ch.qos.logback:logback-classic:1.4.14'
    testImplementation 'org.junit.jupiter:junit-jupiter:5.10.1'
}
```
Run `gradlew build` to verify.

### Step 3: Write custom MCA reader/writer
`src/main/java/com/railconverter/mca/McaFile.java`:
- Read 4 KiB header (1024 entries: 3B offset + 1B sector count + 4B timestamp)
- Per-chunk: read at `offset*4096`, first 4B = length, 1B = compression (2=zlib), inflate, parse with `NBTInputStream`
- Expose `Map<ChunkPos, CompoundTag>` + `save()` method (re-compress with zlib, write atomically)
- **Copy untouched chunks byte-for-byte** (don't re-serialize)

### Step 4: Rewrite RegionProcessor
Against raw `CompoundTag` (MC 1.20.1 layout):
- `sections[]` → list, each has `block_states.palette[]` (list of `{Name, Properties}`)
  - Rewrite `Name` for narrow blocks (track/bogey/buffer)
  - Rewrite buffer `Properties.style` (`mono` → `standard`)
- `block_entities[]` → list of compounds:
  - `id="create:track"` → update `Connections[].Material` (narrow material → standard)
  - `id="railways:bogey"` → change to `id="create:bogey"` + update `BogeyData.BogeyStyle`
  - `id="railways:generic_crossing"` → update `PrimaryMaterial` + `SecondaryMaterial`
  - `id="railways:track_buffer_wood_variant"` → **preserve `Material` compound** (decorative wood)
- Scan `Items[]` arrays for narrow item IDs (player/entity inventories)

### Step 5: Write DataFileProcessor
`create_tracks.dat`:
- `data.RailGraphs[].Nodes[].Connections[].EdgeData.Material` (2,560 edges)
- `data.Trains[].Carriages[].FirstBogey.Type` / `SecondBogey.Type` (block IDs)
- `data.Trains[].Carriages[].FirstBogey.BogeyData.BogeyStyle` / `SecondBogey.BogeyData.BogeyStyle`
- `data.Trains[].Carriages[].Entity.Contraption.Blocks.Palette[]` (block IDs)
- `data.Trains[].Carriages[].Entity.Contraption.BlockEntities[]` (bogey BEs)

`level.dat`, `playerdata/*.dat`:
- Scan `Inventory[]` / `EnderItems[]` for narrow item IDs

### Step 6: Wire CLI entry point
`RailConverterCLI.main()`:
1. Validate (DataVersion 3465, no session.lock, structure)
2. Scan (count narrow content, estimate time)
3. Backup (per-file `.bak`: regions touched, `create_tracks.dat`, `level.dat`)
4. Convert (atomic per region: backup → modify → temp write → verify → rename)
5. Post-scan (assert zero `*_narrow` remaining)
6. Report (counts, warnings, backup location)

### Step 7: Test on real save copy
```powershell
cp -Recurse "$env:APPDATA\.minecraft\versions\CSTMGames' Creative Tendencies 1.5.2\saves\Nyepur lagi 2" `
              "C:\Users\ASUS\Downloads\rail-replacer-fabric-1.20.1-source\TEST_WORLD"

gradlew run --args="TEST_WORLD"
```

**Verify before loading in Minecraft:**
- Re-scan `create_tracks.dat` → expect 0 narrow edges
- Grep region files for `*_narrow` → expect 0 hits
- Load world in Minecraft, test train movement on converted tracks

---

## 7. Build Commands (working today)

### Compile registry + self-test (manual)
```powershell
cd C:\Users\ASUS\Downloads\rail-replacer-fabric-1.20.1-source
javac -cp nbt-6.1.jar -d build/classes `
  src\main\java\com\railconverter\registry\ConversionRegistry.java `
  src\test\java\com\railconverter\test\QuickTest.java
java -cp "build/classes;nbt-6.1.jar" com.railconverter.test.QuickTest
```
**Output:** 19 material + 3 bogey mappings, all `✓`

### Gradle (after fixing #1)
```powershell
gradlew build
gradlew run --args="<world-path>"
```

---

## 8. Key Files Reference

| File | Status | Notes |
|---|---|---|
| `nbt-6.1.jar` | ✅ Present | 90,063 B, from JitPack |
| `registry/ConversionRegistry.java` | ✅ Working | Only compiled+tested code |
| `test/QuickTest.java` | ✅ Working | Verifies all mappings |
| `build.gradle` | ❌ Broken | Dependency resolution fails |
| `processor/RegionProcessor.java` | ❌ Broken | Uses non-existent APIs |
| `docs/architecture/` | ⚠️ Duplicate | Two 01–08 sets, need cleanup |
| `REVERSE_ENGGINEERING.md` | ✅ Reference | Bytecode audit, NBT schemas |
| `2026-05-31_20-34-44_Nyepur lagi 2_TEST/` | ❌ Don't use | Incomplete (no level.dat) |

---

## 9. Risk Summary

| Risk | Likelihood | Mitigation |
|---|---|---|
| Tight curves post-conversion | High | Flag with `GAMEPLAY_WARNING`, manual review |
| Region file corruption | Low | Transactional `.bak` per file, atomic rename |
| NBT schema change (mod update) | Medium | Check DataVersion 3465 in validation |
| Partial conversion | Low | Post-scan asserts zero narrow content |
| Data loss (user error) | Medium | Backup before conversion, clear warnings |

---

## 10. Architecture Decisions

| Decision | Rationale |
|---|---|
| Offline tool | Avoids mod compatibility, full NBT access |
| Custom MCA reader | querz 6.1 incompatible with MC 1.20.1 |
| Per-region transactions | Limits blast radius, selective rollback |
| Fail-fast validation | Prevents partial corruption |
| No auto curve fix | Gameplay-critical, requires player decision |
| Standalone JAR | No Minecraft runtime dependency |

---

## 11. Verification Checklist (before Minecraft load)

- [ ] `create_tracks.dat`: 0 narrow materials in `EdgeData.Material`
- [ ] `create_tracks.dat`: 0 narrow bogey `Type` in trains
- [ ] Region grep: 0 hits for `track_.*_narrow` block IDs
- [ ] Region grep: 0 hits for `.*_narrow` material IDs in track BEs
- [ ] Region grep: 0 hits for `narrow.*bogey` block IDs
- [ ] Backup manifest complete (all modified regions listed)
- [ ] All `.bak` files present and correct size
- [ ] No `.tmp` files remain

---

## Next Session Resume

1. **Fix Gradle** (`build.gradle` repositories + delete `.kts` files)
2. **Write `mca/McaFile.java`** (4 KiB header + zlib + NBT passthrough)
3. **Rewrite `RegionProcessor`** (raw `CompoundTag` against MC 1.20.1 layout)
4. **Add `DataFileProcessor`** (`create_tracks.dat` edges + trains + palettes)
5. **Wire `RailConverterCLI`** (6-stage pipeline)
6. **Test on save copy** (validate → convert → verify → load in Minecraft)

**Current state:** Registry proven, architecture documented, no end-to-end conversion yet.
