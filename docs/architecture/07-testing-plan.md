# Testing Plan — 18 Test Cases

**Version:** 1.0.0  
**Coverage:** All conversion scenarios + edge cases

---

## Overview

18 test cases organized by module/scenario:
- **Foundation (3)** — I/O, NBT, validation
- **Registry & Mapping (3)** — ID conversions
- **World Scanning (2)** — Detection, indexing
- **Conversion Logic (6)** — Tracks, bogeys, trains, items
- **Backup & Rollback (2)** — Failure recovery
- **End-to-End (2)** — Complete workflows

---

## Test Case Template

Each test specifies:
- **ID:** Unique identifier
- **Module:** Module under test
- **Type:** Unit / Integration / E2E
- **Input:** Test data/fixtures
- **Expected:** Success criteria
- **Assertions:** Specific checks

---

## Foundation Tests

### TC-01: Load Valid World

**Module:** `WorldIO`  
**Type:** Unit  
**Input:** Synthetic world with `level.dat` (DataVersion 3465), `create_tracks.dat`, 2 region files  
**Expected:** `WorldContext` loaded successfully  
**Assertions:**
- `worldContext.path()` correct
- `worldIO.listRegions()` returns 2 paths
- `worldIO.loadDat("level.dat")` parses without error

```java
@Test
public void testLoadValidWorld() {
    Path worldPath = createSyntheticWorld(3465, 2);
    WorldContext ctx = worldIO.loadWorld(worldPath);
    
    assertNotNull(ctx);
    assertEquals(worldPath, ctx.path());
    assertEquals(2, worldIO.listRegions(worldPath).size());
    
    NbtCompound levelDat = worldIO.loadDat(worldPath.resolve("level.dat"));
    assertEquals(3465, levelDat.getCompound("Data").getInt("DataVersion"));
}
```

---

### TC-02: Reject Old World Version

**Module:** `WorldValidator`  
**Type:** Unit  
**Input:** World with DataVersion 3218 (MC 1.19.4)  
**Expected:** Validation fails with version error  
**Assertions:**
- `validationResult.valid == false`
- Error message contains "DataVersion" and "3465"

```java
@Test
public void testRejectOldWorldVersion() {
    Path worldPath = createSyntheticWorld(3218, 1);
    ValidationResult result = worldValidator.validate(worldIO.loadWorld(worldPath));
    
    assertFalse(result.valid);
    assertTrue(result.errors.stream()
        .anyMatch(err -> err.contains("DataVersion") && err.contains("3465")));
}
```

---

### TC-03: Parse Complex NBT Structure

**Module:** `NBTProcessor`  
**Type:** Unit  
**Input:** NBT with nested compounds, lists, arrays (sample train NBT)  
**Expected:** Correct path traversal and type conversion  
**Assertions:**
- `nbtProcessor.get(nbt, "Carriages[0].FirstBogey.Type")` returns string
- `nbtProcessor.set()` modifies correct nested value
- Serialization round-trip produces identical data

```java
@Test
public void testParseComplexNBT() {
    byte[] trainNbt = loadFixture("sample_train.nbt");
    NbtCompound nbt = nbtProcessor.parseCompound(trainNbt);
    
    String bogeyType = nbtProcessor.get(nbt, "Carriages[0].FirstBogey.Type");
    assertEquals("railways:narrow_small_bogey", bogeyType);
    
    nbtProcessor.set(nbt, "Carriages[0].FirstBogey.Type", "create:small_bogey");
    assertEquals("create:small_bogey", 
        nbtProcessor.get(nbt, "Carriages[0].FirstBogey.Type"));
    
    byte[] serialized = nbtProcessor.serialize(nbt);
    assertArrayEquals(trainNbt, serialized); // After restore original value
}
```

---

## Registry & Mapping Tests

### TC-04: Convert All Material IDs

**Module:** `ConversionRegistry`  
**Type:** Unit  
**Input:** All 16 narrow material IDs from `03-conversion-rules.md`  
**Expected:** Correct standard IDs returned  
**Assertions:**
- `registry.convertMaterial("railways:oak_narrow")` → `"railways:oak"`
- `registry.convertMaterial("railways:create_andesite_narrow")` → `"create:andesite"`
- Unknown ID throws exception

