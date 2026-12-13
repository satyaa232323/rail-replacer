# Data Model — NBT Schemas & Structures

**Version:** 1.0.0  
**Minecraft:** 1.20.1 (DataVersion 3465)  
**Mods:** Create 0.5.1-f-build.1417, Steam 'n' Rails 1.6.4

---

## Overview

This document defines the NBT structures targeted for conversion. All schemas derived from bytecode inspection (`javap`) and world sample analysis (`2026-05-31_20-34-44_Nyepur lagi 2.zip`).

**Notation:**
- `{}` = CompoundTag
- `[]` = ListTag
- `<type>` = primitive (string, int, double, etc.)
- `*` = field targeted for conversion

---

## 1. Region Files (`region/*.mca`, `entities/*.mca`)

### 1.1 Chunk Structure

```nbt
{
  "DataVersion": 3465,
  "sections": [
    {
      "Y": <int>,
      "block_states": {
        "palette": [
          {
            "Name": <string>,  // * "railways:track_oak_narrow" → "railways:track_oak"
            "Properties": {
              "shape": <string>,
              "turn": <string>,
              "waterlogged": <string>
            }
          }
        ],
        "data": <long[]>  // Palette indices (preserve structure)
      },
      "biomes": {...},
      "BlockLight": <byte[]>,
      "SkyLight": <byte[]>
    }
  ],
  "block_entities": [  // See 1.2-1.4
    {...}
  ],
  "Entities": [  // See 1.5
    {...}
  ]
}
```

**Conversion:** Scan `sections[].block_states.palette[]` for `Name` matching `railways:track_*_narrow`, `railways:buffer_narrow`, `railways:narrow_*_bogey`. Replace `Name` and update blockstate properties.

---

### 1.2 Track BlockEntity (`create:track`)

```nbt
{
  "id": "create:track",
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "Connections": [
    {
      "Material": <string>,  // * "railways:oak_narrow" → "railways:oak"
      "Axes": <double[]>,
      "Normals": <double[]>,
      "Positions": <double[]>,
      "Starts": <boolean>
    }
  ],
  "ShiftDown": <boolean>,
  "Girder": <boolean>,
  "Primary": <boolean>,
  "TrackCasing": <string>,      // Preserve (casing block ID)
  "AlternateModel": <boolean>   // Preserve
}
```

**Conversion:** Replace `Connections[].Material` string. Preserve all other fields.

---

### 1.3 Buffer BlockEntity (`railways:track_buffer_wood_variant`)

```nbt
{
  "id": "railways:track_buffer_wood_variant",
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "Material": {  // Decorative BlockState, NOT TrackMaterial
    "Name": "minecraft:spruce_planks",
    "Properties": {...}
  },
  "TargetTrack": <int[]>,
  "TargetDirection": <byte>,
  "Ortho": <boolean>,
  "PrevAxis": <byte>,
  "Id": <int>
}
```

**Conversion:** Preserve entire BE. Only block ID (`railways:buffer_narrow` → `railways:buffer`) and blockstate property (`style="mono"` → `"standard"`) change. `Material` tag is **untouched** (decorative wood type).

---

### 1.4 Bogey BlockEntity

#### Narrow-Gauge (`railways:bogey`)

```nbt
{
  "id": "railways:bogey",  // * → "create:bogey"
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "BogeyData": {
    "BogeyStyle": <string>  // * "railways:narrow_default" → "create:standard"
  }
}
```

#### Standard-Gauge (`create:bogey`)

```nbt
{
  "id": "create:bogey",
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "BogeyData": {
    "BogeyStyle": <string>  // "create:standard", "create:double_pin", etc.
  }
}
```

**Conversion:** Change `id` from `railways:bogey` to `create:bogey`. Map `BogeyData.BogeyStyle` per table in `03-conversion-rules.md`.

---

### 1.5 Generic Crossing BlockEntity (`railways:generic_crossing`)

```nbt
{
  "id": "railways:generic_crossing",
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "PrimaryMaterial": <string>,    // * "railways:oak_narrow" → "railways:oak"
  "SecondaryMaterial": <string>   // * "railways:spruce_narrow" → "railways:spruce"
}
```

**Conversion:** Replace both material strings. Blockstate properties (`SHAPE`, `WATERLOGGED`) preserved.

