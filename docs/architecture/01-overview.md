# Rail Converter — Architecture Overview

**Version:** 1.0  
**Target:** Minecraft 1.20.1 Fabric + Create 0.5.1 + Steam 'n' Rails 1.6.4  
**Purpose:** Convert narrow-gauge railways to standard-gauge in Minecraft world saves

---

## 1. Project Scope

**What it does:**
- Converts narrow-gauge tracks, bogeys, and buffers to standard-gauge equivalents
- Updates train/contraption NBT to reference new block IDs
- Preserves track graphs, train positions, and contraption state
- Provides transactional backup/rollback per region file

**What it does NOT do:**
- No runtime mod/plugin; standalone offline tool
- No automatic layout adjustments (curves remain as-is)
- No graphical UI (CLI-driven workflow)
- No multi-world batch processing (one world at a time)

---

## 2. Technology Stack

**Primary (Recommended):**
- **Language:** Java 17+
- **Build:** Gradle 8.x
- **NBT Library:** `net.querz:NBT:6.1` (or `prismarine-nbt` if TypeScript)
- **Testing:** JUnit 5 + AssertJ
- **I/O:** `java.nio.file` for region files, `java.util.zip` for backup

**Alternative (TypeScript):**
- Node.js 18+ + `prismarine-nbt` + Vitest

---

## 3. High-Level Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                      Rail Converter CLI                      │
└─────────────────────────────────────────────────────────────┘
                              │
              ┌───────────────┴───────────────┐
              ▼                               ▼
     ┌─────────────────┐           ┌─────────────────┐
     │  WorldValidator  │           │  BackupManager  │
     └─────────────────┘           └─────────────────┘
                              │
              ┌───────────────┴───────────────┐
              ▼                               ▼
     ┌─────────────────┐           ┌─────────────────┐
     │  WorldScanner    │           │ RegionProcessor │
     └─────────────────┘           └─────────────────┘
              │                               │
              ▼                               ▼
     ┌─────────────────┐           ┌─────────────────┐
     │ConversionPlanner │           │  NBTProcessor   │
     └─────────────────┘           └─────────────────┘
              │                               │
              └───────────────┬───────────────┘
                              ▼
                   ┌─────────────────────┐
                   │ ConversionExecutor  │
                   └─────────────────────┘
                              │
              ┌───────────────┴───────────────┐
              ▼                               ▼
     ┌─────────────────┐           ┌─────────────────┐
     │ValidationEngine │           │  Rollback Flow  │
     └─────────────────┘           └─────────────────┘
```

---

## 4. Conversion Pipeline (6 Stages)

1. **Pre-flight Validation**  
   - Check world format (DataVersion 3465+)
   - Verify no active server lock
   - Confirm backup space available

2. **World Scanning**  
   - Enumerate all narrow-gauge blocks, entities, track graphs
   - Build dependency graph (track → bogey → train)
   - Estimate conversion scope

3. **Conversion Planning**  
   - Resolve material mappings (`railways:oak_narrow` → `railways:oak`)
   - Order operations by dependency (tracks before bogeys before trains)
   - Flag `GAMEPLAY_WARNING` for tight curves

4. **Backup Creation**  
   - Per-region transactional backup (`.bak` files)
   - Store original `level.dat`, `create_tracks.dat`

5. **Conversion Execution**  
   - Process region files atomically (backup → modify → verify)
   - Update track BEs, bogey BEs, buffer BEs, train NBT, contraption palettes
   - Fail-fast on any NBT corruption

6. **Post-conversion Validation**  
   - Verify track graph integrity
   - Check train bogey type consistency
   - Report `GAMEPLAY_WARNING` items requiring manual review

---

## 5. Data Flow

```
Input: world save directory
  ↓
WorldValidator → check format & locks
  ↓
WorldScanner → find narrow blocks in region/*.mca + data/*.dat
  ↓
ConversionPlanner → build material map + dependency order
  ↓
BackupManager → create .bak files
  ↓
RegionProcessor → for each region:
    ↓
    NBTProcessor → update block entities & palettes
    ↓
    write updated region (atomic rename)
  ↓
TrackGraphProcessor → update create_tracks.dat
  ↓
ValidationEngine → integrity checks
  ↓
Output: converted world + backup/ directory
```

---

## 6. Key Design Decisions

| Decision | Rationale |
|----------|-----------|
| **Offline tool** | Avoids mod compatibility issues; full NBT access |
| **Per-region transactions** | Limits blast radius; enables selective rollback |
| **Fail-fast validation** | Prevents partial corruption; easier debugging |
| **No auto curve fix** | Gameplay-critical; requires player decision |
| **Standalone JAR** | No Minecraft runtime dependency |

---

## 7. Supported Conversion Types

| Source (Narrow) | Target (Standard) |
|-----------------|-------------------|
| `railways:track_oak_narrow` | `railways:track_oak` |
| `railways:narrow_small_bogey` | `create:small_bogey` |
| `railways:narrow_scotch_bogey` | `create:small_bogey` |
| `railways:narrow_double_scotch_bogey` | `create:large_bogey` |
| `railways:buffer_narrow` | `railways:buffer` |
| All 19 narrow track materials | Corresponding standard materials |

---

## 8. Non-Goals

- No GUI (CLI only)
- No server plugin mode
- No real-time conversion (world must be offline)
- No automatic chunk regeneration
- No cross-dimension batch operations (handle per-dimension)

---

## 9. References

- `REVERSE_ENGGINEERING.md` — Bytecode audit & NBT schema
- `docs/architecture/02-modules.md` — Module detail
- `docs/architecture/04-conversion-pipeline.md` — Pipeline stages
