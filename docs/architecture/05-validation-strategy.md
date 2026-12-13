# Validation Strategy — Pre, Mid, Post Checks

**Version:** 1.0.0  
**Purpose:** Ensure data integrity at every pipeline stage

---

## Overview

Three validation tiers:
1. **Pre-conversion** — Structural checks before any changes
2. **Mid-conversion** — Transactional checks during execution
3. **Post-conversion** — Completeness & gameplay checks after execution

**Philosophy:** Fail-fast on errors, warn on gameplay impacts (non-fatal).

---

## 1. Pre-Conversion Validation

**Module:** `WorldValidator`  
**Stage:** Before any file backup  
**Fatal on failure:** Yes (abort immediately)

### 1.1 Checks

| Check | Description | Error Type |
|---|---|---|
| **World format** | `level.dat` exists & readable | FATAL |
| **DataVersion** | `>= 3465` (MC 1.20.1 minimum) | FATAL |
| **Create data** | `data/create_tracks.dat` exists | FATAL |
| **Region files** | At least one `region/*.mca` present | FATAL |
| **File corruption** | All `.dat` files gzip-decompressible | FATAL |
| **Mod signatures** | (Optional) Detect Create/Railways NBT markers | WARNING |

### 1.2 Implementation

```java
public class WorldValidator {
    public ValidationResult validate(WorldContext world) {
        List<String> errors = new ArrayList<>();
        
        // Check 1: level.dat
        Path levelDat = world.path().resolve("level.dat");
        if (!Files.exists(levelDat)) {
            errors.add("level.dat not found");
        } else {
            try {
                NbtCompound nbt = nbtProcessor.parseCompound(
                    Files.readAllBytes(levelDat)
                );
                int dataVersion = nbt.getInt("Data.DataVersion");
                if (dataVersion < 3465) {
                    errors.add("DataVersion " + dataVersion + " < 3465 (MC 1.20.1 required)");
                }
            } catch (Exception e) {
                errors.add("level.dat corrupted: " + e.getMessage());
            }
        }
        
        // Check 2: create_tracks.dat
        Path tracksDat = world.path().resolve("data/create_tracks.dat");
        if (!Files.exists(tracksDat)) {
            errors.add("data/create_tracks.dat not found (Create mod data missing)");
        }
        
        // Check 3: Region files
        List<Path> regions = worldIO.listRegions(world.path());
        if (regions.isEmpty()) {
            errors.add("No region files found in region/");
        }
        
        return new ValidationResult(!errors.isEmpty(), errors);
    }
}
```

---

## 2. Scanning Validation

**Module:** `WorldScanner`  
**Stage:** After pre-conversion, before planning  
**Fatal on failure:** No (planning may still proceed)

### 2.1 Checks

| Check | Description | Action |
|---|---|---|
| **Unknown narrow IDs** | Detect narrow IDs not in registry | FATAL |
| **Empty scan** | No narrow entities found | WARNING (user confirmation) |
| **Material orphans** | Materials in graph but not in world blocks | WARNING |
| **Train orphans** | Trains reference non-existent materials | WARNING |

### 2.2 Implementation

```java
public class WorldScanner {
    public ScanResult scan(WorldContext world) {
        ScanResult result = new ScanResult();
        
        // Scan all files, collect narrow IDs
        for (Path regionFile : worldIO.listRegions(world.path())) {
            RegionFile region = worldIO.loadRegion(regionFile);
            for (Chunk chunk : region.chunks()) {
                for (BlockState block : chunk.palette()) {
                    String id = block.getName();
                    if (id.contains("narrow")) {
                        // Validate against registry
                        if (!registry.isNarrowBlock(id)) {
                            result.addError("Unknown narrow block: " + id);
                        } else {
                            result.addNarrowBlock(id, new BlockLocation(regionFile, chunk, block));
                        }
                    }
                }
            }
        }
        
        // Warn if empty
        if (result.narrowBlocks.isEmpty() && result.narrowMaterials.isEmpty()) {
            result.addWarning("No narrow-gauge entities found (already converted?)");
        }
        
        return result;
    }
}
```

---

## 3. Dependency Validation

**Module:** `DependencyResolver`  
**Stage:** During planning  
**Fatal on failure:** Yes (incomplete conversion rejected)

### 3.1 Checks

| Check | Description | Error Type |
|---|---|---|
| **Train-track link** | Trains with narrow bogeys require narrow tracks | FATAL |
| **Partial conversion** | Selective scope must not break train-track links | FATAL |
| **Material completeness** | Converting material X requires converting all blocks of X | FATAL |

### 3.2 Rules

**Rule 1: Complete Train Conversion**  
If train has narrow bogeys → all materials in its graph must be converted.

```java
for (TrainReference train : scanResult.trainsWithNarrowBogeys) {
    Set<String> materials = graph.getTrainMaterials(train);
    for (String material : materials) {
        if (!scope.includesMaterial(material)) {
            errors.add("Train " + train.id() + " uses " + material + 
                       " but material not in conversion scope");
        }
    }
}
```

**Rule 2: Complete Track Conversion**  
If material converted → all trains using that material must be converted.

