# Conversion Rules — ID Mapping Tables

**Version:** 1.0.0  
**Source:** Bytecode inspection + world sample `2026-05-31_20-34-44_Nyepur lagi 2.zip`

---

## Overview

Complete mapping tables for narrow-to-standard gauge conversion. All mappings bidirectional for validation.

---

## 1. Track Material IDs

### 1.1 Vanilla Wood Materials

| Narrow-Gauge | Standard-Gauge | Notes |
|---|---|---|
| `railways:oak_narrow` | `railways:oak` | Most common (2336 edges in sample) |
| `railways:spruce_narrow` | `railways:spruce` | 20 edges in sample |
| `railways:birch_narrow` | `railways:birch` | — |
| `railways:jungle_narrow` | `railways:jungle` | — |
| `railways:acacia_narrow` | `railways:acacia` | — |
| `railways:dark_oak_narrow` | `railways:dark_oak` | — |
| `railways:mangrove_narrow` | `railways:mangrove` | — |
| `railways:cherry_narrow` | `railways:cherry` | — |
| `railways:bamboo_narrow` | `railways:bamboo` | — |
| `railways:stripped_bamboo_narrow` | `railways:stripped_bamboo` | — |
| `railways:crimson_narrow` | `railways:crimson` | Nether wood |
| `railways:warped_narrow` | `railways:warped` | Nether wood |

### 1.2 Special Materials

| Narrow-Gauge | Standard-Gauge | Notes |
|---|---|---|
| `railways:blackstone_narrow` | `railways:blackstone` | Stone-based |
| `railways:tieless_narrow` | `railways:tieless` | 12 edges in sample |
| `railways:ender_narrow` | `railways:ender` | End stone sleepers |
| `railways:create_andesite_narrow` | `create:andesite` | **Cross-mod** (Create base) |

**Pattern:** Remove `_narrow` suffix for Railways materials; `railways:create_andesite_narrow` → `create:andesite` (namespace change).

---

## 2. Track Block IDs

### 2.1 Standard Rails

| Narrow-Gauge | Standard-Gauge | Blockstate Properties |
|---|---|---|
| `railways:track_oak_narrow` | `railways:track_oak` | Preserve `shape`, `turn`, `waterlogged` |
| `railways:track_spruce_narrow` | `railways:track_spruce` | " |
| `railways:track_birch_narrow` | `railways:track_birch` | " |
| `railways:track_jungle_narrow` | `railways:track_jungle` | " |
| `railways:track_acacia_narrow` | `railways:track_acacia` | " |
| `railways:track_dark_oak_narrow` | `railways:track_dark_oak` | " |
| `railways:track_mangrove_narrow` | `railways:track_mangrove` | " |
| `railways:track_cherry_narrow` | `railways:track_cherry` | " |
| `railways:track_bamboo_narrow` | `railways:track_bamboo` | " |
| `railways:track_stripped_bamboo_narrow` | `railways:track_stripped_bamboo` | " |
| `railways:track_crimson_narrow` | `railways:track_crimson` | " |
| `railways:track_warped_narrow` | `railways:track_warped` | " |
| `railways:track_blackstone_narrow` | `railways:track_blackstone` | " |
| `railways:track_tieless_narrow` | `railways:track_tieless` | " |
| `railways:track_ender_narrow` | `railways:track_ender` | " |
| `railways:track_create_andesite_narrow` | `create:track` | **Cross-mod** |

**Pattern:** Remove `_narrow` suffix; `track_create_andesite_narrow` → `create:track` (namespace + name change).

---

### 2.2 Buffer Blocks

| Narrow-Gauge | Standard-Gauge | Blockstate Changes |
|---|---|---|
| `railways:buffer_narrow` | `railways:buffer` | `style="mono"` → `style="standard"`; preserve `facing`, `waterlogged` |

**Special Rule:** Buffer BE `Material` tag (wood variant) **not converted** (decorative only, see `02-data-model.md` §1.3).

---

## 3. Bogey Blocks

### 3.1 Block ID Mapping

