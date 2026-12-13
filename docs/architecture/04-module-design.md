# Module Design — 11 Concrete Modules

**Version:** 1.0.0  
**Architecture:** Layered + Pipeline

---

## Overview

11 modules organized in 3 layers:
1. **Foundation** (I/O, NBT, validation)
2. **Planning** (scanning, registry, dependencies)
3. **Execution** (backup, conversion processors, orchestration)

Dependency flow: Foundation → Planning → Execution. No circular dependencies.

---

## Module Dependency Graph

```
┌─────────────┐
│   WorldIO   │──┐
└─────────────┘  │
                 ├─→ ┌─────────────┐
┌─────────────┐  │   │WorldScanner │──┐
│NBTProcessor │──┤   └─────────────┘  │
└─────────────┘  │                    │
                 │   ┌─────────────┐  │
┌─────────────┐  │   │ Conversion  │  │
│World        │──┘   │  Registry   │  │
│Validator    │      └─────────────┘  │
└─────────────┘            │          │
                           ├──────────┤
                           │          │
                      ┌────▼──────────▼─────┐
                      │ Dependency Resolver │
                      └──────────┬───────────┘
                                 │
                      ┌──────────▼──────────┐
                      │ Conversion Planner  │
                      └──────────┬──────────┘
                                 │
                      ┌──────────▼──────────┐
                      │  Backup Manager     │
                      └──────────┬──────────┘
                                 │
              ┌──────────────────┼──────────────────┐
              │                  │                  │
       ┌──────▼──────┐  ┌────────▼────────┐  ┌────▼────────┐
       │  Region     │  │  TrackGraph     │  │  Bogey      │
       │ Processor   │  │   Processor     │  │ Processor   │
       └──────┬──────┘  └────────┬────────┘  └────┬────────┘
              │                  │                  │
              └──────────────────┼──────────────────┘
                                 │
                      ┌──────────▼──────────┐
                      │  Train Processor    │
                      └──────────┬──────────┘
                                 │
                      ┌──────────▼──────────┐
                      │ Conversion Executor │
                      └──────────┬──────────┘
                                 │
                      ┌──────────▼──────────┐
                      │ Validation Engine   │
                      └─────────────────────┘
```

---

## 1. WorldIO

**Layer:** Foundation  
**Dependencies:** None (filesystem only)

### Responsibilities
- Load world save directory structure
- Parse region files (`.mca` via Anvil format)
- Load `level.dat`, `create_tracks.dat`, `playerdata/*.dat`
- Write modified files atomically (rename temp → target)
- Enumerate all relevant files for conversion

### Public API
```java
public interface WorldIO {
    WorldContext loadWorld(Path worldPath);
    RegionFile loadRegion(Path regionPath);
    NbtCompound loadDat(Path datPath);
    void saveRegion(Path regionPath, RegionFile region);
    void saveDat(Path datPath, NbtCompound nbt);
    List<Path> listRegions(Path worldPath);
    List<Path> listPlayerData(Path worldPath);
}
```

### Key Classes
- `WorldContext` — Holds paths to all world files
- `RegionFile` — Wrapper for `.mca` chunks (delegates to NBTProcessor)

---

## 2. NBTProcessor

**Layer:** Foundation  
**Dependencies:** `net.querz:nbt` or `prismarine-nbt`

### Responsibilities
- Parse NBT binary (gzip/zlib, big-endian)
- Serialize NBT to binary
- Traverse compound/list tags
- Safe get/set with type checking
- Clone NBT trees (for backup)

### Public API
```java
public interface NBTProcessor {
    NbtCompound parseCompound(byte[] data);
    byte[] serialize(NbtCompound nbt);
    NbtTag get(NbtCompound compound, String path); // "Connections[0].Material"
    void set(NbtCompound compound, String path, NbtTag value);
    NbtCompound clone(NbtCompound nbt);
}
```

### Key Classes
- `NbtCompound`, `NbtList`, `NbtString`, etc. (from library)
- `NbtPath` — Helper for dot-notation path traversal

---

## 3. WorldValidator

**Layer:** Foundation  
**Dependencies:** `WorldIO`, `NBTProcessor`