```java
@Test
public void testConvertAllMaterialIDs() {
    // Vanilla woods
    assertEquals("railways:oak", registry.convertMaterial("railways:oak_narrow"));
    assertEquals("railways:spruce", registry.convertMaterial("railways:spruce_narrow"));
    
    // Cross-mod
    assertEquals("create:andesite", registry.convertMaterial("railways:create_andesite_narrow"));
    
    // Special materials
    assertEquals("railways:tieless", registry.convertMaterial("railways:tieless_narrow"));
    
    // Unknown ID
    assertThrows(IllegalArgumentException.class, 
        () -> registry.convertMaterial("railways:unknown_narrow"));
}
```

---

### TC-05: Convert Bogey Blocks & Styles

**Module:** `ConversionRegistry`  
**Type:** Unit  
**Input:** 3 narrow bogey blocks + 2 styles  
**Expected:** Correct mappings per `03-conversion-rules.md` §3-4  
**Assertions:**
- `narrow_small_bogey` → `create:small_bogey`
- `narrow_scotch_bogey` → `create:large_bogey`
- `narrow_double_scotch_bogey` → `create:large_bogey`
- Both styles → `create:standard`

```java
@Test
public void testConvertBogeyBlocksAndStyles() {
    // Block IDs
    assertEquals("create:small_bogey", 
        registry.convertBlock("railways:narrow_small_bogey"));
    assertEquals("create:large_bogey", 
        registry.convertBlock("railways:narrow_scotch_bogey"));
    assertEquals("create:large_bogey", 
        registry.convertBlock("railways:narrow_double_scotch_bogey"));
    
    // Styles
    assertEquals("create:standard", 
        registry.convertBogeyStyle("railways:narrow_default"));
    assertEquals("create:standard", 
        registry.convertBogeyStyle("railways:narrow_double_scotch"));
}
```

---

### TC-06: Validate Narrow ID Detection

**Module:** `ConversionRegistry`  
**Type:** Unit  
**Input:** Mix of narrow & standard IDs  
**Expected:** Correct classification  
**Assertions:**
- `isNarrowBlock("railways:track_oak_narrow")` → true
- `isNarrowBlock("railways:track_oak")` → false
- `isNarrowMaterial("create:andesite")` → false

```java
@Test
public void testValidateNarrowIDDetection() {
    assertTrue(registry.isNarrowBlock("railways:track_oak_narrow"));
    assertTrue(registry.isNarrowBlock("railways:buffer_narrow"));
    assertFalse(registry.isNarrowBlock("railways:track_oak"));
    assertFalse(registry.isNarrowBlock("create:track"));
    
    assertTrue(registry.isNarrowMaterial("railways:oak_narrow"));
    assertFalse(registry.isNarrowMaterial("railways:oak"));
    assertFalse(registry.isNarrowMaterial("create:andesite"));
}
```

---

## World Scanning Tests

### TC-07: Scan World with Narrow Entities

**Module:** `WorldScanner`  
**Type:** Integration (`WorldIO` + `NBTProcessor` + `ConversionRegistry`)  
**Input:** Synthetic world with 5 oak_narrow blocks, 1 buffer, 1 train  
**Expected:** Complete scan result  
**Assertions:**
- `scanResult.narrowBlocks["railways:track_oak_narrow"].size() == 5`
- `scanResult.narrowBlocks["railways:buffer_narrow"].size() == 1`
- `scanResult.trainsWithNarrowBogeys.size() == 1`

```java
@Test
public void testScanWorldWithNarrowEntities() {
    Path worldPath = createWorldWithNarrowEntities(
        5, // oak_narrow tracks
        1, // buffer_narrow
        1  // train with narrow bogeys
    );
    
    WorldContext world = worldIO.loadWorld(worldPath);
    ScanResult result = worldScanner.scan(world);
    
    assertEquals(5, result.narrowBlocks.get("railways:track_oak_narrow").size());
    assertEquals(1, result.narrowBlocks.get("railways:buffer_narrow").size());
    assertEquals(1, result.trainsWithNarrowBogeys.size());
    
    assertTrue(result.narrowMaterialCounts.containsKey("railways:oak_narrow"));
}
```

