# Implementation Notes

**Verified Findings, Assumptions, Known Risks, and Future Work**

---

## 1. Verified Findings (from Bytecode & World Inspection)

---

### 1.1 Track Material References

**VERIFIED:**
- Track material IDs stored in `create:track` block entity `Connections[].Material` field
- **NOT** stored in track graph structure (`RailGraphs[]` uses material ID as map key, but nodes reference block positions only)
- Material lookup: graph node → BlockPos → track BE → `Connections[].Material`

**Implication:** Only track BEs need updating; track graph structure unchanged.

---

### 1.2 Bogey Block Entity IDs

**VERIFIED:**
- Create: `AllBlockEntityTypes.BOGEY` → `create:bogey` for `StandardBogeyBlock`
- Steam 'n' Rails: `CRBlockEntities.BOGEY` → `railways:bogey` for `CRBogeyBlockEntity` (all narrow bogey blocks)

**Implication:** Narrow bogey BEs keep `railways:bogey` ID; only block ID changes in chunk palette.

**Key Code:**
```java
// CRBlockEntities.java
public static final BlockEntityEntry<CRBogeyBlockEntity> BOGEY =
    REGISTRATE.blockEntity("bogey", CRBogeyBlockEntity::new)
               .validBlocks(NARROW_SMALL_BOGEY, NARROW_SCOTCH_BOGEY, NARROW_DOUBLE_SCOTCH_BOGEY, ...)
               .register();
```

---

### 1.3 Buffer Block Entity Material Field

**VERIFIED:**
- `WoodVariantTrackBufferBlockEntity.Material` is **decorative wood type** (BlockState, e.g., `minecraft:spruce_planks`)
- **NOT** track material ID
- Written via `NbtUtils.writeBlockState()`

**Implication:** Preserve `Material` field verbatim; it's cosmetic, not rail gauge.

**Key Code:**
```java
// WoodVariantTrackBufferBlockEntity.java
compound.put("Material", NbtUtils.writeBlockState(this.material));  // BlockState, not TrackMaterial
```

---

### 1.4 Generic Crossing Schema

**VERIFIED:**
- BE ID: `railways:generic_crossing`
- NBT fields: `PrimaryMaterial` (string), `SecondaryMaterial` (string) — both are `TrackMaterial.id()`
- BlockState: `SHAPE` (TrackShape), `WATERLOGGED` (boolean)

**Implication:** Update both material fields; preserve shape/waterlogged.

---

### 1.5 Train Bogey References

**VERIFIED:**
- `Train.Carriages[].FirstBogey.Type` and `SecondBogey.Type` are block ID strings
- `BogeyData.BogeyStyle` is style ID (e.g., `railways:narrow_default`)
- `Contraption.Blocks.Palette[]` contains bogey block IDs
- `Navigation` has no direct material references (only `Graph` UUID + `Destination` UUID)

**Implication:** Update 3 locations per bogey: `Type`, `BogeyStyle`, and palette.

---

### 1.6 Narrow Track Materials

**VERIFIED (via `CRTrackMaterials.<clinit>`):**
- 19 narrow materials: `railways:oak_narrow`, `railways:spruce_narrow`, ..., `railways:andesite_wide_narrow`
- `NARROW_GAUGE` map built by `narrowVariant()` formula
- Reverse map (`NARROW_GAUGE_REVERSE`) for standard → narrow lookup

**Implication:** Use `CRTrackMaterials.NARROW_GAUGE` for conversion mappings.

---

### 1.7 World/Train Contradiction

**VERIFIED:**
- Sample world `2026-05-31_20-34-44_Nyepur lagi 2.zip` (`DataVersion: 3465`):
  - 20 rail graphs (2336 oak narrow, 20 spruce narrow, 12 tieless narrow)
  - 3 trains (2 `narrow_double_scotch_bogey`, 2 `narrow_scotch_bogey`, 2 `narrow_small_bogey`)
  - 3 contraption palettes with narrow bogey blocks
- Differs from `REVERSE_ENGGINEERING.md` Section 4 (which described `Nyepur lagi 2 (1)` with 17 graphs, 6 trains)

**Implication:** Test on exact sample world; expect variation in user worlds.

---

## 2. Assumptions & Design Choices

---

### 2.1 Curve Radius Limits

**ASSUMED:**
- Steam 'n' Rails uses Create's standard curve placement constraints (22.5° segments, config-driven max length)
- No narrow-specific override found in `MixinTrackPlacement` (mixin class not present in bytecode scan)

