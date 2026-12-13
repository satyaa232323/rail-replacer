# NBT Processor Architecture

**5 Specialized Handlers for Block Entity & Train NBT Transformation**

---

## 1. TrackBEHandler

**Purpose:** Update track block entity material references

**Input:**
```java
CompoundTag trackBE = {
  id: "create:track",
  x: 640, y: 156, z: -6971,
  Connections: [
    {
      Material: "railways:oak_narrow",  // ← Transform this
      Location: {X: 640, Y: 156, Z: -6939},
      isPrimary: true
    },
    {
      Material: "railways:oak_narrow",
      Location: {X: 672, Y: 156, Z: -6971},
      isPrimary: false
    }
  ],
  Starts: [true, false],
  Axes: [...],
  Normals: [...],
  Positions: [...],
  ShiftDown: false,
  Girder: false,
  Primary: true
}
```

**Transform Logic:**
```java
void processTrackBE(CompoundTag be, MaterialMap mapping) {
    ListTag connections = be.getList("Connections", TAG_COMPOUND);
    for (int i = 0; i < connections.size(); i++) {
        CompoundTag conn = connections.getCompound(i);
        String material = conn.getString("Material");
        
        if (mapping.hasNarrow(material)) {
            String standard = mapping.toStandard(material);
            conn.putString("Material", standard);
        }
    }
}
```

**Output:**
```java
Connections: [
  {Material: "railways:oak", ...},      // ✓ Converted
  {Material: "railways:oak", ...}       // ✓ Converted
]
```

**Edge Cases:**
- Mixed narrow/standard connections → convert narrow only
- Empty connections list → skip (no changes)
- Invalid material ID → log warning, skip connection

---

## 2. BogeyBEHandler

**Purpose:** Preserve bogey BE structure (no BE changes, only block ID in chunk palette)

**Input:**
```java
CompoundTag bogeyBE = {
  id: "railways:bogey",  // ← NO CHANGE (BE ID stays)
  x: 640, y: 155, z: -6971,
  BogeyData: {
    BogeyStyle: "railways:narrow_default",  // ← Transform this
    UpsideDown: 0
  },
  TargetTrack: {X: 640, Y: 156, Z: -6971},
  TargetDirection: 0,
  Ortho: 0,
  PrevAxis: {X: 1.0, Y: 0.0, Z: 0.0},
  Id: [1524111602, 1841972848, -1102632886, -1510626355]
}
```

**Transform Logic:**
```java
void processBogeyBE(CompoundTag be, BogeyStyleMap mapping) {
    // BE ID "railways:bogey" stays unchanged
    
    CompoundTag bogeyData = be.getCompound("BogeyData");
    String style = bogeyData.getString("BogeyStyle");
    
    if (mapping.hasNarrow(style)) {
        String standard = mapping.toStandard(style);
        bogeyData.putString("BogeyStyle", standard);
    }
    
    // TargetTrack, Ortho, Id, etc. preserved
}
```

**Output:**
```java
{
  id: "railways:bogey",  // ✓ Unchanged
  BogeyData: {
    BogeyStyle: "create:standard",  // ✓ Converted
    UpsideDown: 0
  },
  TargetTrack: {...},  // ✓ Preserved
  Ortho: 0,            // ✓ Preserved
  Id: [...]            // ✓ Preserved
}
```

**Block ID Change (in chunk palette):**
```java
// Chunk section palette update (separate from BE)
"railways:narrow_small_bogey" → "create:small_bogey"
```

---

## 3. BufferBEHandler

**Purpose:** Update buffer block ID, preserve wood variant decoration

**Input:**
```java
CompoundTag bufferBE = {
  id: "railways:track_buffer_wood_variant",  // ← NO CHANGE
  x: 640, y: 156, z: -7003,
  Material: {
    Name: "minecraft:spruce_planks"  // ← PRESERVE (decorative wood, not track material)
  },
  TargetTrack: {X: 640, Y: 156, Z: -6971},
  TargetDirection: 0,
  Ortho: 0,
  PrevAxis: {X: 1.0, Y: 0.0, Z: 0.0},
  Id: [...]
}
```

**Transform Logic:**
```java
void processBufferBE(CompoundTag be) {
    // BE ID "railways:track_buffer_wood_variant" stays unchanged
    
    // Material compound is decorative BlockState, NOT track material
    // → NO CHANGES to Material field
    
    // TargetTrack, Ortho, Id preserved
}
```

**Output:**
```java
{
  id: "railways:track_buffer_wood_variant",  // ✓ Unchanged
  Material: {
    Name: "minecraft:spruce_planks"  // ✓ Preserved (decoration)
  },
  TargetTrack: {...},  // ✓ Preserved
}
```

**Block ID Change (in chunk palette):**
```java
"railways:buffer_narrow" → "railways:buffer"
```

**Important:** `Material` field is NOT `TrackMaterial`, it's decorative wood type

