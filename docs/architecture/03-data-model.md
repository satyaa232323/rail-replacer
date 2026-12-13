# Data Model

**NBT Structures for Narrow → Standard Conversion**

---

## 1. Track Block Entity (`create:track`)

**Location:** `region/*.mca` chunks, `BlockEntities[]` list

**Relevant Fields:**
```
{
  id: "create:track",
  x: int,
  y: int,
  z: int,
  Connections: [
    {
      Material: string,  // e.g., "railways:oak_narrow" → "railways:oak"
      Location: compound,
      isPrimary: boolean
    }
  ],
  Starts: list<boolean>,
  Axes: list<compound>,
  Normals: list<compound>,
  Positions: list<double>,
  ShiftDown: boolean,
  Girder: boolean,
  Primary: boolean
}
```

**Conversion:**
- Update `Connections[].Material` for all narrow materials
- Preserve all geometry fields (`Axes`, `Normals`, `Positions`)

---

## 2. Bogey Block Entity (`railways:bogey`)

**Location:** `region/*.mca` chunks, `BlockEntities[]` list

**Relevant Fields:**
```
{
  id: "railways:bogey",
  x: int,
  y: int,
  z: int,
  BogeyData: {
    BogeyStyle: string,  // e.g., "railways:narrow_default"
    UpsideDown: byte
  },
  TargetTrack: compound,  // BlockPos
  TargetDirection: byte,
  Ortho: byte,
  PrevAxis: compound,
  Id: int[4]  // UUID
}
```

**Conversion:**
- **Block ID changes:** `railways:narrow_small_bogey` → `create:small_bogey`
- **BE ID stays:** `railways:bogey` (no change)
- **BogeyStyle:** Update if narrow-specific style (via `CRBogeyStyles.getMapped()`)
- Preserve `TargetTrack`, `Ortho`, `Id`

---

## 3. Buffer Block Entity (`railways:track_buffer_wood_variant`)

**Location:** `region/*.mca` chunks, `BlockEntities[]` list

**Relevant Fields:**
```
{
  id: "railways:track_buffer_wood_variant",
  x: int,
  y: int,
  z: int,
  Material: {
    Name: string  // e.g., "minecraft:spruce_planks" (decorative BlockState)
  },
  TargetTrack: compound,
  TargetDirection: byte,
  Ortho: byte,
  PrevAxis: compound,
  Id: int[4]
}
```

**Conversion:**
- **Block ID changes:** `railways:buffer_narrow` → `railways:buffer`
- **BE ID changes:** `railways:track_buffer_wood_variant` → `railways:track_buffer_wood_variant` (same)
- **Material:** Preserve verbatim (decorative wood type, NOT track material)
- Preserve `TargetTrack`, `Ortho`, `Id`

---

## 4. Generic Crossing Block Entity (`railways:generic_crossing`)

**Location:** `region/*.mca` chunks, `BlockEntities[]` list

**Relevant Fields:**
```
{
  id: "railways:generic_crossing",
  x: int,
  y: int,
  z: int,
  PrimaryMaterial: string,    // e.g., "railways:oak_narrow"
  SecondaryMaterial: string   // e.g., "railways:spruce_narrow"
}
```

**BlockState Properties:**
- `SHAPE`: `TrackShape` enum
- `WATERLOGGED`: boolean

**Conversion:**
- Update `PrimaryMaterial` and `SecondaryMaterial` track IDs
- Preserve `SHAPE`, `WATERLOGGED`

---

## 5. Train NBT (`create_tracks.dat`)

**Location:** `data/create_tracks.dat`, `Trains[]` list

**Relevant Fields:**
```
{
  Id: int[4],
  Owner: int[4],
  Graph: int[4],  // TrackGraph UUID
  Name: compound,
  Carriages: [
    {
      FirstBogey: {
        Type: string,  // "railways:narrow_small_bogey" → "create:small_bogey"
        BogeyData: {
          BogeyStyle: string,
          UpsideDown: byte
        },
        Points: [...]
      },
      SecondBogey: {
        Type: string,
        BogeyData: {...},
        Points: [...]
      },
      Entity: {
        Contraption: {
          Blocks: {
            Palette: [
              {
                Name: string,  // Block ID, may include narrow bogeys
                Properties: {...}
              }
            ],
            BlockEntities: [...]  // May include bogey BEs
          }
        }
      },
      ControllingConductors: [int[4]],  // Mixin field
      LeadingBufferDistance: int,
      TrailingBufferDistance: int
    }
  ],
  Navigation: {...},
  SignalBlocks: [...],
  Runtime: {...}
}
```

**Conversion:**
- Update `FirstBogey.Type` and `SecondBogey.Type` block ID strings
- Update `BogeyStyle` if narrow-specific
- Update `Entity.Contraption.Blocks.Palette[]` block IDs
- Update bogey BEs in `BlockEntities[]` if present
- Preserve `ControllingConductors`, buffer distances, navigation, etc.