| Narrow-Gauge | Standard-Gauge | Size | Notes |
|---|---|---|---|
| `railways:narrow_small_bogey` | `create:small_bogey` | Small | Most common narrow |
| `railways:narrow_scotch_bogey` | `create:large_bogey` | Large | Scotch yoke design |
| `railways:narrow_double_scotch_bogey` | `create:large_bogey` | Large | Double scotch yoke |

**Blockstate Properties:** Preserve `axis` (`x`/`z`) and `upsideDown` (`true`/`false`).

---

### 3.2 Bogey BlockEntity ID

| Narrow-Gauge | Standard-Gauge |
|---|---|
| `railways:bogey` | `create:bogey` |

**All 3 narrow bogey blocks** use `railways:bogey` BE. Must change to `create:bogey` during conversion.

---

## 4. Bogey Styles

### 4.1 Style ID Mapping

| Narrow-Gauge | Standard-Gauge | Used By |
|---|---|---|
| `railways:narrow_default` | `create:standard` | `narrow_small_bogey`, `narrow_scotch_bogey` |
| `railways:narrow_double_scotch` | `create:standard` | `narrow_double_scotch_bogey` |

**Rationale:** Standard gauge has single default style (`create:standard`); narrow styles consolidated.

---

### 4.2 Train NBT Application

**Location in NBT:**
- `Trains[].Carriages[].FirstBogey.BogeyData.BogeyStyle`
- `Trains[].Carriages[].SecondBogey.BogeyData.BogeyStyle`
- `Trains[].Carriages[].Entity.Contraption.Blocks.BlockEntities[]` (bogey BEs)

**Style Change Triggers Block Change:**
- If `BogeyStyle == "railways:narrow_default"` → `Type` must be `create:small_bogey` or `create:large_bogey` (depends on `FirstBogey`/`SecondBogey` in train)
- If `BogeyStyle == "railways:narrow_double_scotch"` → `Type` must be `create:large_bogey`

---

## 5. Item IDs

### 5.1 Track Items

**Same as block IDs** (§2.1):
- `railways:track_oak_narrow` → `railways:track_oak`
- `railways:track_create_andesite_narrow` → `create:track`

### 5.2 Buffer Items

| Narrow-Gauge | Standard-Gauge |
|---|---|
| `railways:buffer_narrow` | `railways:buffer` |

### 5.3 Bogey Items

| Narrow-Gauge | Standard-Gauge |
|---|---|---|
| `railways:narrow_small_bogey` | `create:small_bogey` |
| `railways:narrow_scotch_bogey` | `create:large_bogey` |
| `railways:narrow_double_scotch_bogey` | `create:large_bogey` |

**Application:** Player inventories (`Inventory[]`, `EnderItems[]`), entity item drops, container `Items[]`.

---

## 6. Conversion Algorithm Pseudocode

### 6.1 Material String Replacement

```python
def convert_material(narrow_id: str) -> str:
    if narrow_id == "railways:create_andesite_narrow":
        return "create:andesite"
    elif narrow_id.startswith("railways:") and narrow_id.endswith("_narrow"):
        # Remove _narrow suffix
        return narrow_id.replace("_narrow", "")
    else:
        raise ValueError(f"Unknown narrow material: {narrow_id}")
```

### 6.2 Block ID Replacement

```python
def convert_block(narrow_block: str) -> str:
    if narrow_block == "railways:track_create_andesite_narrow":
        return "create:track"
    elif narrow_block == "railways:buffer_narrow":
        return "railways:buffer"
    elif narrow_block == "railways:narrow_small_bogey":
        return "create:small_bogey"
    elif narrow_block in ["railways:narrow_scotch_bogey", "railways:narrow_double_scotch_bogey"]:
        return "create:large_bogey"
    elif narrow_block.startswith("railways:track_") and narrow_block.endswith("_narrow"):
        # Remove _narrow suffix
        return narrow_block.replace("_narrow", "")
    else:
        raise ValueError(f"Unknown narrow block: {narrow_block}")
```

### 6.3 Bogey Style Replacement

```python
def convert_bogey_style(narrow_style: str) -> str:
    if narrow_style in ["railways:narrow_default", "railways:narrow_double_scotch"]:
        return "create:standard"
    else:
        raise ValueError(f"Unknown narrow bogey style: {narrow_style}")
```