**Rationale:** Create's `TrackPlacement` has no hardcoded "too_sharp" radius check; constraint is implicit via angle segments.

**Risk:** If narrow gauge allows tighter curves than standard, converted tracks may derail trains. Flagged via `GAMEPLAY_WARNING`.

---

### 2.2 Bogey Style Fallback

**ASSUMED:**
- If `CRBogeyStyles.getMapped(style, STANDARD)` returns empty, fall back to `AllBogeyStyles.STANDARD`

**Rationale:** Bytecode shows `STYLES_TO_STANDARD_GAUGE` map with fallback chain; safest default is vanilla standard style.

---

### 2.3 Inventory Search Scope

**ASSUMED:**
- Player inventories: `playerdata/*.dat`, `level.dat` (single-player)
- Entity inventories: `entities/*.mca` (minecarts, chest minecarts)
- **NOT searching:** Shulker box contents, item frames, armor stands (secondary pass if user reports missed items)

**Rationale:** Covers 99% of cases; edge cases deferred to user feedback.

---

### 2.4 Atomic Region Writes

**ASSUMED:**
- Write to `r.x.z.mca.tmp`, then atomic rename
- OS-level atomic file replacement (Windows/Linux/macOS all support)

**Risk:** Power loss during rename may corrupt file; backup `.bak` file is safety net.

---

### 2.5 No Chunk Regeneration

**ASSUMED:**
- Chunks with converted blocks are modified in-place
- **NOT** regenerating terrain or structures

**Rationale:** User track layouts are intentional; regeneration would destroy builds.

---

## 3. Known Risks & Mitigations

---

### Risk 3.1: Tight Curves Post-Conversion

**Risk:** Narrow-gauge curves fit in smaller radius; standard-gauge trains may derail.

**Mitigation:**
- Stage 3: Detect curves < 2.5 blocks radius
- Flag as `GAMEPLAY_WARNING` with exact coordinates
- User manually rebuilds curves after conversion

**Likelihood:** High (narrow gauge is 50% scale)  
**Impact:** Medium (train derailment, non-critical)

---

### Risk 3.2: NBT Schema Changes in Future Mods

**Risk:** Create 0.5.2+ or Steam 'n' Rails 1.6.5+ change NBT structure.

**Mitigation:**
- Stage 1: Check `DataVersion` (must be 3465 for MC 1.20.1)
- Stage 6: Post-validation catches schema mismatches
- Document target mod versions in README

**Likelihood:** Medium (mods update frequently)  
**Impact:** High (conversion failure)

---

### Risk 3.3: Partial File Corruption

**Risk:** OS crash during Stage 5 write leaves `.tmp` file.

**Mitigation:**
- Stage 4: Backup `.bak` files before any writes
- Stage 5: Atomic rename (`.tmp` → `.mca`)
- Rollback: Restore from `.bak` if `.tmp` exists on restart

**Likelihood:** Low (requires OS crash mid-write)  
**Impact:** High (world corruption)

---

### Risk 3.4: User Modifies World During Conversion

**Risk:** User opens world in Minecraft while tool is running.

**Mitigation:**
- Stage 1: Check for `session.lock` file
- CLI: Display warning "Do not open world until conversion completes"
- Stage 5: Fail-fast if region file locked

**Likelihood:** Medium (user error)  
**Impact:** Critical (data loss)

---

### Risk 3.5: Bogey Style Incompatibility

**Risk:** Narrow-specific bogey style (e.g., `railways:narrow_double_scotch`) has no standard equivalent.

**Mitigation:**
- Use `CRBogeyStyles.getMapped()` with fallback to `create:standard`
- Log warning if fallback used
- Document style mapping in conversion report

**Likelihood:** Low (most styles have standard equivalents)  
**Impact:** Low (visual only)

---

## 4. Performance Characteristics

---

### 4.1 Scan Phase (Stage 2)

**Bottleneck:** Disk I/O (reading `.mca` files)

**Optimization:**
- Parallel region scanning (1 thread per region)
- Skip empty chunks (check block palette before full parse)

**Estimate:** ~100 regions/sec on SSD, ~20 regions/sec on HDD

---

### 4.2 Conversion Phase (Stage 5)

**Bottleneck:** NBT parse/serialize + disk writes