---

## 4. TrainNBTHandler

**Purpose:** Update train bogey type strings in `create_tracks.dat`

**Input:**
```java
CompoundTag train = {
  Id: [1524111602, 1841972848, -1102632886, -1510626355],
  Owner: [...],
  Graph: [...],
  Name: {text: "Unnamed Train"},
  Carriages: [
    {
      FirstBogey: {
        Type: "railways:narrow_double_scotch_bogey",  // ← Transform
        BogeyData: {
          BogeyStyle: "railways:narrow_double_scotch",  // ← Transform
          UpsideDown: 0
        },
        Points: [...],
        UpsideDown: 0
      },
      SecondBogey: {
        Type: "railways:narrow_double_scotch_bogey",  // ← Transform
        BogeyData: {
          BogeyStyle: "railways:narrow_double_scotch",
          UpsideDown: 0
        },
        Points: [...]
      },
      Entity: {
        Contraption: {
          Blocks: {
            Palette: [
              {
                Name: "railways:narrow_double_scotch_bogey",  // ← Transform
                Properties: {axis: "x", waterlogged: "false"}
              }
            ],
            BlockEntities: []  // No BEs in this example
          }
        }
      },
      ControllingConductors: [],
      LeadingBufferDistance: 11,
      TrailingBufferDistance: 11
    }
  ],
  Navigation: {...},
  SignalBlocks: [...],
  Runtime: {...}
}
```

**Transform Logic:**
```java
void processTrainNBT(CompoundTag train, BogeyMap bogeyMap, BogeyStyleMap styleMap) {
    ListTag carriages = train.getList("Carriages", TAG_COMPOUND);
    
    for (CompoundTag carriage : carriages) {
        // Update FirstBogey
        CompoundTag firstBogey = carriage.getCompound("FirstBogey");
        updateBogeyType(firstBogey, bogeyMap, styleMap);
        
        // Update SecondBogey
        CompoundTag secondBogey = carriage.getCompound("SecondBogey");
        updateBogeyType(secondBogey, bogeyMap, styleMap);
        
        // Update Contraption palette
        CompoundTag contraption = carriage.getCompound("Entity")
                                          .getCompound("Contraption");
        updateContraptionPalette(contraption, bogeyMap);
    }
    
    // Preserve Navigation, SignalBlocks, Runtime, etc.
}

void updateBogeyType(CompoundTag bogey, BogeyMap bogeyMap, BogeyStyleMap styleMap) {
    String oldType = bogey.getString("Type");
    if (bogeyMap.hasNarrow(oldType)) {
        bogey.putString("Type", bogeyMap.toStandard(oldType));
    }
    
    CompoundTag data = bogey.getCompound("BogeyData");
    String oldStyle = data.getString("BogeyStyle");
    if (styleMap.hasNarrow(oldStyle)) {
        data.putString("BogeyStyle", styleMap.toStandard(oldStyle));
    }
}
```

**Output:**
```java
FirstBogey: {
  Type: "create:large_bogey",  // ✓ Converted
  BogeyData: {
    BogeyStyle: "create:standard",  // ✓ Converted
    UpsideDown: 0
  },
  Points: [...],  // ✓ Preserved
}
```

---

## 5. ContraptionPaletteHandler

**Purpose:** Update block IDs in contraption palettes

**Input:**
```java
Contraption.Blocks.Palette: [
  {
    Name: "railways:narrow_double_scotch_bogey",  // ← Transform
    Properties: {axis: "x", waterlogged: "false"}
  },
  {
    Name: "railways:track_oak_narrow",  // ← Transform
    Properties: {shape: "north_south", waterlogged: "false"}
  },
  {
    Name: "minecraft:stone",  // ← Preserve
    Properties: {}
  }
]
```

**Transform Logic:**
```java
void updateContraptionPalette(CompoundTag contraption, BogeyMap bogeyMap, MaterialMap materialMap) {
    CompoundTag blocks = contraption.getCompound("Blocks");
    ListTag palette = blocks.getList("Palette", TAG_COMPOUND);
    
    for (CompoundTag entry : palette) {
        String name = entry.getString("Name");
        
        // Check bogey blocks
        if (bogeyMap.hasNarrow(name)) {
            entry.putString("Name", bogeyMap.toStandard(name));
            continue;
        }
        
        // Check track blocks
        if (materialMap.hasNarrow(name)) {
            entry.putString("Name", materialMap.toStandard(name));
            continue;
        }
        
        // Preserve other blocks (stone, etc.)
    }
}
```

**Output:**
```java
Palette: [
  {Name: "create:large_bogey", Properties: {...}},      // ✓ Converted
  {Name: "railways:track_oak", Properties: {...}},      // ✓ Converted
  {Name: "minecraft:stone", Properties: {}}             // ✓ Preserved
]
```

---

## 6. InventoryHelper

**Purpose:** Update item IDs in player/entity inventories