---

### TC-08: Scan Empty World

**Module:** `WorldScanner`  
**Type:** Integration  
**Input:** World with no narrow-gauge entities  
**Expected:** Empty scan result + warning  
**Assertions:**
- `scanResult.narrowBlocks.isEmpty()`
- `scanResult.warnings` contains "No narrow-gauge entities found"

```java
@Test
public void testScanEmptyWorld() {
    Path worldPath = createEmptyWorld(3465);
    WorldContext world = worldIO.loadWorld(worldPath);
    ScanResult result = worldScanner.scan(world);
    
    assertTrue(result.narrowBlocks.isEmpty());
    assertTrue(result.narrowMaterialCounts.isEmpty());
    assertTrue(result.trainsWithNarrowBogeys.isEmpty());
    assertTrue(result.warnings.stream()
        .anyMatch(w -> w.contains("No narrow-gauge entities")));
}
```

---

## Conversion Logic Tests

### TC-09: Convert Track Block Palette

**Module:** `RegionProcessor`  
**Type:** Unit  
**Input:** Chunk palette with 3 narrow track blocks  
**Expected:** Palette updated, blockstate properties preserved  
**Assertions:**
- `palette[0].Name` changed from `track_oak_narrow` to `track_oak`
- `palette[0].Properties["shape"]` unchanged
- Palette indices in `block_states.data` unchanged

```java
@Test
public void testConvertTrackBlockPalette() {
    NbtCompound chunk = createChunkWithPalette(
        blockState("railways:track_oak_narrow", Map.of("shape", "north_south")),
        blockState("railways:track_spruce_narrow", Map.of("shape", "ascending_east"))
    );
    
    RegionFile region = new RegionFile(List.of(chunk));
    RegionFile converted = regionProcessor.convert(region);
    
    NbtList palette = converted.getChunk(0).getCompound("sections[0]")
        .getCompound("block_states").getList("palette");
    
    assertEquals("railways:track_oak", palette.getCompound(0).getString("Name"));
    assertEquals("north_south", 
        palette.getCompound(0).getCompound("Properties").getString("shape"));
    
    assertEquals("railways:track_spruce", palette.getCompound(1).getString("Name"));
}
```

---

### TC-10: Convert Track BlockEntity Materials

**Module:** `RegionProcessor`  
**Type:** Unit  
**Input:** Track BE with 2 connections (oak_narrow, spruce_narrow)  
**Expected:** Material strings replaced, geometry preserved  
**Assertions:**
- `Connections[0].Material` changed to `railways:oak`
- `Connections[0].Axes` unchanged
- `ShiftDown`, `Girder` flags preserved

```java
@Test
public void testConvertTrackBlockEntityMaterials() {
    NbtCompound trackBE = createTrackBE(
        connection("railways:oak_narrow", new double[]{1,0,0}),
        connection("railways:spruce_narrow", new double[]{0,1,0})
    );
    trackBE.putBoolean("ShiftDown", true);
    
    regionProcessor.convertBlockEntity(trackBE);
    
    NbtList conns = trackBE.getList("Connections");
    assertEquals("railways:oak", conns.getCompound(0).getString("Material"));
    assertEquals("railways:spruce", conns.getCompound(1).getString("Material"));
    
    // Geometry preserved
    assertArrayEquals(new double[]{1,0,0}, 
        conns.getCompound(0).getDoubleArray("Axes"));
    assertTrue(trackBE.getBoolean("ShiftDown"));
}
```

---

### TC-11: Convert Buffer Block & Blockstate

**Module:** `RegionProcessor`  
**Type:** Unit  
**Input:** Buffer block with `style="mono"`  
**Expected:** Block ID and style changed, facing/waterlogged preserved  
**Assertions:**
- `Name` changed to `railways:buffer`
- `Properties["style"]` changed to `"standard"`
- `Properties["facing"]` unchanged