```java
for (String material : scope.materials()) {
    Set<TrainReference> trains = graph.getMaterialTrains(material);
    for (TrainReference train : trains) {
        if (train.hasNarrowBogeys() && !scope.includesTrain(train)) {
            errors.add("Material " + material + " used by train " + train.id() + 
                       " but train has narrow bogeys not in scope");
        }
    }
}
```

---

## 4. Mid-Conversion Validation

**Module:** `ConversionExecutor` + individual processors  
**Stage:** During file conversion  
**Fatal on failure:** Yes (rollback triggered)

### 4.1 Atomic Write Validation

```java
public class BackupManager {
    public void atomicWrite(Path filePath, byte[] data) {
        // 1. Validate data before write
        if (data == null || data.length == 0) {
            throw new ConversionException("Empty data for " + filePath);
        }
        
        // 2. Write to temp
        Path temp = filePath.resolveSibling(filePath.getFileName() + ".tmp");
        Files.write(temp, data);
        
        // 3. Verify temp file readable
        try {
            byte[] verify = Files.readAllBytes(temp);
            if (verify.length != data.length) {
                throw new ConversionException("Temp file size mismatch");
            }
        } catch (Exception e) {
            Files.deleteIfExists(temp);
            throw new ConversionException("Temp file verification failed", e);
        }
        
        // 4. Atomic rename
        Files.move(temp, filePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
```

### 4.2 Conversion Consistency

Each processor validates conversions:

```java
public class RegionProcessor {
    public RegionFile convert(RegionFile region) {
        for (Chunk chunk : region.chunks()) {
            // Validate palette before conversion
            validatePalette(chunk.palette());
            
            // Convert
            convertPalette(chunk.palette());
            
            // Validate palette after conversion
            if (hasNarrowBlocks(chunk.palette())) {
                throw new ConversionException("Narrow blocks remain after conversion");
            }
        }
        return region;
    }
    
    private void validatePalette(List<BlockState> palette) {
        for (BlockState block : palette) {
            String id = block.getName();
            if (id.contains("narrow") && !registry.isNarrowBlock(id)) {
                throw new ConversionException("Unknown narrow block in palette: " + id);
            }
        }
    }
}
```

---

## 5. Post-Conversion Validation

**Module:** `ValidationEngine`  
**Stage:** After all files written, before backup cleanup  
**Fatal on failure:** Yes (rollback triggered)

### 5.1 Completeness Checks (FATAL)

| Check | Description | Action on Failure |
|---|---|---|
| **No narrow IDs** | Scan world for any `railways:*_narrow` | ROLLBACK |
| **Material registry** | All materials in `create_tracks.dat` are standard | ROLLBACK |
| **Train bogeys** | All trains have `create:small_bogey` / `create:large_bogey` | ROLLBACK |
| **Bogey BE IDs** | All bogey BEs have `id: create:bogey` | ROLLBACK |
| **Item IDs** | No narrow items in inventories/entities | ROLLBACK |

### 5.2 Gameplay Checks (WARNING)

| Check | Description | Severity |
|---|---|---|
| **Curve radius** | Tight narrow curves exceed standard placement limit | `GAMEPLAY_WARNING` |
| **Train length** | Long trains on tight curves may clip visually | `GAMEPLAY_WARNING` |

### 5.3 Implementation

```java
public class ValidationEngine {
    public ValidationReport validate(WorldContext world) {
        ValidationReport report = new ValidationReport();
        
        // FATAL: Check for remaining narrow IDs
        ScanResult postScan = worldScanner.scan(world);
        if (!postScan.narrowBlocks.isEmpty()) {
            report.addError("Narrow blocks remain after conversion: " + 
                            postScan.narrowBlocks.keySet());
        }
        if (!postScan.narrowMaterials.isEmpty()) {
            report.addError("Narrow materials remain in graph: " + 
                            postScan.narrowMaterials.keySet());
        }
        
        // FATAL: Check train bogeys
        NbtCompound tracksDat = worldIO.loadDat(world.path().resolve("data/create_tracks.dat"));
        NbtList trains = tracksDat.getCompound("data").getList("Trains");
        for (int i = 0; i < trains.size(); i++) {
            NbtCompound train = trains.getCompound(i);
            validateTrainBogeys(train, report);
        }
        
        // WARNING: Check curve radius
        checkCurveRadius(tracksDat, report);
        
        return report;
    }
    
    private void validateTrainBogeys(NbtCompound train, ValidationReport report) {
        NbtList carriages = train.getList("Carriages");
        for (int i = 0; i < carriages.size(); i++) {
            NbtCompound carriage = carriages.getCompound(i);
            String firstType = carriage.getCompound("FirstBogey").getString("Type");
            String secondType = carriage.getCompound("SecondBogey").getString("Type");
            
            if (firstType.contains("narrow") || secondType.contains("narrow")) {
                report.addError("Train " + train.getString("Id") + 
                                " has narrow bogey in carriage " + i);
            }
        }
    }
    
    private void checkCurveRadius(NbtCompound tracksDat, ValidationReport report) {
        // Check for tight curves (narrow scaling factor 0.5)
        // Post-conversion, these curves may exceed standard placement limit
        // but remain geometrically valid
        
        NbtList graphs = tracksDat.getCompound("data").getList("RailGraphs");
        for (int i = 0; i < graphs.size(); i++) {
            NbtCompound graph = graphs.getCompound(i);
            NbtList nodes = graph.getList("Nodes");
            
            for (int j = 0; j < nodes.size(); j++) {
                NbtCompound node = nodes.getCompound(j);
                NbtList connections = node.getList("Connections");
                
                for (int k = 0; k < connections.size(); k++) {
                    NbtCompound conn = connections.getCompound(k);
                    if (conn.getCompound("EdgeData").getBoolean("IsTurn")) {
                        // Check curve geometry
                        double curveAngle = calculateCurveAngle(conn);
                        if (curveAngle < 22.5) { // Standard minimum
                            BlockLocation loc = getNodeLocation(node);
                            report.addWarning(new GameplayWarning(
                                "CURVE_RADIUS_EXCEEDED",
                                "Tight curve (angle: " + curveAngle + "°) exceeds standard placement limit. " +
                                "Existing curve remains valid but cannot be manually placed at this radius in standard gauge.",
                                loc
                            ));
                        }
                    }
                }
            }
        }
    }
}
```