### Responsibilities
- Verify `DataVersion >= 3465` (MC 1.20.1)
- Check `create_tracks.dat` exists
- Detect mod presence markers (optional: check for Create/Railways NBT signatures)
- Reject unsupported world formats
- Pre-conversion structural checks

### Public API
```java
public interface WorldValidator {
    ValidationResult validate(WorldContext world);
}

public class ValidationResult {
    boolean valid;
    List<String> errors;
    List<String> warnings;
}
```

### Validation Checks
1. `level.dat` exists and readable
2. `DataVersion >= 3465`
3. `data/create_tracks.dat` exists
4. At least one `region/*.mca` file present
5. No file corruption (gzip readable)

---

## 4. WorldScanner

**Layer:** Planning  
**Dependencies:** `WorldIO`, `NBTProcessor`, `ConversionRegistry`

### Responsibilities
- Index all narrow-gauge entities in world
- Build occurrence map (block ID → locations)
- Count materials, blocks, items for conversion report
- Identify trains with narrow bogeys
- Detect generic crossings with narrow materials

### Public API
```java
public interface WorldScanner {
    ScanResult scan(WorldContext world);
}

public class ScanResult {
    Map<String, List<BlockLocation>> narrowBlocks;
    Map<String, List<BELocation>> narrowBlockEntities;
    Map<String, Integer> narrowMaterialCounts;
    List<TrainReference> trainsWithNarrowBogeys;
    List<GenericCrossingLocation> crossingsWithNarrowMaterials;
    int totalNarrowItems;
}
```

### Key Classes
- `BlockLocation` — Dimension, chunk, palette index
- `BELocation` — Dimension, chunk, BE array index
- `TrainReference` — Train UUID, carriage indices

---

## 5. ConversionRegistry

**Layer:** Planning  
**Dependencies:** None (static tables)

### Responsibilities
- Store material/block/style/item ID mappings
- Provide forward & reverse lookup
- Validate narrow IDs (detect unknown variants)
- Expose complete narrow ID sets

### Public API
```java
public interface ConversionRegistry {
    String convertMaterial(String narrowMaterial);
    String convertBlock(String narrowBlock);
    String convertBogeyStyle(String narrowStyle);
    String convertItem(String narrowItem);
    
    boolean isNarrowMaterial(String id);
    boolean isNarrowBlock(String id);
    
    Set<String> getAllNarrowMaterials();
    Set<String> getAllNarrowBlocks();
}
```

### Implementation
- Hardcoded `Map<String, String>` from `03-conversion-rules.md` tables
- Lazy initialization for performance
- Immutable after construction

---

## 6. DependencyResolver

**Layer:** Planning  
**Dependencies:** `WorldScanner`, `ConversionRegistry`

### Responsibilities
- Detect train ↔ track dependencies
- Enforce complete conversions (cannot convert tracks without trains)
- Build dependency graph
- Validate selective conversion requests

### Public API
```java
public interface DependencyResolver {
    DependencyGraph buildGraph(ScanResult scanResult);
    List<String> validateScope(ConversionScope scope, DependencyGraph graph);
}

public class DependencyGraph {
    Map<TrainReference, Set<String>> trainToMaterials;
    Map<String, Set<TrainReference>> materialToTrains;
}
```

### Rules
- If train has narrow bogeys, **all tracks it uses** must be converted
- If track material converted, **all trains using that material** must be converted
- Partial conversion of single material allowed **only if** no trains depend on it

---

## 7. ConversionPlanner

**Layer:** Planning  
**Dependencies:** `WorldScanner`, `DependencyResolver`

### Responsibilities
- Build execution plan (file order, conversion steps)
- Determine which files need modification
- Optimize file read order
- Apply selective conversion filters

### Public API
```java
public interface ConversionPlanner {
    ConversionPlan buildPlan(ScanResult scanResult, ConversionScope scope);
}

public class ConversionPlan {
    List<Path> regionFilesToConvert;
    List<Path> datFilesToConvert;
    List<String> materialsInScope;
    List<TrainReference> trainsInScope;
    int estimatedChanges;
}
```

