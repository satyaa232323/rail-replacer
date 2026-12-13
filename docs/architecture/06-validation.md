# Validation Architecture

**Pre-flight, Post-flight, and Gameplay Integrity Checks**

---

## 1. Pre-flight Validation (Stage 1)

**Purpose:** Ensure world is convertible before any writes

---

### 1.1 WorldFormatValidator

**Check 1: level.dat Exists**
```java
boolean validateLevelDat(Path worldDir) {
    Path levelDat = worldDir.resolve("level.dat");
    if (!Files.exists(levelDat)) {
        throw new ValidationException("Missing level.dat");
    }
    if (!Files.isReadable(levelDat)) {
        throw new ValidationException("Cannot read level.dat");
    }
    return true;
}
```

**Check 2: Minecraft Version**
```java
int validateDataVersion(CompoundTag levelDat) {
    CompoundTag data = levelDat.getCompound("Data");
    int version = data.getInt("DataVersion");
    
    if (version != 3465) {
        throw new ValidationException(
            "World is Minecraft " + dataVersionToMC(version) + 
            ", need 1.20.1 (DataVersion 3465)"
        );
    }
    return version;
}
```

**Check 3: No Active Server**
```java
boolean validateNoSessionLock(Path worldDir) {
    Path sessionLock = worldDir.resolve("session.lock");
    if (Files.exists(sessionLock)) {
        throw new ValidationException(
            "World locked by active server. Close server first."
        );
    }
    return true;
}
```

**Check 4: Backup Space**
```java
boolean validateBackupSpace(Path worldDir, Path backupDir) {
    long worldSize = calculateDirSize(worldDir);
    long availableSpace = Files.getFileStore(backupDir).getUsableSpace();
    
    long requiredSpace = worldSize / 2;  // Estimate: 50% of world size
    
    if (availableSpace < requiredSpace) {
        throw new ValidationException(
            "Insufficient disk space. Need " + formatBytes(requiredSpace) +
            ", only " + formatBytes(availableSpace) + " available."
        );
    }
    return true;
}
```

**Check 5: Directory Structure**
```java
boolean validateWorldStructure(Path worldDir) {
    List<String> required = List.of(
        "level.dat",
        "region/",
        "data/"
    );
    
    for (String path : required) {
        if (!Files.exists(worldDir.resolve(path))) {
            throw new ValidationException("Missing " + path);
        }
    }
    return true;
}
```

---

### 1.2 ModVersionValidator

**Check: Track Graph Exists (Optional)**
```java
boolean validateTrackGraph(Path worldDir) {
    Path trackDat = worldDir.resolve("data/create_tracks.dat");
    
    if (!Files.exists(trackDat)) {
        log.warn("No create_tracks.dat found. No trains will be converted.");
        return false;  // Non-blocking warning
    }
    
    return true;
}
```

---

## 2. Post-flight Validation (Stage 6)

**Purpose:** Verify conversion integrity after NBT writes

---

### 2.1 TrackGraphValidator

**Check 1: Graph Node Integrity**
```java
List<ValidationError> validateTrackGraph(CompoundTag tracksDat, World world) {
    List<ValidationError> errors = new ArrayList<>();
    CompoundTag graphs = tracksDat.getCompound("data")
                                   .getCompound("RailGraphs");
    
    for (String materialId : graphs.getAllKeys()) {
        ListTag graphList = graphs.getList(materialId, TAG_COMPOUND);
        
        for (CompoundTag graph : graphList) {
            CompoundTag nodes = graph.getCompound("nodes");
            
            for (String nodeKey : nodes.getAllKeys()) {
                BlockPos pos = parseNodeKey(nodeKey);
                
                // Verify block exists and is a track
                BlockState state = world.getBlockState(pos);
                if (!(state.getBlock() instanceof TrackBlock)) {
                    errors.add(new ValidationError(
                        "Graph node at " + pos + " points to non-track block",
                        Severity.CRITICAL
                    ));
                }
                
                // Verify track BE has correct material
                BlockEntity be = world.getBlockEntity(pos);
                if (be instanceof TrackBlockEntity trackBE) {
                    for (Connection conn : trackBE.getConnections().values()) {
                        if (conn.material.id().contains("narrow")) {
                            errors.add(new ValidationError(
                                "Track BE at " + pos + " still has narrow material: " + 
                                conn.material.id(),
                                Severity.CRITICAL
                            ));
                        }
                    }
                }
            }
        }
    }
    
    return errors;
}
```

