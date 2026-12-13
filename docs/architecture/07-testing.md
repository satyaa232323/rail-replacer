# Testing Strategy

**18 Test Cases Covering Pipeline, NBT, and Edge Cases**

---

## 1. Unit Tests (Module-Level)

---

### Test Group 1: WorldValidator

**Test 1.1: Valid World Detection**
```java
@Test
void testValidWorldStructure() {
    Path testWorld = createTestWorld("valid_world");
    WorldValidator validator = new WorldValidator();
    
    assertTrue(validator.validate(testWorld));
}
```

**Test 1.2: Missing level.dat**
```java
@Test
void testMissingLevelDat() {
    Path testWorld = createTestWorld("no_level");
    Files.delete(testWorld.resolve("level.dat"));
    
    assertThrows(ValidationException.class, 
                 () -> validator.validate(testWorld));
}
```

**Test 1.3: Session Lock Detection**
```java
@Test
void testSessionLockBlocks() {
    Path testWorld = createTestWorld("locked");
    Files.createFile(testWorld.resolve("session.lock"));
    
    ValidationException ex = assertThrows(ValidationException.class,
                                          () -> validator.validate(testWorld));
    assertTrue(ex.getMessage().contains("locked"));
}
```

---

### Test Group 2: ConversionRegistry

**Test 2.1: Material Mapping**
```java
@Test
void testNarrowToStandardMapping() {
    MaterialMap map = new MaterialMap();
    
    assertEquals("railways:oak", map.toStandard("railways:oak_narrow"));
    assertEquals("railways:spruce", map.toStandard("railways:spruce_narrow"));
    assertNull(map.toStandard("railways:oak"));  // Already standard
}
```

**Test 2.2: Bogey Block Mapping**
```java
@Test
void testBogeyBlockMapping() {
    BogeyMap map = new BogeyMap();
    
    assertEquals("create:small_bogey", map.toStandard("railways:narrow_small_bogey"));
    assertEquals("create:small_bogey", map.toStandard("railways:narrow_scotch_bogey"));
    assertEquals("create:large_bogey", map.toStandard("railways:narrow_double_scotch_bogey"));
}
```

---

### Test Group 3: NBTProcessor

**Test 3.1: Track BE Material Conversion**
```java
@Test
void testTrackBEConversion() {
    CompoundTag trackBE = loadFixture("track_be_oak_narrow.nbt");
    TrackBEHandler handler = new TrackBEHandler(new MaterialMap());
    
    handler.process(trackBE);
    
    ListTag connections = trackBE.getList("Connections", TAG_COMPOUND);
    assertEquals("railways:oak", connections.getCompound(0).getString("Material"));
}
```

**Test 3.2: Bogey BE Preservation**
```java
@Test
void testBogeyBEPreservation() {
    CompoundTag bogeyBE = loadFixture("bogey_be_narrow.nbt");
    BogeyBEHandler handler = new BogeyBEHandler(new BogeyStyleMap());
    
    handler.process(bogeyBE);
    
    // BE ID unchanged
    assertEquals("railways:bogey", bogeyBE.getString("id"));
    
    // Style converted
    assertEquals("create:standard", 
                 bogeyBE.getCompound("BogeyData").getString("BogeyStyle"));
    
    // Other fields preserved
    assertTrue(bogeyBE.contains("TargetTrack"));
    assertTrue(bogeyBE.contains("Ortho"));
}
```

**Test 3.3: Buffer BE Wood Variant Preservation**
```java
@Test
void testBufferBEMaterialPreservation() {
    CompoundTag bufferBE = loadFixture("buffer_be_spruce.nbt");
    BufferBEHandler handler = new BufferBEHandler();
    
    handler.process(bufferBE);
    
    // Material (decorative wood) unchanged
    assertEquals("minecraft:spruce_planks", 
                 bufferBE.getCompound("Material").getString("Name"));
    
    // BE ID unchanged
    assertEquals("railways:track_buffer_wood_variant", bufferBE.getString("id"));
}
```