### File Ordering
1. `create_tracks.dat` (rail graphs)
2. `region/*.mca` (track blocks, BEs)
3. `entities/*.mca` (item entities)
4. `level.dat` (player inventory)
5. `playerdata/*.dat` (player inventories)

---

## 8. BackupManager

**Layer:** Execution  
**Dependencies:** `WorldIO`

### Responsibilities
- Create per-file `.backup` copies
- Atomic write (write to temp, rename)
- Rollback on failure (restore from `.backup`)
- Verify backup integrity (checksum)
- Clean up backups on success

### Public API
```java
public interface BackupManager {
    void backupFile(Path filePath);
    void atomicWrite(Path filePath, byte[] data);
    void rollbackFile(Path filePath);
    void rollbackAll(List<Path> files);
    void cleanupBackups(List<Path> files);
}
```

### Backup Format
```
world/region/r.0.-1.mca           → world/region/r.0.-1.mca.backup
world/data/create_tracks.dat      → world/data/create_tracks.dat.backup
```

**Atomic Write:**
1. Write to `r.0.-1.mca.tmp`
2. Rename `r.0.-1.mca` → `r.0.-1.mca.backup` (if not exists)
3. Rename `r.0.-1.mca.tmp` → `r.0.-1.mca`

---

## 9. RegionProcessor

**Layer:** Execution  
**Dependencies:** `NBTProcessor`, `ConversionRegistry`

### Responsibilities
- Convert region/entity MCA files
- Replace block IDs in palette
- Replace material strings in track BEs
- Replace buffer blockstate properties
- Replace bogey BE IDs & styles
- Convert items in containers/entities
- **Includes helper:** Inventory item scanner

### Public API
```java
public interface RegionProcessor {
    RegionFile convert(RegionFile region);
}
```

### Conversion Steps (per chunk)
1. **Palette scan:** Replace narrow block IDs
2. **Track BE scan:** Replace `Connections[].Material`
3. **Bogey BE scan:** Replace `id` + `BogeyData.BogeyStyle`
4. **Generic crossing scan:** Replace `PrimaryMaterial` + `SecondaryMaterial`
5. **Buffer scan:** Change blockstate `style` property
6. **Container scan:** Replace narrow item IDs in `Items[]`

### Helper: Inventory Scanner
```java
class InventoryHelper {
    void convertItems(NbtList items, ConversionRegistry registry);
}
```

---

## 10. TrackGraphProcessor

**Layer:** Execution  
**Dependencies:** `NBTProcessor`, `ConversionRegistry`

### Responsibilities
- Convert `create_tracks.dat`
- Replace `RailGraphs[].Nodes[].Connections[].EdgeData.Material`
- Preserve graph geometry (nodes, edges, points)
- Validate material consistency after conversion

### Public API
```java
public interface TrackGraphProcessor {
    NbtCompound convert(NbtCompound createTracksDat);
}
```

### Conversion Steps
1. Load `data.RailGraphs[]` list
2. For each graph:
   - For each node:
     - For each connection:
       - Replace `EdgeData.Material` string
3. Write back to `create_tracks.dat`

---

## 11. BogeyProcessor

**Layer:** Execution  
**Dependencies:** `NBTProcessor`, `ConversionRegistry`

### Responsibilities
- Convert bogey blocks in region palette
- Convert bogey BEs (`railways:bogey` → `create:bogey`)
- Replace bogey styles in BEs

### Public API
```java
public interface BogeyProcessor {
    void convertPalette(NbtList palette);
    void convertBlockEntity(NbtCompound be);
}
```

### Integration
Called by `RegionProcessor` for region files, `TrainProcessor` for contraption palette.

---

## 12. TrainProcessor

**Layer:** Execution  
**Dependencies:** `NBTProcessor`, `ConversionRegistry`, `BogeyProcessor`

### Responsibilities
- Convert `create_tracks.dat` train entries
- Replace `Carriages[].FirstBogey.Type` & `SecondBogey.Type`
- Replace `Carriages[].FirstBogey.BogeyData.BogeyStyle` & `SecondBogey.BogeyData.BogeyStyle`
- Convert contraption palette/BEs in `Carriages[].Entity.Contraption.Blocks`