**Check 2: No Orphaned Edges**
```java
List<ValidationError> validateGraphEdges(CompoundTag graph) {
    List<ValidationError> errors = new ArrayList<>();
    CompoundTag edges = graph.getCompound("edges");
    CompoundTag nodes = graph.getCompound("nodes");
    
    for (String edgeKey : edges.getAllKeys()) {
        CompoundTag edge = edges.getCompound(edgeKey);
        String node1 = edge.getString("node1");
        String node2 = edge.getString("node2");
        
        if (!nodes.contains(node1)) {
            errors.add(new ValidationError(
                "Edge references missing node: " + node1,
                Severity.CRITICAL
            ));
        }
        if (!nodes.contains(node2)) {
            errors.add(new ValidationError(
                "Edge references missing node: " + node2,
                Severity.CRITICAL
            ));
        }
    }
    
    return errors;
}
```

---

### 2.2 TrainConsistencyChecker

**Check 1: Bogey Type Consistency**
```java
List<ValidationError> validateTrainBogeys(CompoundTag tracksDat, World world) {
    List<ValidationError> errors = new ArrayList<>();
    ListTag trains = tracksDat.getCompound("data").getList("Trains", TAG_COMPOUND);
    
    for (CompoundTag train : trains) {
        UUID trainId = new UUID(train.getIntArray("Id"));
        ListTag carriages = train.getList("Carriages", TAG_COMPOUND);
        
        for (int i = 0; i < carriages.size(); i++) {
            CompoundTag carriage = carriages.getCompound(i);
            
            // Check FirstBogey
            ValidationError error1 = validateBogeyType(
                carriage.getCompound("FirstBogey"), 
                trainId, i, "FirstBogey"
            );
            if (error1 != null) errors.add(error1);
            
            // Check SecondBogey
            ValidationError error2 = validateBogeyType(
                carriage.getCompound("SecondBogey"),
                trainId, i, "SecondBogey"
            );
            if (error2 != null) errors.add(error2);
        }
    }
    
    return errors;
}

ValidationError validateBogeyType(CompoundTag bogey, UUID trainId, int carIdx, String which) {
    String type = bogey.getString("Type");
    
    if (type.contains("narrow")) {
        return new ValidationError(
            "Train " + trainId + " carriage " + carIdx + " " + which +
            " still has narrow type: " + type,
            Severity.CRITICAL
        );
    }
    
    String style = bogey.getCompound("BogeyData").getString("BogeyStyle");
    if (style.contains("narrow")) {
        return new ValidationError(
            "Train " + trainId + " carriage " + carIdx + " " + which +
            " still has narrow style: " + style,
            Severity.CRITICAL
        );
    }
    
    return null;
}
```

**Check 2: Bogey Points Valid**
```java
List<ValidationError> validateBogeyPoints(CompoundTag bogey, UUID trainId) {
    List<ValidationError> errors = new ArrayList<>();
    ListTag points = bogey.getList("Points", TAG_COMPOUND);
    
    for (CompoundTag point : points) {
        ListTag nodes = point.getList("Nodes", TAG_COMPOUND);
        if (nodes.size() != 2) {
            errors.add(new ValidationError(
                "Train " + trainId + " bogey has invalid point (expected 2 nodes, got " + 
                nodes.size() + ")",
                Severity.WARNING
            ));
        }
    }
    
    return errors;
}
```

---

### 2.3 ContraptionValidator

**Check: Palette Consistency**
```java
List<ValidationError> validateContraptionPalettes(CompoundTag tracksDat) {
    List<ValidationError> errors = new ArrayList<>();
    ListTag trains = tracksDat.getCompound("data").getList("Trains", TAG_COMPOUND);
    
    for (CompoundTag train : trains) {
        UUID trainId = new UUID(train.getIntArray("Id"));
        ListTag carriages = train.getList("Carriages", TAG_COMPOUND);
        
        for (int i = 0; i < carriages.size(); i++) {
            CompoundTag contraption = carriages.getCompound(i)
                                                .getCompound("Entity")
                                                .getCompound("Contraption");
            
            ListTag palette = contraption.getCompound("Blocks")
                                        .getList("Palette", TAG_COMPOUND);
            
            for (int p = 0; p < palette.size(); p++) {
                String name = palette.getCompound(p).getString("Name");
                
                if (name.contains("narrow")) {
                    errors.add(new ValidationError(
                        "Train " + trainId + " carriage " + i + 
                        " palette[" + p + "] still has narrow block: " + name,
                        Severity.CRITICAL
                    ));
                }
            }
        }
    }
    
    return errors;
}
```