---

### 1.6 Item Entities (`entities/*.mca`)

```nbt
{
  "id": "minecraft:item",
  "Pos": <double[]>,
  "Item": {
    "id": <string>,  // * "railways:track_oak_narrow" → "railways:track_oak"
    "Count": <int>,
    "tag": {...}
  }
}
```

**Conversion:** Replace `Item.id` for narrow items. `tag` (NBT data) rarely used for rail items; preserve if present.

---

### 1.7 Container Items (`block_entities[].Items[]`)

Chests, barrels, hoppers, minecarts with chests:

```nbt
{
  "id": "minecraft:chest",
  "x": <int>,
  "y": <int>,
  "z": <int>,
  "Items": [
    {
      "Slot": <byte>,
      "id": <string>,  // * "railways:narrow_small_bogey" → "create:small_bogey"
      "Count": <byte>,
      "tag": {...}
    }
  ]
}
```

**Conversion:** Scan `Items[]` arrays in all container BEs. Replace narrow item IDs.

---

## 2. Global Data (`data/create_tracks.dat`)

### 2.1 Root Structure

```nbt
{
  "data": {
    "RailGraphs": [  // See 2.2
      {...}
    ],
    "Trains": [  // See 2.3
      {...}
    ],
    "MigratingPoints": [],
    "SignalBlocks": []
  }
}
```

---

### 2.2 RailGraph Entry

```nbt
{
  "Id": <UUID string>,
  "Color": <int>,
  "Nodes": [
    {
      "Id": <int>,
      "NetId": <int>,
      "Location": {
        "Dimension": <string>,
        "BlockPos": <int[]>
      },
      "Connections": [
        {
          "To": <int>,  // Target node ID
          "EdgeData": {
            "Material": <string>,  // * "railways:oak_narrow" → "railways:oak"
            "IsTurn": <boolean>,
            "BezierConnection": {
              "Teardrop": <boolean>,
              "Primary": <boolean>,
              "Starts": {
                "0": <boolean>,
                "1": <boolean>
              },
              "Axes": {
                "0": <double[]>,
                "1": <double[]>
              },
              "Normals": {
                "0": <double[]>,
                "1": <double[]>
              },
              "Positions": {
                "0": <double[]>,
                "1": <double[]>
              },
              "Casing": <string>,      // Preserve
              "ShiftDown": <boolean>   // Preserve
            }
          }
        }
      ]
    }
  ],
  "Points": [  // Edge points (signals, stations, buffers)
    {
      "EdgeLocation": {
        "Edge": {
          "NodeA": <int>,
          "NodeB": <int>
        },
        "Position": <double>
      },
      "Type": <string>,  // "create:station", "railways:buffer", "create:signal"
      "Data": {...}
    }
  ]
}
```

**Conversion:** Replace `Nodes[].Connections[].EdgeData.Material`. Preserve `BezierConnection` geometry (casing, axes, normals, positions). `Points[]` entries not modified (buffer point type remains `railways:buffer` for both gauges).

---

### 2.3 Train Entry

```nbt
{
  "Id": <UUID string>,
  "Name": <JSON text component>,
  "Owner": <UUID string>,
  "Graph": <int[]>,  // Rail graph IDs (preserve)
  "Navigation": {},  // Empty in sample world
  "Runtime": {
    "ConditionContext": [...]  // Preserve
  },
  "SignalBlocks": [],
  "MigratingPoints": [],
  "Derailed": <boolean>,
  "Carriages": [
    {
      "FirstBogey": {
        "Type": <string>,  // * "railways:narrow_small_bogey" → "create:small_bogey"
        "Location": <double[]>,
        "BogeyData": {
          "BogeyStyle": <string>  // * "railways:narrow_default" → "create:standard"
        }
      },
      "SecondBogey": {
        "Type": <string>,  // * "railways:narrow_double_scotch_bogey" → "create:large_bogey"
        "Location": <double[]>,
        "BogeyData": {
          "BogeyStyle": <string>  // * "railways:narrow_double_scotch" → "create:standard"
        }
      },
      "Entity": {
        "Contraption": {
          "Blocks": {
            "Palette": [
              {
                "Name": <string>,  // * "railways:narrow_scotch_bogey" → "create:large_bogey"
                "Properties": {...}
              }
            ],
            "BlockEntities": [  // See 1.4 (bogey BE)
              {...}
            ]
          }
        }
      }
    }
  ]
}
```