### Public API
```java
public interface TrainProcessor {
    void convertTrain(NbtCompound train);
}
```

### Conversion Steps (per train)
1. For each carriage:
   - Convert `FirstBogey.Type` & `BogeyData.BogeyStyle`
   - Convert `SecondBogey.Type` & `BogeyData.BogeyStyle`
   - Convert `Entity.Contraption.Blocks.Palette[]` (call `BogeyProcessor`)
   - Convert `Entity.Contraption.Blocks.BlockEntities[]` (call `BogeyProcessor`)

---

## 13. ConversionExecutor

**Layer:** Execution (Orchestrator)  
**Dependencies:** All processors + `BackupManager`

### Responsibilities
- Orchestrate stages 4-5 from pipeline
- Execute conversion plan
- Handle failures (rollback)
- Report progress

### Public API
```java
public interface ConversionExecutor {
    ExecutionResult execute(ConversionPlan plan);
}

public class ExecutionResult {
    boolean success;
    int filesConverted;
    int changesApplied;
    List<String> errors;
    Duration elapsed;
}
```

### Execution Flow
1. For each file in plan:
   - Backup file (`BackupManager.backupFile`)
   - Load file (`WorldIO`)
   - Convert file (dispatch to appropriate processor)
   - Atomic write (`BackupManager.atomicWrite`)
   - On error: rollback + abort
2. If all files succeed: cleanup backups
3. If any file fails: rollback all + report error

---

## 14. ValidationEngine

**Layer:** Execution  
**Dependencies:** `WorldScanner`, `ConversionRegistry`

### Responsibilities
- Post-conversion validation
- Detect remaining narrow IDs (fatal error)
- Check train-track compatibility
- Detect curve radius violations (warning only)

### Public API
```java
public interface ValidationEngine {
    ValidationReport validate(WorldContext world);
}

public class ValidationReport {
    boolean passed;
    List<String> errors;
    List<GameplayWarning> warnings;
}

public class GameplayWarning {
    String type; // "CURVE_RADIUS_EXCEEDED"
    String message;
    BlockLocation location;
}
```

### Validation Checks
1. **No narrow IDs:** Scan world for any `railways:*_narrow` (fatal if found)
2. **Material consistency:** All rail graph materials in standard registry
3. **Train compatibility:** All trains have standard bogeys
4. **Curve radius:** Flag tight curves (non-fatal)

---

## Module Interaction Example

**Scenario:** Convert oak narrow tracks in world

```java
// 1. Foundation
WorldContext world = worldIO.loadWorld(Paths.get("saves/MyWorld"));
ValidationResult validation = worldValidator.validate(world);
if (!validation.valid) abort();

// 2. Planning
ScanResult scan = worldScanner.scan(world);
DependencyGraph deps = dependencyResolver.buildGraph(scan);
ConversionScope scope = ConversionScope.materials("railways:oak_narrow");
ConversionPlan plan = conversionPlanner.buildPlan(scan, scope);

// 3. Execution
ExecutionResult result = conversionExecutor.execute(plan);
if (!result.success) {
    backupManager.rollbackAll(plan.allFiles());
    abort();
}

// 4. Post-validation
ValidationReport report = validationEngine.validate(world);
if (!report.passed) {
    backupManager.rollbackAll(plan.allFiles());
    abort();
}

backupManager.cleanupBackups(plan.allFiles());
```

---

## Testing Strategy

Each module must have:
1. **Unit tests** — Test public API in isolation (mock dependencies)
2. **Integration tests** — Test module pairs (e.g., `WorldScanner` + `ConversionRegistry`)
3. **Synthetic fixtures** — Minimal NBT samples for each conversion case

See `07-testing-plan.md` for 18 specific test cases.

---

## Next Steps

1. Implement foundation layer (`WorldIO`, `NBTProcessor`, `WorldValidator`)
2. Implement `ConversionRegistry` with hardcoded tables
3. Build test harness with synthetic world samples
4. Implement planning layer (`WorldScanner`, `DependencyResolver`, `ConversionPlanner`)