---

## 6. Contraption Palette (in Carriages)

**Location:** `Trains[].Carriages[].Entity.Contraption.Blocks.Palette[]`

**Structure:**
```
[
  {
    Name: "railways:narrow_small_bogey",  // → "create:small_bogey"
    Properties: {
      axis: "x",
      waterlogged: "false"
    }
  },
  {
    Name: "railways:track_oak_narrow",  // → "railways:track_oak"
    Properties: {...}
  }
]
```

**Conversion:**
- Rewrite `Name` for all narrow blocks
- Preserve `Properties` unchanged

---

## 7. Item NBT (Player/Entity Inventories)

**Location:** `entities/*.mca`, `playerdata/*.dat`, `level.dat`

**Relevant Fields:**
```
Inventory: [
  {
    id: "railways:track_oak_narrow",  // → "railways:track_oak"
    Count: byte,
    Slot: byte,
    tag: {...}
  }
]
```

**Conversion:**
- Search all inventory NBT for narrow item IDs
- Update `id` field
- Preserve `Count`, `Slot`, `tag`

---

## 8. Track Graph (`create_tracks.dat`)

**Location:** `data/create_tracks.dat`, `RailGraphs[]` list

**Relevant Fields:**
```
{
  RailGraphs: {
    "railways:oak_narrow": [  // Material ID as map key
      {
        id: int[4],
        nodes: {...},
        edges: {...}
      }
    ],
    "railways:spruce_narrow": [...]
  }
}
```

**Conversion:**
- **NO CHANGES NEEDED** — Track material stored in track BEs, not graph structure
- Graph nodes reference block positions; material lookup via BE `Connections[].Material`

---

## 9. Bogey Style Mapping (`CRBogeyStyles`)

**Source:** `CRBogeyStyles.getMapped(BogeyStyle, TrackType)`

**Narrow → Standard Mappings:**
- `railways:narrow_default` → `create:standard` (or via gauge map)
- `railways:narrow_double_scotch` → `create:standard`

**Implementation:**
- Use `CRBogeyStyles.STYLES_TO_STANDARD_GAUGE` map
- Fallback to `AllBogeyStyles.STANDARD` if no mapping exists

---

## 10. Material ID Mapping (`CRTrackMaterials`)

**Source:** `CRTrackMaterials.NARROW_GAUGE` map

**Narrow → Standard Pairs (19 total):**
```
railways:oak_narrow          → railways:oak
railways:spruce_narrow       → railways:spruce
railways:birch_narrow        → railways:birch
railways:jungle_narrow       → railways:jungle
railways:acacia_narrow       → railways:acacia
railways:dark_oak_narrow     → railways:dark_oak
railways:crimson_narrow      → railways:crimson
railways:warped_narrow       → railways:warped
railways:mangrove_narrow     → railways:mangrove
railways:cherry_narrow       → railways:cherry
railways:bamboo_narrow       → railways:bamboo
railways:stripped_bamboo_narrow → railways:stripped_bamboo
railways:blackstone_narrow   → railways:blackstone
railways:ender_narrow        → railways:ender
railways:tieless_narrow      → railways:tieless
railways:phantom_narrow      → railways:phantom
railways:monorail_narrow     → railways:monorail
railways:andesite_narrow_narrow → railways:andesite_narrow
railways:andesite_wide_narrow → railways:andesite_wide
```

---

## 11. Conversion Task Data Structure

```java
class ConversionTask {
    TaskType type;         // TRACK_BE, BOGEY_BLOCK, TRAIN_NBT, etc.
    BlockPos position;     // For block tasks
    UUID entityId;         // For train tasks
    String sourceId;       // "railways:narrow_small_bogey"
    String targetId;       // "create:small_bogey"
    RegionCoord region;    // r.x.z region file
    int priority;          // Dependency order (tracks=1, bogeys=2, trains=3)
}
```

---

## 12. Validation Rules

**Pre-conversion:**
- Track BE must have valid `Material` ID
- Bogey BE must reference existing track via `TargetTrack`
- Train bogey `Type` must match existing bogey blocks

**Post-conversion:**
- All track `Connections[].Material` are standard IDs
- All train bogey `Type` are standard block IDs
- No orphaned bogey BEs (all have valid `TargetTrack`)
- Track graph nodes point to valid track blocks

---

## 13. Edge Cases

| Case | Handling |
|------|----------|
| Mixed narrow/standard trains | Convert narrow bogeys only; skip standard |
| Contraption with no bogeys | Update palette, skip bogey logic |
| Derailed train | Convert normally; `Derailed` flag preserved |
| Buffer without wood variant | Standard buffer has no `Material` field |
| Crossing with one narrow material | Convert narrow, preserve standard |