**Conversion:**
1. Replace `Carriages[].FirstBogey.Type` and `SecondBogey.Type` (block IDs).
2. Replace `Carriages[].FirstBogey.BogeyData.BogeyStyle` and `SecondBogey.BogeyData.BogeyStyle`.
3. Scan `Carriages[].Entity.Contraption.Blocks.Palette[]` for narrow bogey blocks.
4. Scan `Carriages[].Entity.Contraption.Blocks.BlockEntities[]` for bogey BEs (ID + style).

---

## 3. Player Data (`playerdata/*.dat`, `level.dat`)

### 3.1 Player Inventory

```nbt
{
  "DataVersion": 3465,
  "Inventory": [
    {
      "Slot": <byte>,
      "id": <string>,  // * "railways:track_oak_narrow" → "railways:track_oak"
      "Count": <byte>,
      "tag": {...}
    }
  ],
  "EnderItems": [  // Same structure as Inventory
    {...}
  ]
}
```

**Conversion:** Scan both `Inventory[]` and `EnderItems[]` for narrow item IDs.

---

### 3.2 Level DAT Player Section

`level.dat` → `Data.Player` has same structure as `playerdata/*.dat`. Convert identically.

---

## 4. Data Types & Constants

### 4.1 Narrow-Gauge Material IDs (Steam 'n' Rails)

```
railways:oak_narrow
railways:spruce_narrow
railways:birch_narrow
railways:jungle_narrow
railways:acacia_narrow
railways:dark_oak_narrow
railways:mangrove_narrow
railways:cherry_narrow
railways:bamboo_narrow
railways:stripped_bamboo_narrow
railways:crimson_narrow
railways:warped_narrow
railways:blackstone_narrow
railways:tieless_narrow
railways:ender_narrow
railways:create_andesite_narrow  // Create compatibility
```

### 4.2 Narrow-Gauge Block IDs

```
railways:track_oak_narrow
railways:track_spruce_narrow
railways:track_tieless_narrow
railways:buffer_narrow
railways:narrow_small_bogey
railways:narrow_scotch_bogey
railways:narrow_double_scotch_bogey
```

### 4.3 Narrow-Gauge Item IDs

Same as block IDs (1:1 mapping in Minecraft block-item system).

### 4.4 Narrow-Gauge Bogey Styles

```
railways:narrow_default         // Maps to create:standard
railways:narrow_double_scotch   // Maps to create:standard
```

---

## 5. Preservation Rules

**Never modify:**
- Chunk coordinates, biomes, light data
- Track geometry (`Axes`, `Normals`, `Positions`, `Starts`)
- Casing/girder flags (`TrackCasing`, `Girder`, `ShiftDown`, `AlternateModel`)
- Train positions (`Location` arrays in bogeys)
- Buffer `Material` tag (decorative BlockState)
- Train `Navigation`, `Runtime`, `SignalBlocks`
- Rail graph `Points[]` (stations, signals, buffers as edge points)

**Always modify:**
- Block IDs in palette
- BlockEntity IDs for bogeys (`railways:bogey` → `create:bogey`)
- Material strings in track BEs, graph edges, generic crossings
- Bogey types and styles in trains/contraptions
- Item IDs in inventories/entities
- Blockstate properties for buffers (`style="mono"` → `"standard"`)

---

## 6. Schema Validation

Before conversion, verify:
1. `DataVersion >= 3465` (MC 1.20.1 minimum)
2. `create_tracks.dat` exists and has valid root structure
3. No unknown narrow-gauge material IDs (must match registry in `ConversionRegistry`)

After conversion, verify:
1. No `railways:*_narrow` IDs remain in any file
2. All trains have matching bogey types (`create:small_bogey` / `create:large_bogey`)
3. All rail graph materials match standard gauge registry

---

## Next Steps

1. Implement NBT parsers using schemas above (`NBTProcessor` module).
2. Build test fixtures with synthetic NBT samples.
3. Cross-reference `03-conversion-rules.md` for ID mapping tables.