---

### 2.4 InventoryValidator

**Check: No Narrow Items Remain**
```java
List<ValidationError> validateInventories(Path worldDir) {
    List<ValidationError> errors = new ArrayList<>();
    
    // Check playerdata
    Path playerDir = worldDir.resolve("playerdata");
    if (Files.exists(playerDir)) {
        Files.list(playerDir)
             .filter(p -> p.toString().endsWith(".dat"))
             .forEach(playerDat -> {
                 errors.addAll(validatePlayerInventory(playerDat));
             });
    }
    
    // Check level.dat (single player)
    Path levelDat = worldDir.resolve("level.dat");
    errors.addAll(validateLevelInventory(levelDat));
    
    return errors;
}

List<ValidationError> validatePlayerInventory(Path playerDat) {
    List<ValidationError> errors = new ArrayList<>();
    CompoundTag player = NBTUtil.read(playerDat);
    ListTag inventory = player.getList("Inventory", TAG_COMPOUND);
    
    for (CompoundTag item : inventory) {
        String id = item.getString("id");
        if (id.contains("narrow")) {
            errors.add(new ValidationError(
                "Player inventory contains narrow item: " + id,
                Severity.CRITICAL
            ));
        }
    }
    
    return errors;
}
```

---

## 3. Gameplay Validation

**Purpose:** Flag issues requiring manual review (non-blocking)

---

### 3.1 CurveWarningReporter

**Detect Tight Curves**
```java
class CurveWarning {
    BlockPos location;
    String dimension;
    double estimatedRadius;
    double minSafeRadius = 2.5;  // Standard gauge minimum
    String risk;
}

List<CurveWarning> detectTightCurves(World world, List<BlockPos> trackPositions) {
    List<CurveWarning> warnings = new ArrayList<>();
    
    for (BlockPos pos : trackPositions) {
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof TrackBlockEntity track)) continue;
        
        // Analyze curve segments
        for (BezierConnection curve : track.getConnections().values()) {
            if (curve == null) continue;
            
            double radius = estimateCurveRadius(curve);
            if (radius < 2.5 && radius > 0) {
                warnings.add(new CurveWarning(
                    pos,
                    world.dimension().location().toString(),
                    radius,
                    2.5,
                    "Train derailment risk at high speed. " +
                    "Narrow gauge had ~" + (radius * 0.7) + " block radius, " +
                    "standard gauge needs ~" + 2.5 + " blocks."
                ));
            }
        }
    }
    
    return warnings;
}

double estimateCurveRadius(BezierConnection curve) {
    // Approximate radius from Bézier control points
    Vec3 start = curve.getPosition(0);
    Vec3 mid = curve.getPosition(0.5);
    Vec3 end = curve.getPosition(1);
    
    // Circle through 3 points
    double a = start.distanceTo(mid);
    double b = mid.distanceTo(end);
    double c = end.distanceTo(start);
    
    double s = (a + b + c) / 2;
    double area = Math.sqrt(s * (s - a) * (s - b) * (s - c));
    
    if (area < 0.01) return -1;  // Straight track
    
    return (a * b * c) / (4 * area);
}
```

**Generate Report**
```java
void writeWarningReport(List<CurveWarning> warnings, Path outputFile) {
    StringBuilder report = new StringBuilder();
    report.append("GAMEPLAY_WARNING: Tight Curves Detected\n");
    report.append("=====================================\n\n");
    report.append("After conversion, these tracks may derail trains at high speed.\n");
    report.append("Review each location and consider rebuilding with wider curves.\n\n");
    
    for (int i = 0; i < warnings.size(); i++) {
        CurveWarning w = warnings.get(i);
        report.append(String.format(
            "%d. Location: X=%d, Y=%d, Z=%d (Dimension: %s)\n" +
            "   Current radius: %.2f blocks\n" +
            "   Minimum safe radius: %.2f blocks\n" +
            "   Risk: %s\n\n",
            i + 1, w.location.getX(), w.location.getY(), w.location.getZ(),
            w.dimension, w.estimatedRadius, w.minSafeRadius, w.risk
        ));
    }
    
    Files.writeString(outputFile, report.toString());
}
```

