# Conversion Pipeline

**6-Stage Transactional Flow**

---

## Stage 1: Pre-flight Validation

**Purpose:** Ensure world is convertible before any writes

**Steps:**
1. Check `level.dat` exists and is readable
2. Parse `DataVersion` field (must be 3465 for MC 1.20.1)
3. Check for `session.lock` file (must NOT exist)
4. Verify `data/create_tracks.dat` exists
5. Check backup destination has sufficient disk space
6. Validate `region/` directory structure

**Exit Criteria:**
- All checks pass → proceed to Stage 2
- Any check fails → abort with detailed error

**Validation Failures:**
- Wrong Minecraft version → ERROR: "World is MC 1.X.X, need 1.20.1"
- Server running → ERROR: "World locked, close server first"
- Insufficient space → ERROR: "Need X MB for backup, only Y MB free"
- Missing tracks file → WARNING: "No trains found, skip Stage 6"

---

## Stage 2: World Scanning

**Purpose:** Enumerate all narrow-gauge content

**Parallel Scan:**
- Scan `region/*.mca` files (parallel, one thread per region)
- Parse `data/create_tracks.dat` for train bogey types
- Search player inventories in `playerdata/*.dat`
- Search entity inventories in `entities/*.mca`

**Output:**
```java
class ScanResult {
    Map<BlockPos, TrackBE> narrowTracks;        // Position → Material ID
    Map<BlockPos, BogeyBlock> narrowBogeys;     // Position → Type
    Map<BlockPos, BufferBE> narrowBuffers;      // Position → Type
    List<TrainBogeyRef> trainBogeys;            // Train UUID → Bogey types
    List<InventoryItemRef> inventoryItems;      // Player/Entity → Item IDs
    Map<RegionCoord, Integer> regionCounts;     // Per-region narrow count
}
```

**Progress:**
- Report total regions scanned
- Report narrow blocks found per type
- Estimate conversion time (based on counts)

**Example Output:**
```
Scanned 42 regions in 3.2s
Found:
  - 2336 narrow oak tracks
  - 20 narrow spruce tracks
  - 12 tieless narrow tracks
  - 6 narrow bogeys (3 trains)
  - 2 narrow buffers
Estimated conversion: ~8 seconds
```

---

## Stage 3: Conversion Planning

**Purpose:** Build dependency-ordered task list + detect issues

**Steps:**
1. Build material mapping (via `ConversionRegistry`)
2. For each narrow block/entity, create `ConversionTask`:
   - Priority 1: Track BEs (no deps)
   - Priority 2: Bogey blocks & buffer BEs (depend on tracks)
   - Priority 3: Train NBT (depends on bogeys)
   - Priority 4: Contraption palettes (depends on bogeys)
   - Priority 5: Inventory items (independent)
3. Group tasks by region file (for atomic writes)
4. Run curve analyzer on track segments
5. Generate `GAMEPLAY_WARNING` list

**Output:**
```java
class ConversionPlan {
    List<ConversionTask> tasks;             // Ordered by priority
    Map<RegionCoord, List<Task>> regionGroups;
    List<CurveWarning> warnings;
    int totalOperations;
    Duration estimatedTime;
}
```

**Curve Warning Example:**
```
GAMEPLAY_WARNING: Tight curve detected
  Location: X=640, Y=156, Z=-6971 (Dimension: overworld)
  Current radius: ~1.8 blocks
  Minimum safe radius for standard gauge: ~2.5 blocks
  Risk: Train derailment at high speed
  Action: Manual review required after conversion
```

**Exit Criteria:**
- Task count matches scan result counts
- No dependency cycles detected
- Curve warnings logged (non-blocking)

---

## Stage 4: Backup Creation

**Purpose:** Enable rollback on failure

**Per-File Backup:**
1. For each region with narrow content:
   - `region/r.x.z.mca` → `backup/region/r.x.z.mca.bak`
2. Always backup:
   - `level.dat` → `backup/level.dat.bak`
   - `data/create_tracks.dat` → `backup/data/create_tracks.dat.bak`
3. Create `backup/conversion_manifest.json`:
   ```json
   {
     "timestamp": "2026-12-05T14:56:07Z",
     "worldName": "Nyepur lagi 2",
     "toolVersion": "1.0.0",
     "regionsBackedUp": ["r.0.0", "r.0.-1", ...],
     "totalNarrowBlocks": 2374
   }
   ```

**Safety:**
- Fail entire process if any backup fails
- Verify backup file size matches original
- Check backup directory is writable before Stage 1

**Disk Space:**
- Estimate: (regions modified) × (5 MB avg) + 2 MB overhead

---

## Stage 5: Conversion Execution

**Purpose:** Apply NBT transformations atomically per region