```java
@Test
public void testConvertBufferBlockAndBlockstate() {
    NbtCompound blockState = blockState("railways:buffer_narrow", Map.of(
        "style", "mono",
        "facing", "north",
        "waterlogged", "false"
    ));
    
    regionProcessor.convertBlockState(blockState);
    
    assertEquals("railways:buffer", blockState.getString("Name"));
    NbtCompound props = blockState.getCompound("Properties");
    assertEquals("standard", props.getString("style"));
    assertEquals("north", props.getString("facing"));
    assertEquals("false", props.getString("waterlogged"));
}
```

---

### TC-12: Convert Bogey BlockEntity ID & Style

**Module:** `BogeyProcessor`  
**Type:** Unit  
**Input:** Bogey BE with `id: railways:bogey`, style `narrow_default`  
**Expected:** ID and style changed  
**Assertions:**
- `id` changed to `create:bogey`
- `BogeyData.BogeyStyle` changed to `create:standard`

```java
@Test
public void testConvertBogeyBlockEntityIDAndStyle() {
    NbtCompound bogeyBE = new NbtCompound();
    bogeyBE.putString("id", "railways:bogey");
    NbtCompound bogeyData = new NbtCompound();
    bogeyData.putString("BogeyStyle", "railways:narrow_default");
    bogeyBE.put("BogeyData", bogeyData);
    
    bogeyProcessor.convertBlockEntity(bogeyBE);
    
    assertEquals("create:bogey", bogeyBE.getString("id"));
    assertEquals("create:standard", 
        bogeyBE.getCompound("BogeyData").getString("BogeyStyle"));
}
```

---

### TC-13: Convert Train Bogeys

**Module:** `TrainProcessor`  
**Type:** Unit  
**Input:** Train with 2 carriages, narrow bogeys  
**Expected:** Bogey types and styles converted  
**Assertions:**
- `Carriages[0].FirstBogey.Type` → `create:small_bogey`
- `Carriages[0].FirstBogey.BogeyData.BogeyStyle` → `create:standard`
- `Carriages[1].SecondBogey.Type` → `create:large_bogey`

```java
@Test
public void testConvertTrainBogeys() {
    NbtCompound train = createTrain(
        carriage(
            bogey("railways:narrow_small_bogey", "railways:narrow_default"),
            bogey("railways:narrow_scotch_bogey", "railways:narrow_default")
        ),
        carriage(
            bogey("railways:narrow_double_scotch_bogey", "railways:narrow_double_scotch"),
            bogey("railways:narrow_double_scotch_bogey", "railways:narrow_double_scotch")
        )
    );
    
    trainProcessor.convertTrain(train);
    
    NbtList carriages = train.getList("Carriages");
    assertEquals("create:small_bogey", 
        carriages.getCompound(0).getCompound("FirstBogey").getString("Type"));
    assertEquals("create:standard", 
        carriages.getCompound(0).getCompound("FirstBogey")
            .getCompound("BogeyData").getString("BogeyStyle"));
    
    assertEquals("create:large_bogey", 
        carriages.getCompound(1).getCompound("SecondBogey").getString("Type"));
}
```

---

### TC-14: Convert Items in Containers

**Module:** `RegionProcessor` (InventoryHelper)  
**Type:** Unit  
**Input:** Chest BE with narrow track items  
**Expected:** Item IDs converted, counts/slots preserved  
**Assertions:**
- `Items[0].id` changed to `railways:track_oak`
- `Items[0].Count` unchanged
- `Items[0].Slot` unchanged

```java
@Test
public void testConvertItemsInContainers() {
    NbtCompound chestBE = createContainerBE("minecraft:chest", 
        item(0, "railways:track_oak_narrow", 16),
        item(1, "railways:narrow_small_bogey", 1)
    );
    
    regionProcessor.convertBlockEntity(chestBE);
    
    NbtList items = chestBE.getList("Items");
    assertEquals("railways:track_oak", items.getCompound(0).getString("id"));
    assertEquals(16, items.getCompound(0).getByte("Count"));
    
    assertEquals("create:small_bogey", items.getCompound(1).getString("id"));
    assertEquals(1, items.getCompound(1).getByte("Count"));
}
```

---

## Backup & Rollback Tests

### TC-15: Atomic Write with Backup