**Test 3.4: Train NBT Bogey Type Update**
```java
@Test
void testTrainBogeyTypeConversion() {
    CompoundTag train = loadFixture("train_narrow_bogeys.nbt");
    TrainNBTHandler handler = new TrainNBTHandler(new BogeyMap(), new BogeyStyleMap());
    
    handler.process(train);
    
    CompoundTag carriage = train.getList("Carriages", TAG_COMPOUND).getCompound(0);
    assertEquals("create:large_bogey", 
                 carriage.getCompound("FirstBogey").getString("Type"));
    assertEquals("create:large_bogey",
                 carriage.getCompound("SecondBogey").getString("Type"));
}
```

**Test 3.5: Contraption Palette Update**
```java
@Test
void testContraptionPaletteConversion() {
    CompoundTag contraption = loadFixture("contraption_narrow_bogey.nbt");
    ContraptionPaletteHandler handler = new ContraptionPaletteHandler(
        new BogeyMap(), new MaterialMap()
    );
    
    handler.process(contraption);
    
    ListTag palette = contraption.getCompound("Blocks")
                                  .getList("Palette", TAG_COMPOUND);
    assertEquals("create:large_bogey", palette.getCompound(0).getString("Name"));
}
```

---

### Test Group 4: Validation

**Test 4.1: Track Graph Integrity**
```java
@Test
void testTrackGraphValidation() {
    CompoundTag tracksDat = loadFixture("create_tracks_converted.dat");
    TestWorld world = createTestWorld();
    
    TrackGraphValidator validator = new TrackGraphValidator();
    List<ValidationError> errors = validator.validate(tracksDat, world);
    
    assertEquals(0, errors.size());
}
```

**Test 4.2: Narrow Material Detection**
```java
@Test
void testNarrowMaterialDetection() {
    CompoundTag tracksDat = loadFixture("create_tracks_unconverted.dat");
    TestWorld world = createTestWorld();
    
    TrackGraphValidator validator = new TrackGraphValidator();
    List<ValidationError> errors = validator.validate(tracksDat, world);
    
    assertTrue(errors.stream().anyMatch(e -> e.message.contains("narrow")));
}
```

**Test 4.3: Curve Warning Generation**
```java
@Test
void testTightCurveDetection() {
    List<BlockPos> tightCurve = List.of(
        new BlockPos(0, 64, 0),
        new BlockPos(1, 64, 1),
        new BlockPos(2, 64, 3)  // Sharp turn
    );
    
    CurveWarningReporter reporter = new CurveWarningReporter();
    List<CurveWarning> warnings = reporter.detectTightCurves(world, tightCurve);
    
    assertEquals(1, warnings.size());
    assertTrue(warnings.get(0).estimatedRadius < 2.5);
}
```

---

## 2. Integration Tests (Pipeline End-to-End)

---

### Test 5: Full Conversion Pipeline

**Test 5.1: Minimal World (1 Track, 0 Trains)**
```java
@Test
void testMinimalWorldConversion() {
    Path testWorld = createMinimalWorld();  // 1 oak narrow track
    RailConverter converter = new RailConverter();
    
    ConversionResult result = converter.convert(testWorld);
    
    assertTrue(result.success);
    assertEquals(1, result.tracksConverted);
    assertEquals(0, result.trainsConverted);
}
```

**Test 5.2: Single Train World**
```java
@Test
void testSingleTrainConversion() {
    Path testWorld = createSingleTrainWorld();  // 1 train, 2 bogeys
    RailConverter converter = new RailConverter();
    
    ConversionResult result = converter.convert(testWorld);
    
    assertTrue(result.success);
    assertEquals(1, result.trainsConverted);
    assertEquals(2, result.bogeysConverted);
    
    // Verify train NBT
    CompoundTag tracksDat = readTracksDat(testWorld);
    CompoundTag train = tracksDat.getCompound("data")
                                  .getList("Trains", TAG_COMPOUND)
                                  .getCompound(0);
    assertEquals("create:small_bogey",
                 train.getList("Carriages", TAG_COMPOUND)
                      .getCompound(0)
                      .getCompound("FirstBogey")
                      .getString("Type"));
}
```

**Test 5.3: Multi-Region World**
```java
@Test
void testMultiRegionConversion() {
    Path testWorld = createMultiRegionWorld();  // 3 regions, 500 tracks
    RailConverter converter = new RailConverter();
    
    ConversionResult result = converter.convert(testWorld);
    
    assertTrue(result.success);
    assertEquals(500, result.tracksConverted);
    assertEquals(3, result.regionsModified);
}
```

---

### Test 6: Rollback Scenarios

