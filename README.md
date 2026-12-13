# Rail Converter MVP

**Version:** 1.0.0-MVP  
**Purpose:** Convert Minecraft world saves from narrow-gauge to standard-gauge rail infrastructure

## Quick Start

### Build
```bash
./gradlew build
```

### Run
```bash
java -jar build/libs/rail-converter-1.0.0-MVP.jar "path/to/world"
```

### Test
```bash
./gradlew test
```

## MVP Features (Implemented)

✅ **Foundation Layer**
- `WorldIO` — Load/save world files, atomic writes, backups
- `NBTProcessor` — Parse/serialize NBT with net.querz library
- `WorldValidator` — Pre-conversion validation (DataVersion, file structure)

✅ **Registry**
- `ConversionRegistry` — All 16 materials, 18 blocks, 2 bogey styles mapped
- Material/block/style ID conversions
- Narrow ID detection

✅ **Region Processor**
- Convert track block palette (narrow → standard)
- Convert track BlockEntity materials (`Connections[].Material`)
- Convert bogey BlockEntity ID (`railways:bogey` → `create:bogey`) + style
- Convert buffer blockstate properties (`style="mono"` → `"standard"`)
- Convert generic crossing materials

✅ **Conversion Executor**
- Pre-conversion validation
- Per-file backup (`.backup` files)
- Region file conversion pipeline
- Rollback on failure
- Progress logging

## Architecture

```
src/main/java/com/railconverter/
├── Main.java                    # CLI entry point
├── registry/
│   └── ConversionRegistry.java  # ID mappings
├── nbt/
│   └── NBTProcessor.java        # NBT parsing
├── world/
│   ├── WorldIO.java             # File I/O
│   └── WorldContext.java        # World paths
├── validator/
│   ├── WorldValidator.java      # Pre-checks
│   └── ValidationResult.java    # Validation output
├── processor/
│   └── RegionProcessor.java     # Region conversion
└── executor/
    └── ConversionExecutor.java  # Pipeline orchestration
```

## Example Output

```
16:38:34.123 [main] INFO  com.railconverter.Main - Rail Converter MVP v1.0.0
16:38:34.124 [main] INFO  com.railconverter.Main - Converting world: /path/to/world
16:38:34.234 [main] INFO  com.railconverter.registry.ConversionRegistry - Registry initialized: 16 materials, 18 blocks, 2 styles
16:38:34.345 [main] INFO  com.railconverter.world.WorldIO - Loading world from: /path/to/world
16:38:34.456 [main] INFO  com.railconverter.executor.ConversionExecutor - === Starting Conversion ===
16:38:34.567 [main] INFO  com.railconverter.executor.ConversionExecutor - Validating world...
16:38:34.678 [main] INFO  com.railconverter.validator.WorldValidator - World DataVersion: 3465
16:38:34.789 [main] INFO  com.railconverter.validator.WorldValidator - Validation result: PASSED (0 errors, 0 warnings)
16:38:34.890 [main] INFO  com.railconverter.executor.ConversionExecutor - Converting region files...
16:38:34.901 [main] INFO  com.railconverter.world.WorldIO - Found 50 region files
16:38:35.012 [main] INFO  com.railconverter.executor.ConversionExecutor - Processing [1/50]: r.0.-1.mca
16:38:35.123 [main] INFO  com.railconverter.world.WorldIO - Backup created: r.0.-1.mca.backup
16:38:35.234 [main] INFO  com.railconverter.executor.ConversionExecutor -   Converted: 12 blocks, 24 materials
...
16:38:42.345 [main] INFO  com.railconverter.executor.ConversionExecutor - === Conversion Complete ===
16:38:42.456 [main] INFO  com.railconverter.executor.ConversionExecutor - Total: 1364 blocks, 2368 materials converted
16:38:42.567 [main] INFO  com.railconverter.executor.ConversionExecutor - Backups preserved as *.backup files
16:38:42.678 [main] INFO  com.railconverter.Main - Conversion completed successfully
```

## What Works

1. **Track blocks** — Converts `railways:track_oak_narrow` → `railways:track_oak` in chunk palette
2. **Track materials** — Converts `railways:oak_narrow` → `railways:oak` in track BlockEntity connections
3. **Buffers** — Converts block ID + style property (`mono` → `standard`)
4. **Bogeys** — Converts BE ID (`railways:bogey` → `create:bogey`) and style
5. **Generic crossings** — Converts both `PrimaryMaterial` and `SecondaryMaterial`
6. **Backups** — Creates `.backup` files before modification
7. **Rollback** — Restores from backups on failure

## What's Not Yet Implemented (Future)

- Train conversion (`create_tracks.dat` → `Trains[].Carriages[].FirstBogey`)
- Rail graph conversion (`create_tracks.dat` → `RailGraphs[].Nodes[].Connections[].EdgeData.Material`)
- Player inventory conversion (`level.dat`, `playerdata/*.dat`)
- Item entity conversion (`entities/*.mca`)
- Post-conversion validation (verify no narrow IDs remain)
- Curve radius warnings
- Selective material conversion
- CLI commands (scan, rollback, cleanup)

## Technical Notes

- **Java 17+** required (uses `java.nio.file.StandardCopyOption.ATOMIC_MOVE`)
- **net.querz:NBT 6.1** for NBT parsing and MCA file handling
- **SLF4J + Logback** for logging
- **JUnit 5** for testing

## Safety

- **Never modifies files in-place** — All writes go through atomic temp file + rename
- **Creates `.backup` files** before any modification
- **Rolls back on failure** — Restores backups if conversion fails
- **Fail-fast validation** — Checks world version before any changes

## Limitations

- MVP only converts region files (not global data or player data yet)
- Trains will be inoperable until `create_tracks.dat` conversion implemented
- No selective material conversion (converts all narrow-gauge)
- No dry-run scan mode yet

## Next Steps for Full Implementation

1. Implement `TrackGraphProcessor` for `create_tracks.dat` conversion
2. Implement `TrainProcessor` for train bogey conversion
3. Add player inventory conversion
4. Add post-conversion validation
5. Add CLI commands (scan, selective conversion)
6. Add full test suite (18 test cases)

## License

See project root for license information.