**Module:** `BackupManager`  
**Type:** Unit  
**Input:** File with original content  
**Expected:** Backup created, file updated atomically  
**Assertions:**
- `.backup` file exists with original content
- Target file has new content
- Backup size matches original

```java
@Test
public void testAtomicWriteWithBackup() throws IOException {
    Path testFile = createTempFile("test.dat", "original content");
    
    backupManager.backupFile(testFile);
    backupManager.atomicWrite(testFile, "modified content".getBytes());
    
    Path backupFile = testFile.resolveSibling(testFile.getFileName() + ".backup");
    assertTrue(Files.exists(backupFile));
    assertEquals("original content", Files.readString(backupFile));
    assertEquals("modified content", Files.readString(testFile));
}
```

---

### TC-16: Rollback on Conversion Failure

**Module:** `ConversionExecutor` + `BackupManager`  
**Type:** Integration  
**Input:** World with 5 files, inject failure on file 3  
**Expected:** Files 1-2 rolled back, files 4-5 untouched  
**Assertions:**
- Files 1-2 contain original content
- Files 3-5 unchanged (failure before write)
- Backups exist for files 1-2

```java
@Test
public void testRollbackOnConversionFailure() {
    Path worldPath = createWorldWithFiles(5);
    ConversionPlan plan = createPlan(worldPath);
    
    // Inject failure on file 3
    ConversionExecutor executor = new ConversionExecutor(backupManager) {
        @Override
        protected void convertFile(Path file, int index) throws ConversionException {
            super.convertFile(file, index);
            if (index == 2) { // 0-indexed
                throw new ConversionException("Injected failure");
            }
        }
    };
    
    ExecutionResult result = executor.execute(plan);
    
    assertFalse(result.success);
    
    // Files 1-2 rolled back
    for (int i = 0; i < 2; i++) {
        Path file = worldPath.resolve("file" + i + ".dat");
        assertEquals("original" + i, Files.readString(file));
    }
}
```

---

## End-to-End Tests

### TC-17: Complete World Conversion

**Module:** Full pipeline  
**Type:** E2E  
**Input:** Synthetic world with oak_narrow tracks (10 blocks), spruce_narrow (5 blocks), 1 train  
**Expected:** All narrow entities converted, validation passes  
**Assertions:**
- Post-conversion scan finds 0 narrow blocks
- Train has `create:small_bogey` and `create:standard` style
- Rail graph has 15 edges with standard materials
- No `.backup` files remain after cleanup

```java
@Test
public void testCompleteWorldConversion() {
    Path worldPath = createCompleteTestWorld(
        10, // oak_narrow blocks
        5,  // spruce_narrow blocks
        1   // train with narrow bogeys
    );
    
    // Full pipeline
    WorldContext world = worldIO.loadWorld(worldPath);
    ValidationResult preCheck = worldValidator.validate(world);
    assertTrue(preCheck.valid);
    
    ScanResult scan = worldScanner.scan(world);
    assertEquals(15, scan.narrowBlocks.values().stream().mapToInt(List::size).sum());
    
    ConversionPlan plan = conversionPlanner.buildPlan(scan, ConversionScope.all());
    ExecutionResult result = conversionExecutor.execute(plan);
    assertTrue(result.success);
    
    ValidationReport postCheck = validationEngine.validate(world);
    assertTrue(postCheck.passed);
    
    // Post-conversion scan
    ScanResult postScan = worldScanner.scan(world);
    assertTrue(postScan.narrowBlocks.isEmpty());
    
    // Check train
    NbtCompound tracksDat = worldIO.loadDat(worldPath.resolve("data/create_tracks.dat"));
    NbtCompound train = tracksDat.getCompound("data").getList("Trains").getCompound(0);
    String bogeyType = train.getList("Carriages").getCompound(0)
        .getCompound("FirstBogey").getString("Type");
    assertEquals("create:small_bogey", bogeyType);
    
    // No backups remain
    List<Path> backups = Files.walk(worldPath)
        .filter(p -> p.toString().endsWith(".backup"))
        .collect(Collectors.toList());
    assertTrue(backups.isEmpty());
}
```

---

### TC-18: Selective Material Conversion