**Test 6.1: Rollback on NBT Corruption**
```java
@Test
void testRollbackOnCorruption() {
    Path testWorld = createTestWorld();
    Path backup = testWorld.getParent().resolve("backup");
    
    // Inject corruption mid-conversion
    RegionProcessor processor = new RegionProcessor() {
        @Override
        public void processRegion(RegionFile region) {
            if (region.getName().equals("r.0.0.mca")) {
                throw new NBTException("Simulated corruption");
            }
            super.processRegion(region);
        }
    };
    
    RailConverter converter = new RailConverter(processor);
    ConversionResult result = converter.convert(testWorld);
    
    assertFalse(result.success);
    assertTrue(result.rolledBack);
    
    // Verify world restored
    assertTrue(Files.exists(testWorld.resolve("region/r.0.0.mca")));
    assertFalse(Files.exists(testWorld.resolve("region/r.0.0.mca.tmp")));
}
```

**Test 6.2: Rollback on Validation Failure**
```java
@Test
void testRollbackOnValidationFailure() {
    Path testWorld = createTestWorld();
    
    // Mock validator to always fail
    ValidationEngine validator = mock(ValidationEngine.class);
    when(validator.validate(any())).thenReturn(ValidationReport.failed());
    
    RailConverter converter = new RailConverter(validator);
    ConversionResult result = converter.convert(testWorld);
    
    assertFalse(result.success);
    assertTrue(result.rolledBack);
}
```

---

## 3. Edge Case Tests

---

### Test 7: Mixed Narrow/Standard Content

**Test 7.1: Mixed Train (1 Narrow Bogey, 1 Standard)**
```java
@Test
void testMixedTrain() {
    CompoundTag train = createMixedTrain(
        "railways:narrow_small_bogey",
        "create:large_bogey"
    );
    
    TrainNBTHandler handler = new TrainNBTHandler(new BogeyMap(), new BogeyStyleMap());
    handler.process(train);
    
    ListTag carriages = train.getList("Carriages", TAG_COMPOUND);
    assertEquals("create:small_bogey",  // Narrow converted
                 carriages.getCompound(0).getCompound("FirstBogey").getString("Type"));
    assertEquals("create:large_bogey",  // Standard preserved
                 carriages.getCompound(0).getCompound("SecondBogey").getString("Type"));
}
```

**Test 7.2: Track with Multiple Materials**
```java
@Test
void testMultiMaterialTrackBE() {
    CompoundTag trackBE = createTrackBE(
        List.of("railways:oak_narrow", "railways:spruce", "railways:birch_narrow")
    );
    
    TrackBEHandler handler = new TrackBEHandler(new MaterialMap());
    handler.process(trackBE);
    
    ListTag connections = trackBE.getList("Connections", TAG_COMPOUND);
    assertEquals("railways:oak", connections.getCompound(0).getString("Material"));
    assertEquals("railways:spruce", connections.getCompound(1).getString("Material"));
    assertEquals("railways:birch", connections.getCompound(2).getString("Material"));
}
```

---

### Test 8: Empty/Null Cases

**Test 8.1: Train with No Contraption**
```java
@Test
void testTrainWithoutContraption() {
    CompoundTag train = createTrain();
    train.getList("Carriages", TAG_COMPOUND)
         .getCompound(0)
         .getCompound("Entity")
         .remove("Contraption");
    
    TrainNBTHandler handler = new TrainNBTHandler(new BogeyMap(), new BogeyStyleMap());
    
    assertDoesNotThrow(() -> handler.process(train));
}
```

**Test 8.2: Track BE with Empty Connections**
```java
@Test
void testTrackBEEmptyConnections() {
    CompoundTag trackBE = createTrackBE(List.of());  // No connections
    
    TrackBEHandler handler = new TrackBEHandler(new MaterialMap());
    
    assertDoesNotThrow(() -> handler.process(trackBE));
}
```

**Test 8.3: World with No Narrow Content**
```java
@Test
void testWorldWithNoNarrowContent() {
    Path testWorld = createStandardGaugeWorld();  // All standard tracks
    
    RailConverter converter = new RailConverter();
    ConversionResult result = converter.convert(testWorld);
    
    assertTrue(result.success);
    assertEquals(0, result.tracksConverted);
    assertEquals(0, result.bogeysConverted);
}
```

