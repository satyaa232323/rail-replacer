# System Overview — Rail Converter

**Project:** Narrow-to-Standard Gauge Converter for Minecraft 1.20.1 (Create 0.5.1 + Steam 'n' Rails 1.6.4)  
**Version:** 1.0.0  
**Last Updated:** 2026-12-05

---

## Purpose

Convert Minecraft world saves from Steam 'n' Rails narrow-gauge rail infrastructure to standard-gauge, preserving trains, contraptions, track geometry, and player inventories. Architecture-only phase; no implementation.

---

## Architecture Type

**Greenfield standalone tool** — New repository, independent of Minecraft runtime. Operates on world save files offline.

---

## Conversion Scope

| Entity | Conversion | Scope |
|---|---|---|
| Track blocks | `railways:track_oak_narrow` → `railways:track_oak` | All 3 gauges (oak/spruce/tieless) |
| Track materials | `railways:oak_narrow` → `railways:oak` in BE/graph NBT | String ID replacement |
| Buffers | `railways:buffer_narrow` → `railways:buffer` | Block + style property |
| Bogeys (blocks) | `railways:narrow_*_bogey` → `create:*_bogey` | 3 narrow types → 2 standard |
| Bogey BE | `id: railways:bogey` → `id: create:bogey` | BlockEntity ID change |
| Bogey styles | `railways:narrow_default` → `create:standard` | Train/contraption NBT |
| Generic crossing | `PrimaryMaterial`/`SecondaryMaterial` IDs | String replacement in BE |
| Trains | Bogey type/style in `Carriages[]` | NBT rewrite |
| Items | Narrow items → standard equivalents | Inventories, entities, player data |

**Out of scope:** Monorail, wide-gauge, phantom tracks, casing/girder (preserved as-is).

---

## Pipeline Stages

```
┌─────────────────┐
│ 1. Load & Parse │  WorldIO, NBTProcessor
└────────┬────────┘
         │
┌────────▼────────┐
│ 2. Scan & Index │  WorldScanner, ConversionRegistry
└────────┬────────┘
         │
┌────────▼────────┐
│ 3. Plan         │  DependencyResolver, ConversionPlanner
└────────┬────────┘
         │
┌────────▼────────┐
│ 4. Backup       │  BackupManager (per-file transactional)
└────────┬────────┘
         │
┌────────▼────────┐
│ 5. Execute      │  RegionProcessor, TrackGraphProcessor,
│                 │  BogeyProcessor, TrainProcessor
└────────┬────────┘
         │
┌────────▼────────┐
│ 6. Validate     │  ValidationEngine (post-conversion)
└─────────────────┘
```

**Fail-fast:** Any error in stages 1-3 aborts before backup. Stage 4 error aborts before writes. Stage 5 error triggers per-file rollback. Stage 6 issues `GAMEPLAY_WARNING` for curve radius violations (non-fatal).

---

## Module Architecture (11 Modules)

| Module | Responsibility |
|---|---|
| **WorldIO** | Load/save world files (region, DAT, entities) |
| **WorldValidator** | Pre-conversion structural checks (world version, mod presence) |
| **NBTProcessor** | Parse/serialize NBT (gzip/zlib, net.querz or prismarine-nbt) |
| **WorldScanner** | Index all narrow-gauge entities (blocks, BEs, trains, items) |
| **ConversionRegistry** | Mapping tables (material, block, style, item IDs) |
| **DependencyResolver** | Detect train ↔ track dependencies, enforce complete conversions |
| **ConversionPlanner** | Build execution plan (file order, selective scope) |
| **BackupManager** | Per-file `.backup` creation + atomic write + rollback |
| **RegionProcessor** | Convert region/entity MCA (palette, block_entities, Items[]) |
| **TrackGraphProcessor** | Convert `create_tracks.dat` (RailGraphs, edge materials) |
| **BogeyProcessor** | Convert bogey blocks + BE IDs |
| **TrainProcessor** | Convert Train bogeys (Type, BogeyStyle) |
| **ConversionExecutor** | Orchestrate stages 4-5 |
| **ValidationEngine** | Post-conversion checks (curve radius, train compatibility) |

---

## Tech Stack Recommendation

### Primary: Java 17+

**Rationale:** Native Minecraft NBT compatibility, existing mod inspection tooling (`javap`), direct `.mca` handling.

**Dependencies:**
- `net.querz:nbt` 6.1+ — NBT parsing (proven in `Nyepur lagi 2.zip` audit)
- JUnit 5 — Testing
- Gradle — Build

**Structure:**
```
rail-converter/
├── src/main/java/com/converter/
│   ├── world/        # WorldIO, WorldScanner
│   ├── nbt/          # NBTProcessor
│   ├── registry/     # ConversionRegistry
│   ├── planner/      # DependencyResolver, ConversionPlanner
│   ├── backup/       # BackupManager
│   ├── processor/    # Region/Graph/Bogey/Train processors
│   ├── executor/     # ConversionExecutor
│   └── validator/    # WorldValidator, ValidationEngine
├── src/test/java/
└── build.gradle
```

### Alternative: TypeScript + Node.js 20+

**Dependencies:**
- `prismarine-nbt` — NBT parsing
- `prismarine-chunk` — MCA handling
- Vitest — Testing

**Use when:** Greenfield team prefers JS ecosystem, CI/DevOps already Node-based.

---

## Data Volume Estimates

Based on `Nyepur lagi 2.zip` (1071 entries, 3 trains, 20 rail graphs):

| File Type | Count | Narrow Hits | Conversion Load |
|---|---|---|---|
| `region/*.mca` | ~50 | 1364 blocks, 428 BEs | Medium (palette + BE edits) |
| `entities/*.mca` | ~10 | 1 item entity | Low |
| `create_tracks.dat` | 1 | 2368 edge materials | High (graph rewrite) |
| `level.dat` | 1 | Player inventory | Low |
| `playerdata/*.dat` | 1-5 | Player inventory | Low |

**Estimated runtime:** <30s for typical world (single-threaded). Parallelization not critical for MVP.

---

## Key Design Decisions

1. **Offline tool** — Avoids Fabric/mod loader complexity, safer for user data.
2. **Per-file transactional backup** — `.backup` files enable granular rollback; atomic write prevents corruption.
3. **Fail-fast validation** — Abort early if world version mismatch, missing dependencies, or incomplete train conversion.
4. **Selective conversion** — CLI flags allow material-specific scope (e.g., oak-only).
5. **Curve radius as warning** — Existing tight narrow curves exceed standard placement limits but remain valid post-conversion; flag as `GAMEPLAY_WARNING` (non-fatal).

---

## Security & Safety

- **Read-only audit mode** — Dry-run flag produces conversion report without writes.
- **Backup verification** — Compare `.backup` checksums before rollback.
- **No network access** — Tool operates entirely on local filesystem.
- **Input validation** — Reject worlds with `DataVersion < 3465` (MC 1.20.1 minimum).

---

## Success Criteria

1. All narrow-gauge blocks/items converted to standard equivalents.
2. Trains operational on standard tracks (no `railways$isIncompatible` failures).
3. Zero data loss (track geometry, train positions, contraptions, inventories preserved).
4. Rollback recovers pre-conversion state on failure.
5. 18 test cases pass (see `07-testing-plan.md`).

---

## Next Steps

1. Review `02-data-model.md` for NBT schemas.
2. Review `03-conversion-rules.md` for ID mapping tables.
3. Implement `WorldIO` + `NBTProcessor` (foundation layer).
4. Build test harness with synthetic world samples.
