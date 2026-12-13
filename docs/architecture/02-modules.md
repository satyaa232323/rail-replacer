# Module Architecture

**11 Core Modules**

---

## 1. WorldIO

**Responsibility:** Low-level region file & NBT I/O

**Key Operations:**
- Read/write region files (`.mca` format, 32×32 chunk grid)
- Parse/serialize NBT (gzip-compressed chunk data)
- Atomic file writes (temp → rename pattern)

**Dependencies:** `net.querz:NBT`, `java.nio.file`

**Key Classes:**
- `RegionFile` — Read/write region coordinates
- `ChunkData` — Wrapper for chunk NBT
- `AtomicWriter` — Safe file replacement

---

## 2. WorldValidator

**Responsibility:** Pre-flight & post-flight integrity checks

**Key Operations:**
- Check `level.dat` DataVersion (must be 3465+ for MC 1.20.1)
- Verify no `session.lock` (world must be closed)
- Confirm backup storage space
- Validate track graph node references post-conversion

**Dependencies:** WorldIO

**Key Classes:**
- `WorldFormatValidator` — Version checks
- `LockFileChecker` — Session lock detection
- `TrackGraphValidator` — Post-conversion graph integrity

---

## 3. NBTProcessor

**Responsibility:** Transform NBT structures for all block types

**Key Operations:**
- Update track block entities (`create:track` BE: `Connections[].Material`)
- Update bogey block entities (`railways:bogey` BE: preserve structure, only change block palette)
- Update buffer block entities (`railways:track_buffer_wood_variant` BE: preserve `Material` blockstate)
- Update train NBT (`CarriageBogey.Type` block ID strings)
- Update contraption palettes (`Contraption.Blocks.Palette[]`)

**Dependencies:** ConversionRegistry

**Key Classes:**
- `TrackBEHandler` — Transform track connections
- `BogeyBEHandler` — Update contraption bogey references
- `BufferBEHandler` — Preserve wood variant decoration
- `TrainNBTHandler` — Update bogey type strings
- `ContraptionPaletteHandler` — Block palette rewrites

---

## 4. WorldScanner

**Responsibility:** Enumerate all narrow-gauge content in world

**Key Operations:**
- Scan `region/*.mca` for narrow track/bogey/buffer blocks
- Parse `data/create_tracks.dat` for train bogey types
- Build inventory of:
  - Track positions + material IDs
  - Bogey positions + types
  - Train IDs + bogey references
  - Buffer positions

**Dependencies:** WorldIO, NBTProcessor

**Key Classes:**
- `RegionScanner` — Parallel region file scanning
- `TrackGraphScanner` — Parse `create_tracks.dat`
- `InventoryBuilder` — Aggregate scan results

**Output:** `ScanResult` with counts & coordinates

---

## 5. ConversionRegistry

**Responsibility:** Material & block ID mappings

**Key Operations:**
- Map narrow → standard track materials (via `CRTrackMaterials.NARROW_GAUGE` logic)
- Map bogey block IDs:
  - `railways:narrow_small_bogey` → `create:small_bogey`
  - `railways:narrow_scotch_bogey` → `create:small_bogey`
  - `railways:narrow_double_scotch_bogey` → `create:large_bogey`
- Map buffer IDs: `railways:buffer_narrow` → `railways:buffer`

**Dependencies:** None (data module)

**Key Classes:**
- `MaterialMap` — Track material ID pairs
- `BogeyMap` — Bogey block ID pairs
- `BufferMap` — Buffer block ID pairs

**Data:**
- 19 track material pairs (oak, spruce, birch, etc.)
- 3 bogey type mappings
- 1 buffer mapping

---

## 6. DependencyResolver

**Responsibility:** Order operations by block/entity dependencies

**Key Operations:**
- Build dependency graph:
  - Tracks (no deps)
  - Bogeys (depend on tracks via `TrackTargetingBehaviour`)
  - Trains (depend on bogeys via `CarriageBogey.Type`)
  - Contraptions (depend on bogeys in palette)
- Topological sort for safe execution order

**Dependencies:** ConversionRegistry

**Key Classes:**
- `DependencyGraph` — DAG builder
- `TopologicalSorter` — Execution order

**Output:** Ordered list of `ConversionTask`

---

## 7. ConversionPlanner

**Responsibility:** Build execution plan from scan results

**Key Operations:**
- For each narrow block/entity, create `ConversionTask`
- Group tasks by region file (for atomic writes)
- Detect curve warnings (track segments with tight angles)
- Estimate total operations & time

**Dependencies:** WorldScanner, ConversionRegistry, DependencyResolver