---

### Test 9: Inventory Items

**Test 9.1: Player Inventory Conversion**
```java
@Test
void testPlayerInventoryConversion() {
    CompoundTag player = loadFixture("player_narrow_items.dat");
    InventoryHelper helper = new InventoryHelper(new MaterialMap(), new BogeyMap());
    
    helper.process(player);
    
    ListTag inventory = player.getList("Inventory", TAG_COMPOUND);
    for (CompoundTag item : inventory) {
        assertFalse(item.getString("id").contains("narrow"));
    }
}
```

**Test 9.2: Entity Inventory (Minecart)**
```java
@Test
void testEntityInventoryConversion() {
    CompoundTag minecart = createMinecartEntity(
        List.of("railways:track_oak_narrow", "minecraft:iron_ingot")
    );
    
    InventoryHelper helper = new InventoryHelper(new MaterialMap(), new BogeyMap());
    helper.process(minecart);
    
    ListTag items = minecart.getList("Items", TAG_COMPOUND);
    assertEquals("railways:track_oak", items.getCompound(0).getString("id"));
    assertEquals("minecraft:iron_ingot", items.getCompound(1).getString("id"));
}
```

---

## 4. Performance Tests

---

### Test 10: Large World Conversion

**Test 10.1: 10,000 Tracks**
```java
@Test
void testLargeWorldPerformance() {
    Path testWorld = createLargeWorld(10_000);  // 10k narrow tracks
    
    long start = System.currentTimeMillis();
    RailConverter converter = new RailConverter();
    ConversionResult result = converter.convert(testWorld);
    long duration = System.currentTimeMillis() - start;
    
    assertTrue(result.success);
    assertEquals(10_000, result.tracksConverted);
    assertTrue(duration < 60_000);  // < 1 minute
}
```

---

## 5. Regression Tests

---

### Test 11: Real-World Sample

**Test 11.1: "Nyepur lagi 2" World**
```java
@Test
void testNyepurLagi2Conversion() {
    Path testWorld = loadSampleWorld("nyepur_lagi_2");
    RailConverter converter = new RailConverter();
    
    ConversionResult result = converter.convert(testWorld);
    
    assertTrue(result.success);
    assertEquals(2368, result.tracksConverted);  // 2336 oak + 20 spruce + 12 tieless
    assertEquals(3, result.trainsConverted);
    assertEquals(6, result.bogeysConverted);
    assertEquals(2, result.curveWarnings);
}
```

---

## 6. Test Fixtures

**Fixture Files (in `src/test/resources/`):**
```
fixtures/
├── track_be_oak_narrow.nbt         # Single track BE, oak narrow
├── bogey_be_narrow.nbt             # Bogey BE, narrow_default style
├── buffer_be_spruce.nbt            # Buffer BE, spruce wood variant
├── train_narrow_bogeys.nbt         # Train with 2 narrow bogeys
├── contraption_narrow_bogey.nbt    # Contraption with bogey in palette
├── create_tracks_converted.dat     # Post-conversion tracks file
├── create_tracks_unconverted.dat   # Pre-conversion tracks file
├── player_narrow_items.dat         # Player with narrow items
└── worlds/
    ├── minimal/                    # 1 track, 0 trains
    ├── single_train/               # 1 train, 2 bogeys
    ├── multi_region/               # 3 regions, 500 tracks
    ├── standard_gauge/             # All standard (no narrow)
    └── nyepur_lagi_2/              # Real-world sample
```

---

## 7. Test Coverage Goals

| Component | Target Coverage |
|-----------|-----------------|
| WorldValidator | 100% |
| ConversionRegistry | 100% |
| NBTProcessor handlers | 95% |
| ValidationEngine | 90% |
| Pipeline orchestration | 85% |
| **Overall** | **90%+** |

---

## 8. CI/CD Integration

**GitHub Actions Workflow:**
```yaml
name: Rail Converter Tests

on: [push, pull_request]

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      - uses: actions/setup-java@v3
        with:
          java-version: '17'
      - name: Run Unit Tests
        run: ./gradlew test
      - name: Run Integration Tests
        run: ./gradlew integrationTest
      - name: Generate Coverage Report
        run: ./gradlew jacocoTestReport
      - name: Upload Coverage
        uses: codecov/codecov-action@v3
```