**Module:** Full pipeline  
**Type:** E2E  
**Input:** World with oak_narrow (10), spruce_narrow (5), train using only oak  
**Expected:** Only oak converted, spruce untouched  
**Assertions:**
- Oak blocks converted to standard
- Spruce blocks remain narrow
- Train bogeys converted (uses oak)
- Rail graph has 10 oak edges (standard), 5 spruce edges (narrow)

```java
@Test
public void testSelectiveMaterialConversion() {
    Path worldPath = createMixedWorld(
        10, // oak_narrow
        5,  // spruce_narrow (separate graph)
        trainUsingMaterials("railways:oak_narrow")
    );
    
    WorldContext world = worldIO.loadWorld(worldPath);
    ScanResult scan = worldScanner.scan(world);
    
    // Convert only oak
    ConversionScope scope = ConversionScope.materials("railways:oak_narrow");
    ConversionPlan plan = conversionPlanner.buildPlan(scan, scope);
    ExecutionResult result = conversionExecutor.execute(plan);
    assertTrue(result.success);
    
    // Post-conversion scan
    ScanResult postScan = worldScanner.scan(world);
    
    // Oak converted
    assertFalse(postScan.narrowBlocks.containsKey("railways:track_oak_narrow"));
    
    // Spruce remains
    assertEquals(5, postScan.narrowBlocks.get("railways:track_spruce_narrow").size());
    
    // Train converted (depends on oak)
    NbtCompound train = loadTrain(worldPath);
    assertEquals("create:small_bogey", 
        train.getList("Carriages").getCompound(0)
            .getCompound("FirstBogey").getString("Type"));
}
```

---

## Test Fixtures & Helpers

### Synthetic World Generator

```java
public class TestWorldGenerator {
    public static Path createSyntheticWorld(int dataVersion, int regionCount) {
        Path worldPath = Files.createTempDirectory("test-world");
        
        // Create level.dat
        NbtCompound levelDat = new NbtCompound();
        NbtCompound data = new NbtCompound();
        data.putInt("DataVersion", dataVersion);
        levelDat.put("Data", data);
        Files.write(worldPath.resolve("level.dat"), 
            nbtProcessor.serialize(levelDat));
        
        // Create create_tracks.dat
        NbtCompound tracksDat = new NbtCompound();
        tracksDat.put("data", new NbtCompound());
        Files.createDirectories(worldPath.resolve("data"));
        Files.write(worldPath.resolve("data/create_tracks.dat"),
            nbtProcessor.serialize(tracksDat));
        
        // Create region files
        Files.createDirectories(worldPath.resolve("region"));
        for (int i = 0; i < regionCount; i++) {
            createEmptyRegion(worldPath.resolve("region/r.0." + i + ".mca"));
        }
        
        return worldPath;
    }
    
    public static NbtCompound blockState(String name, Map<String, String> props) {
        NbtCompound bs = new NbtCompound();
        bs.putString("Name", name);
        NbtCompound properties = new NbtCompound();
        props.forEach(properties::putString);
        bs.put("Properties", properties);
        return bs;
    }
}
```

---

## Coverage Target

**Goal:** 90%+ code coverage across all modules

**Priority:**
1. **Critical path:** Conversion logic, backup/rollback (100% coverage)
2. **Validation:** Pre/post checks (100% coverage)
3. **Edge cases:** Empty worlds, unknown IDs, partial failures (90% coverage)
4. **I/O operations:** File handling, NBT parsing (85% coverage)

---

## Continuous Integration

```yaml
# .github/workflows/test.yml
name: Test Suite
on: [push, pull_request]

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      - uses: actions/setup-java@v3
        with:
          java-version: '17'
      - name: Run tests
        run: ./gradlew test
      - name: Coverage report
        run: ./gradlew jacocoTestReport
      - name: Upload coverage
        uses: codecov/codecov-action@v3
```

---

## Next Steps

1. Implement synthetic world generator helpers
2. Write unit tests for each module (TC-01 through TC-14)
3. Write integration tests (TC-15, TC-16)
4. Write E2E tests (TC-17, TC-18)
5. Set up CI pipeline with coverage reporting