**Key Classes:**
- `TaskBuilder` — Generate tasks from scan
- `RegionGrouper` — Batch by region file
- `CurveAnalyzer` — Detect geometry issues

**Output:** `ConversionPlan` with tasks + warnings

---

## 8. BackupManager

**Responsibility:** Transactional per-file backup

**Key Operations:**
- Copy `region/r.x.z.mca` → `backup/region/r.x.z.mca.bak`
- Copy `data/create_tracks.dat` → `backup/data/create_tracks.dat.bak`
- Copy `level.dat` → `backup/level.dat.bak`
- Provide rollback: restore `.bak` files on error

**Dependencies:** WorldIO

**Key Classes:**
- `RegionBackup` — Per-region backup tracker
- `RollbackExecutor` — Restore from `.bak`

**Safety:** Atomic file ops; fail if backup fails

---

## 9. RegionProcessor

**Responsibility:** Process one region file atomically

**Key Operations:**
1. Load region file into memory
2. For each chunk with narrow content:
   - Apply NBT transformations
   - Update block palettes
3. Write to temp file
4. Atomic rename temp → original
5. Verify region integrity

**Dependencies:** WorldIO, NBTProcessor

**Key Classes:**
- `RegionTransformer` — Apply NBT handlers to chunks
- `ChunkProcessor` — Per-chunk transformation
- `InventoryHelper` — Handle player/entity inventories (search for narrow items)

---

## 10. TrackGraphProcessor

**Responsibility:** Update `create_tracks.dat` train bogey references

**Key Operations:**
- Parse `RailGraphs[]` (no changes needed; track material in BE, not graph)
- Update `Trains[].Carriages[].FirstBogey.Type` block ID strings
- Update `Trains[].Carriages[].SecondBogey.Type` block ID strings
- Preserve all other train state (position, speed, navigation, etc.)

**Dependencies:** WorldIO, NBTProcessor

**Key Classes:**
- `TrainNBTTransformer` — Rewrite bogey type strings
- `TrackGraphWriter` — Atomic `create_tracks.dat` replacement

---

## 11. ValidationEngine

**Responsibility:** Post-conversion integrity verification

**Key Operations:**
- Verify track graph nodes still reference valid blocks
- Check train bogey types match new block IDs
- Validate no orphaned contraption bogeys
- Generate `GAMEPLAY_WARNING` report for tight curves

**Dependencies:** WorldIO, WorldValidator

**Key Classes:**
- `GraphIntegrityChecker` — Track node validation
- `TrainConsistencyChecker` — Bogey type verification
- `CurveWarningReporter` — Gameplay issue flagging

**Output:** Validation report + warnings list

---

## Module Dependency Graph

```
                    ┌──────────────┐
                    │   WorldIO    │
                    └──────────────┘
                            │
        ┌───────────────────┼───────────────────┐
        ▼                   ▼                   ▼
┌──────────────┐    ┌──────────────┐    ┌──────────────┐
│WorldValidator│    │NBTProcessor  │    │BackupManager │
└──────────────┘    └──────────────┘    └──────────────┘
        │                   │                   │
        │                   ▼                   │
        │           ┌──────────────┐            │
        │           │ConversionReg │            │
        │           └──────────────┘            │
        │                   │                   │
        │                   ▼                   │
        │           ┌──────────────┐            │
        │           │DependencyRes │            │
        │           └──────────────┘            │
        │                   │                   │
        ▼                   ▼                   ▼
┌──────────────┐    ┌──────────────┐    ┌──────────────┐
│WorldScanner  │───▶│ConversionPlan│◀───│RegionProc    │
└──────────────┘    └──────────────┘    └──────────────┘
                            │
        ┌───────────────────┴───────────────────┐
        ▼                                       ▼
┌──────────────┐                        ┌──────────────┐
│TrackGraphProc│                        │ValidationEng │
└──────────────┘                        └──────────────┘
```

---

## Module Size Estimates

| Module | Lines of Code (est.) |
|--------|----------------------|
| WorldIO | 300 |
| WorldValidator | 150 |
| NBTProcessor | 500 |
| WorldScanner | 250 |
| ConversionRegistry | 100 (data) |
| DependencyResolver | 200 |
| ConversionPlanner | 300 |
| BackupManager | 200 |
| RegionProcessor | 350 |
| TrackGraphProcessor | 200 |
| ValidationEngine | 250 |
| **Total** | **~2800 LOC** |

---

## Testing Strategy

- **Unit tests:** Each module isolated (mock dependencies)
- **Integration tests:** Pipeline stages end-to-end
- **Fixture-based:** Use minimal test worlds (1 region, 1 train)