**Per-Region Flow:**
```
for each region in plan.regionGroups:
    1. Load region into memory (RegionFile)
    2. For each chunk with narrow content:
        a. Parse chunk NBT
        b. Apply track BE transforms (update Material)
        c. Apply bogey block transforms (change block ID)
        d. Apply buffer BE transforms (change block ID, preserve Material)
        e. Update contraption palettes if present
        f. Update block entities list
    3. Write modified chunks to temp file (r.x.z.mca.tmp)
    4. Atomic rename: tmp → original
    5. Verify region is readable
    6. If verification fails → restore from .bak → abort
```

**Train NBT Flow:**
```
1. Load data/create_tracks.dat
2. For each train in Trains[]:
    a. For each carriage:
        - Update FirstBogey.Type (block ID)
        - Update SecondBogey.Type (block ID)
        - Update BogeyStyle if narrow-specific
        - Update Contraption.Blocks.Palette[] (block IDs)
        - Update Contraption.BlockEntities[] (bogey BEs)
3. Write to data/create_tracks.dat.tmp
4. Atomic rename: tmp → original
5. Verify NBT parses
6. If fails → restore from .bak → abort
```

**Inventory Item Flow:**
```
1. Load playerdata/*.dat and entities/*.mca
2. For each inventory:
    a. Update narrow item IDs → standard
    b. Preserve Count, Slot, tag
3. Write atomically
```

**Error Handling:**
- **Any NBT corruption:** Rollback entire region + abort
- **Partial write:** Rollback entire region + abort
- **Unexpected NBT structure:** Log warning + skip block + continue

**Progress Reporting:**
```
[Stage 5] Processing regions...
  [1/42] r.0.0  : 56 tracks, 1 bogey   [OK]
  [2/42] r.0.-1 : 142 tracks, 2 bogeys [OK]
  ...
  [42/42] r.5.-3 : 8 tracks            [OK]
Completed 2374 conversions in 7.8s
```

---

## Stage 6: Post-conversion Validation

**Purpose:** Ensure conversion integrity

**Checks:**
1. **Track Graph Integrity:**
   - All `RailGraphs[]` nodes point to valid track blocks
   - All track BE `Connections[].Material` are standard IDs
   - No orphaned track segments

2. **Train Consistency:**
   - All `Train.Carriages[].FirstBogey.Type` exist in world
   - All bogey `BogeyStyle` valid for standard gauge
   - No bogey references to narrow blocks

3. **Contraption Consistency:**
   - All `Contraption.Blocks.Palette[]` have standard block IDs
   - Bogey BEs in contraptions match new block types

4. **Inventory Consistency:**
   - No narrow item IDs remain in player inventories
   - No narrow item IDs in entity inventories

**Output:**
```
[Stage 6] Validation results:
  ✓ Track graph integrity: PASS (2368 edges verified)
  ✓ Train bogey consistency: PASS (6 bogeys verified)
  ✓ Contraption palettes: PASS (3 contraptions verified)
  ✓ Inventory items: PASS (0 narrow items found)

GAMEPLAY_WARNING: 2 tight curves require manual review
  - X=640, Y=156, Z=-6971 (overworld)
  - X=320, Y=198, Z=-2128 (overworld)
```

**Failure Handling:**
- **Critical failures:** Trigger rollback
- **Warnings:** Log to `conversion_warnings.txt`, do NOT rollback

---

## Rollback Procedure

**Trigger Conditions:**
- NBT corruption during Stage 5
- Validation failure in Stage 6 (critical only)
- User-initiated abort (Ctrl+C with confirmation)

**Rollback Steps:**
1. For each region in `backup/conversion_manifest.json`:
   - Restore `backup/region/r.x.z.mca.bak` → `region/r.x.z.mca`
2. Restore `backup/level.dat.bak` → `level.dat`
3. Restore `backup/data/create_tracks.dat.bak` → `data/create_tracks.dat`
4. Delete temp files (`*.tmp`)
5. Create `rollback_report.txt` with failure reason

**Verification:**
- Compare restored file sizes with backup manifest
- Re-run Stage 1 validation on restored world

---

## Pipeline Summary

| Stage | Input | Output | Rollback? |
|-------|-------|--------|-----------|
| 1. Pre-flight | World path | Validation pass/fail | No (read-only) |
| 2. Scan | World files | ScanResult | No (read-only) |
| 3. Plan | ScanResult | ConversionPlan | No (compute-only) |
| 4. Backup | World files | .bak files | Partial (restore .bak) |
| 5. Execute | .bak + Plan | Modified world | Yes (restore from .bak) |
| 6. Validate | Modified world | Validation report | Yes (critical failures) |

---

## Success Criteria

- All stages complete without critical errors
- Post-validation passes all integrity checks
- Zero narrow blocks remain (confirmed by re-scan)
- Backup manifest complete
- Warnings logged but non-blocking

**Final Output:**
```
Conversion complete!
  - 2374 blocks converted
  - 3 trains updated
  - 0 items converted
  - 7.8 seconds elapsed

Backup stored in: backup/
Warnings: conversion_warnings.txt (2 items)

World ready to load in Minecraft.
```