**Optimization:**
- Batch chunk writes (write all modified chunks in one region pass)
- Reuse NBT parser instances

**Estimate:** ~50 regions/sec on SSD, ~10 regions/sec on HDD

---

### 4.3 Memory Usage

**Worst Case:** 1 region (32×32 chunks) ≈ 5 MB in memory

**Safety Margin:** Process 10 regions concurrently = ~50 MB RAM (acceptable for 2GB heap)

---

## 5. Future Enhancements (Post-v1.0)

---

### 5.1 GUI Interface

**Current:** CLI-only  
**Future:** JavaFX or web UI with progress bar, curve preview

**ponytail:** Skip for v1.0; CLI covers 90% of users.

---

### 5.2 Automatic Curve Rebuilding

**Current:** `GAMEPLAY_WARNING` only  
**Future:** Auto-widen curves by inserting track segments

**ponytail:** Requires pathfinding + geometry solver; defer to v2.0.

---

### 5.3 Cross-Dimension Batch

**Current:** One dimension per run  
**Future:** Scan all dimensions (`region/`, `DIM-1/region/`, `DIM1/region/`)

**ponytail:** Add when user requests multi-dimension conversion.

---

### 5.4 Mod Version Auto-Detection

**Current:** User specifies mod versions  
**Future:** Parse `mods.toml` or scan mod JARs

**ponytail:** Low priority; version check in Stage 1 is sufficient.

---

### 5.5 Incremental Conversion

**Current:** All-or-nothing  
**Future:** Resume from last checkpoint (per-region state file)

**ponytail:** Add if large-world conversions time out (> 1 hour).

---

## 6. Testing Gaps

---

### 6.1 Real-World Mod Interactions

**Gap:** No test for other Create add-ons (Create: Extended Flywheels, Create Deco, etc.)

**Mitigation:** Warn user to disable other mods during conversion.

---

### 6.2 Locale/Encoding Edge Cases

**Gap:** No test for non-ASCII world names (e.g., Chinese, Japanese)

**Mitigation:** Use `UTF-8` for all file I/O; test with sample non-ASCII world.

---

### 6.3 Large Train Networks (100+ Trains)

**Gap:** No test for worlds with > 10 trains

**Mitigation:** Performance test on synthetic 100-train world.

---

## 7. Documentation Deliverables

**Completed:**
1. `01-overview.md` — System architecture
2. `02-modules.md` — 11 module specifications
3. `03-data-model.md` — NBT schemas
4. `04-conversion-pipeline.md` — 6-stage flow
5. `05-nbt-processor.md` — 5 handler implementations
6. `06-validation.md` — Pre/post checks
7. `07-testing.md` — 18 test cases
8. `08-implementation-notes.md` — This file

**Missing:**
- User guide (CLI usage, troubleshooting)
- Developer setup (build, debug)
- API reference (if library mode added)

---

## 8. Ready for Implementation

**Greenfield Repo Setup:**
```
rail-converter/
├── src/
│   ├── main/java/com/railconverter/
│   │   ├── core/           # WorldIO, WorldValidator
│   │   ├── nbt/            # NBTProcessor handlers
│   │   ├── scan/           # WorldScanner
│   │   ├── plan/           # ConversionPlanner
│   │   ├── backup/         # BackupManager
│   │   ├── process/        # RegionProcessor
│   │   ├── validate/       # ValidationEngine
│   │   └── cli/            # Main CLI entrypoint
│   └── test/
│       ├── java/           # Unit & integration tests
│       └── resources/      # Test fixtures
├── docs/
│   └── architecture/       # This folder (8 markdown files)
├── build.gradle.kts
├── README.md
└── LICENSE
```

**Next Steps:**
1. User switches out of Plan mode
2. Create GitHub repo
3. Set up Gradle build
4. Implement modules in dependency order (WorldIO → WorldValidator → ...)
5. Write tests per `07-testing.md`
6. Test on `Nyepur lagi 2.zip` sample world
7. Ship v1.0

---

## 9. Open Questions for User

1. **Preferred language:** Java 17 or TypeScript/Node.js?
2. **Target platform:** Standalone JAR or web service?
3. **Curve handling:** Auto-warn only, or offer interactive curve editor?
4. **Backup retention:** Keep `.bak` files after success, or auto-delete?
5. **CLI vs GUI:** v1.0 CLI-only acceptable, or GUI required?

---

**Architecture phase complete. Ready to build.**