**Example Output:**
```
GAMEPLAY_WARNING: Tight Curves Detected
=====================================

After conversion, these tracks may derail trains at high speed.
Review each location and consider rebuilding with wider curves.

1. Location: X=640, Y=156, Z=-6971 (Dimension: minecraft:overworld)
   Current radius: 1.82 blocks
   Minimum safe radius: 2.50 blocks
   Risk: Train derailment risk at high speed. Narrow gauge had ~1.3 block radius, standard gauge needs ~2.5 blocks.

2. Location: X=320, Y=198, Z=-2128 (Dimension: minecraft:overworld)
   Current radius: 2.15 blocks
   Minimum safe radius: 2.50 blocks
   Risk: Train derailment risk at high speed. Narrow gauge had ~1.5 block radius, standard gauge needs ~2.5 blocks.
```

---

### 3.2 SpacingValidator (Future Enhancement)

**Check Train Clearances (ponytail: not implemented, add when derail reports come in)**
```java
// Future: Check if converted bogeys fit under bridges, through tunnels
// Current: Narrow/standard have same collision box → skip for v1.0
```

---

## 4. Validation Summary Report

**Generate Final Report**
```java
class ValidationReport {
    int criticalErrors;
    int warnings;
    int gameplayWarnings;
    List<ValidationError> errors;
    List<CurveWarning> curveWarnings;
    boolean passed;
}

ValidationReport generateReport(
    List<ValidationError> graphErrors,
    List<ValidationError> trainErrors,
    List<ValidationError> inventoryErrors,
    List<CurveWarning> curveWarnings
) {
    ValidationReport report = new ValidationReport();
    
    report.errors = new ArrayList<>();
    report.errors.addAll(graphErrors);
    report.errors.addAll(trainErrors);
    report.errors.addAll(inventoryErrors);
    
    report.criticalErrors = (int) report.errors.stream()
                                                .filter(e -> e.severity == Severity.CRITICAL)
                                                .count();
    report.warnings = report.errors.size() - report.criticalErrors;
    report.curveWarnings = curveWarnings;
    report.gameplayWarnings = curveWarnings.size();
    
    report.passed = report.criticalErrors == 0;
    
    return report;
}
```

**Console Output:**
```
[Stage 6] Validation results:
  ✓ Track graph integrity: PASS (2368 edges verified)
  ✓ Train bogey consistency: PASS (6 bogeys verified)
  ✓ Contraption palettes: PASS (3 contraptions verified)
  ✓ Inventory items: PASS (0 narrow items found)

GAMEPLAY_WARNING: 2 tight curves require manual review
  - X=640, Y=156, Z=-6971 (overworld)
  - X=320, Y=198, Z=-2128 (overworld)
  
See: conversion_warnings.txt

Conversion SUCCESSFUL with warnings.
```

---

## 5. Rollback Triggers

**Critical Errors (Auto-Rollback):**
- Track graph node references non-existent block
- Train bogey type still contains "narrow"
- Contraption palette has narrow block IDs
- Inventory has narrow item IDs

**Warnings (No Rollback):**
- Tight curves detected
- Bogey point geometry suboptimal
- Unusual track configurations

---

## 6. Test Cases for Validators

```java
@Test
void testTrackGraphIntegrity() {
    // Setup: graph with one valid node, one orphaned
    ValidationReport report = validator.validateTrackGraph(graphNBT, world);
    assertEquals(1, report.criticalErrors);
    assertTrue(report.errors.get(0).message.contains("non-track block"));
}

@Test
void testNarrowBogeyDetection() {
    CompoundTag train = loadFixture("train_unconverted.nbt");
    ValidationReport report = validator.validateTrainBogeys(train, world);
    assertEquals(2, report.criticalErrors);  // 2 bogeys still narrow
}

@Test
void testCurveWarningGeneration() {
    List<BlockPos> tightCurve = List.of(/* curve positions */);
    List<CurveWarning> warnings = reporter.detectTightCurves(world, tightCurve);
    assertEquals(1, warnings.size());
    assertTrue(warnings.get(0).estimatedRadius < 2.5);
}
```