---

## 7. Special Cases & Edge Cases

### 7.1 Generic Crossing Materials

**Both** `PrimaryMaterial` and `SecondaryMaterial` must be converted:

```python
crossing_be = {
    "id": "railways:generic_crossing",
    "PrimaryMaterial": "railways:oak_narrow",      # → "railways:oak"
    "SecondaryMaterial": "railways:spruce_narrow"  # → "railways:spruce"
}
```

### 7.2 Buffer Blockstate Property

```python
# BEFORE
blockstate = {
    "Name": "railways:buffer_narrow",
    "Properties": {
        "facing": "north",
        "style": "mono",        # Narrow-specific style
        "waterlogged": "false"
    }
}

# AFTER
blockstate = {
    "Name": "railways:buffer",
    "Properties": {
        "facing": "north",
        "style": "standard",    # Converted to standard style
        "waterlogged": "false"
    }
}
```

**Note:** `style="standard"` exists in both gauges; `style="mono"` only in narrow.

---

### 7.3 Contraption Bogey Conversion

Trains carry assembled contraptions with bogey blocks:

```python
# In Trains[].Carriages[].Entity.Contraption.Blocks.Palette[]
contraption_palette = [
    {
        "Name": "railways:narrow_scotch_bogey",  # → "create:large_bogey"
        "Properties": {
            "axis": "z",
            "upsideDown": "false"
        }
    }
]

# ALSO convert corresponding BlockEntity in same contraption
contraption_bes = [
    {
        "id": "railways:bogey",  # → "create:bogey"
        "BogeyData": {
            "BogeyStyle": "railways:narrow_default"  # → "create:standard"
        }
    }
]
```

---

## 8. Validation Rules

### 8.1 Material Consistency

After conversion, enforce:
- **Rail graph edges:** All `EdgeData.Material` must match standard gauge registry.
- **Track BEs:** All `Connections[].Material` must match standard gauge registry.
- **Generic crossings:** Both materials must be standard gauge.

### 8.2 Train-Track Compatibility

After conversion, verify:
- **Trains on standard tracks:** All trains must have `create:small_bogey` or `create:large_bogey` (no narrow types).
- **Bogey styles:** All `BogeyData.BogeyStyle` must be `create:standard` or other standard styles (no `railways:narrow_*`).

### 8.3 Inventory Consistency

After conversion, verify:
- **No narrow items remain:** Scan all `Items[]` arrays in containers, player data, entity drops.
- **Item counts preserved:** `Count` and `Slot` unchanged.

---

## 9. Rollback Mapping (Reverse Conversion)

For validation and rollback, reverse mappings stored in `ConversionRegistry`:

```python
REVERSE_MATERIAL_MAP = {
    "railways:oak": "railways:oak_narrow",
    "create:andesite": "railways:create_andesite_narrow",
    # ... etc
}

REVERSE_BLOCK_MAP = {
    "railways:track_oak": "railways:track_oak_narrow",
    "create:track": "railways:track_create_andesite_narrow",
    "create:small_bogey": "railways:narrow_small_bogey",
    # ... etc
}
```

**Use case:** Detect incomplete conversions (narrow IDs in converted world = fatal error).

---

## 10. Registry Implementation

`ConversionRegistry` module must expose:

```java
public interface ConversionRegistry {
    String convertMaterial(String narrowMaterial);
    String convertBlock(String narrowBlock);
    String convertBogeyStyle(String narrowStyle);
    String convertItem(String narrowItem);
    
    boolean isNarrowMaterial(String id);
    boolean isNarrowBlock(String id);
    boolean isNarrowBogeyStyle(String id);
    
    Set<String> getAllNarrowMaterials();
    Set<String> getAllNarrowBlocks();
    Set<String> getAllNarrowItems();
}
```

**Initialization:** Load mappings from static tables (hardcoded in source, not config files).

---

## Next Steps

1. Implement `ConversionRegistry` with all tables above.
2. Write unit tests for each mapping function (18 test cases in `07-testing-plan.md`).
3. Cross-reference with `02-data-model.md` for NBT application locations.