**Input:**
```java
Inventory: [
  {
    id: "railways:track_oak_narrow",  // ← Transform
    Count: 64,
    Slot: 0,
    tag: {...}
  },
  {
    id: "railways:narrow_small_bogey",  // ← Transform
    Count: 1,
    Slot: 1,
    tag: {...}
  },
  {
    id: "minecraft:iron_ingot",  // ← Preserve
    Count: 32,
    Slot: 2
  }
]
```

**Transform Logic:**
```java
void processInventory(CompoundTag entity, BogeyMap bogeyMap, MaterialMap materialMap) {
    ListTag inventory = entity.getList("Inventory", TAG_COMPOUND);
    
    for (CompoundTag item : inventory) {
        String id = item.getString("id");
        
        if (bogeyMap.hasNarrow(id)) {
            item.putString("id", bogeyMap.toStandard(id));
        } else if (materialMap.hasNarrow(id)) {
            item.putString("id", materialMap.toStandard(id));
        }
        
        // Preserve Count, Slot, tag
    }
}
```

**Output:**
```java
Inventory: [
  {id: "railways:track_oak", Count: 64, Slot: 0, tag: {...}},      // ✓ Converted
  {id: "create:small_bogey", Count: 1, Slot: 1, tag: {...}},       // ✓ Converted
  {id: "minecraft:iron_ingot", Count: 32, Slot: 2}                 // ✓ Preserved
]
```

---

## 7. Handler Invocation Order

**Per-Region Processing:**
```
1. Load region chunks into memory
2. For each chunk:
    a. Parse BlockEntities[] list
    b. Apply TrackBEHandler (all track BEs)
    c. Update chunk section palettes (bogey/buffer block IDs)
    d. Apply BogeyBEHandler (all bogey BEs)
    e. Apply BufferBEHandler (all buffer BEs)
3. Write modified chunks atomically
```

**Train NBT Processing:**
```
1. Load data/create_tracks.dat
2. For each train in Trains[]:
    a. Apply TrainNBTHandler (bogey type strings)
    b. Apply ContraptionPaletteHandler (contraption palettes)
3. Write atomically
```

**Inventory Processing:**
```
1. Load playerdata/*.dat and entities/*.mca
2. For each entity with inventory:
    a. Apply InventoryHelper (item IDs)
3. Write atomically
```

---

## 8. Error Handling

**NBT Parse Errors:**
```java
try {
    CompoundTag be = chunk.getBlockEntity(pos);
    trackHandler.process(be);
} catch (NBTException e) {
    log.warn("Failed to parse track BE at {}: {}", pos, e.getMessage());
    // Skip this BE, continue processing
}
```

**Invalid Material IDs:**
```java
if (!mapping.hasNarrow(material)) {
    if (material.contains("narrow")) {
        log.warn("Unknown narrow material '{}' at {}", material, pos);
        // Skip conversion, preserve as-is
    }
    return;  // Not narrow, no change needed
}
```

**Missing Bogey References:**
```java
if (bogey.contains("Type")) {
    String type = bogey.getString("Type");
    // ... convert
} else {
    log.warn("Bogey missing 'Type' field in train {}", trainId);
    // Skip bogey, continue with others
}
```

---

## 9. Performance Optimizations

**Batch Processing:**
- Process all BEs in one chunk pass (avoid multiple scans)
- Reuse mapping lookups (cache standard ID results)

**Memory Management:**
- Unload processed chunks after write
- Stream large region files (don't load all into memory)

**Parallelization:**
- Region files processed in parallel (independent)
- Train NBT processed serially (single file)

---

## 10. Testing Hooks

**Handler Unit Tests:**
```java
@Test
void testTrackBEConversion() {
    CompoundTag input = loadFixture("track_be_narrow.nbt");
    trackHandler.process(input);
    assertEquals("railways:oak", input.getList("Connections")
                                       .getCompound(0)
                                       .getString("Material"));
}

@Test
void testBogeyBEPreservation() {
    CompoundTag input = loadFixture("bogey_be_narrow.nbt");
    bogeyHandler.process(input);
    assertEquals("railways:bogey", input.getString("id"));  // BE ID unchanged
    assertEquals("create:standard", input.getCompound("BogeyData")
                                         .getString("BogeyStyle"));
}
```

**Integration Test:**
```java
@Test
void testFullTrainConversion() {
    CompoundTag train = loadFixture("train_narrow.nbt");
    trainHandler.process(train);
    
    CompoundTag carriage = train.getList("Carriages").getCompound(0);
    assertEquals("create:large_bogey", carriage.getCompound("FirstBogey")
                                                .getString("Type"));
    
    ListTag palette = carriage.getCompound("Entity")
                              .getCompound("Contraption")
                              .getCompound("Blocks")
                              .getList("Palette", TAG_COMPOUND);
    assertEquals("create:large_bogey", palette.getCompound(0).getString("Name"));
}
```