---

## 6. Curve Radius Validation Detail

### 6.1 Background

Steam 'n' Rails scales narrow-gauge curve limits by `0.5d` (tighter curves allowed). Post-conversion:
- **Existing curves:** Geometry preserved exactly (safe)
- **Manual placement:** Cannot place new curves at same radius in standard gauge
- **Visual impact:** Long trains may clip on tight curves

### 6.2 Detection Algorithm

```java
private double calculateCurveAngle(NbtCompound connection) {
    NbtCompound bezier = connection.getCompound("EdgeData").getCompound("BezierConnection");
    
    // Extract axes at start and end
    NbtList axes0 = bezier.getCompound("Axes").getList("0");
    NbtList axes1 = bezier.getCompound("Axes").getList("1");
    
    Vec3 axis0 = new Vec3(axes0.getDouble(0), axes0.getDouble(1), axes0.getDouble(2));
    Vec3 axis1 = new Vec3(axes1.getDouble(0), axes1.getDouble(1), axes1.getDouble(2));
    
    // Calculate angle between axes (in degrees)
    double dot = axis0.dot(axis1);
    double angle = Math.toDegrees(Math.acos(dot));
    
    return angle;
}
```

### 6.3 Warning Format

```
GAMEPLAY_WARNING: Tight curve at world spawn (0, 64, 0)
  Angle: 15.3° (standard minimum: 22.5°)
  Impact: Curve remains functional but cannot be manually rebuilt at this radius.
          Long trains (>3 carriages) may experience visual clipping.
  Action: Consider widening curve or shortening trains on this route.
```

---

## 7. Validation Report Format

### 7.1 Success Case

```
Conversion Validation: PASSED

Pre-conversion:
  ✓ World format valid (DataVersion: 3465)
  ✓ Create data present
  ✓ 50 region files found

Scan:
  → 1364 narrow track blocks found
  → 2368 narrow material edges found
  → 3 trains with narrow bogeys found

Post-conversion:
  ✓ No narrow IDs remain
  ✓ All materials standard gauge
  ✓ All trains compatible
  
Warnings:
  ⚠ 2 tight curves exceed standard placement limit (see details below)

Conversion COMPLETE. World ready for gameplay.
```

### 7.2 Failure Case

```
Conversion Validation: FAILED

Post-conversion errors:
  ✗ 5 narrow blocks remain in region/r.0.-1.mca
    - railways:track_oak_narrow at chunk [0, 0]
    - railways:buffer_narrow at chunk [1, 0]
  ✗ Train f8e3d2c1-... has narrow bogey in carriage 0
  
ROLLBACK initiated. World restored to pre-conversion state.
```

---

## 8. Error Handling Strategy

### 8.1 Error Severity Levels

| Level | Action | Examples |
|---|---|---|
| **FATAL** | Abort + Rollback | Unknown ID, corrupted NBT, conversion incomplete |
| **WARNING** | Log + Continue | Curve radius, empty scan, material orphans |
| **INFO** | Log only | File counts, progress updates |

### 8.2 Rollback Triggers

Rollback on:
1. Any pre-conversion FATAL error
2. Any mid-conversion exception
3. Any post-conversion FATAL error

Do NOT rollback on:
1. Warnings (curve radius, etc.)
2. User cancellation (keep partial work, let user decide)

---

## 9. Test Coverage

Each validation tier must have:
1. **Positive tests** — Valid world passes
2. **Negative tests** — Invalid world caught at correct stage
3. **Edge cases** — Empty world, single narrow block, etc.

See `07-testing-plan.md` for 18 specific test cases covering all validation scenarios.

---

## Next Steps

1. Implement `WorldValidator` with pre-conversion checks
2. Implement `ValidationEngine` with post-conversion checks
3. Add curve radius detection algorithm
4. Write test suite for all validation tiers
