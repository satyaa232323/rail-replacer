# Deployment Guide — CLI Usage & Troubleshooting

**Version:** 1.0.0  
**Target Users:** Minecraft world administrators, modpack developers

---

## Prerequisites

### System Requirements

| Component | Requirement |
|---|---|
| **Java** | 17+ (verify: `java -version`) |
| **Disk Space** | 2× world size (original + backups) |
| **RAM** | 2 GB minimum, 4 GB recommended |
| **OS** | Windows, macOS, Linux (filesystem with atomic rename support) |

### Pre-Conversion Checklist

- [ ] **Backup world** — Copy entire world folder manually before running tool
- [ ] **Stop Minecraft server** — World must not be open during conversion
- [ ] **Check disk space** — Run `df -h` (Linux/macOS) or check Properties (Windows)
- [ ] **Close other tools** — No NBT editors, file explorers viewing world files
- [ ] **Verify world version** — MC 1.20.1 (DataVersion 3465)

---

## Installation

### Option 1: Pre-built JAR (Recommended)

```bash
# Download latest release
wget https://github.com/username/rail-converter/releases/download/v1.0.0/rail-converter.jar

# Verify checksum
sha256sum rail-converter.jar
# Compare with release notes

# Make executable (optional, for convenience)
chmod +x rail-converter.jar
```

### Option 2: Build from Source

```bash
# Clone repository
git clone https://github.com/username/rail-converter.git
cd rail-converter

# Build with Gradle
./gradlew build

# JAR located at: build/libs/rail-converter-1.0.0.jar
```

---

## Basic Usage

### Command Structure

```bash
java -jar rail-converter.jar <command> [options]
```

---

## Commands

### 1. Scan (Dry Run)

**Purpose:** Inspect world for narrow-gauge entities without making changes.

```bash
java -jar rail-converter.jar scan --world "path/to/world"
```

**Output:**
```
Scanning world: MyWorld
DataVersion: 3465 (MC 1.20.1)

Narrow-gauge entities found:
  Tracks:
    railways:track_oak_narrow: 1364 blocks
    railways:track_spruce_narrow: 5 blocks
    railways:track_tieless_narrow: 3 blocks
  
  Buffers:
    railways:buffer_narrow: 12 blocks
  
  Bogeys:
    railways:narrow_small_bogey: 2 blocks
    railways:narrow_scotch_bogey: 1 block
  
  Rail Graph:
    railways:oak_narrow: 2336 edges
    railways:spruce_narrow: 20 edges
    railways:tieless_narrow: 12 edges
  
  Trains:
    Train f8e3d2c1-... (Unnamed Train): 2 narrow bogeys
    Train a1b2c3d4-... (Express Line): 4 narrow bogeys

Estimated changes: 1384 blocks, 2368 edges, 2 trains

Run 'convert' command to proceed with conversion.
```

**Options:**
- `--world <path>` — World folder path (required)
- `--json` — Output JSON format for scripting

---

### 2. Convert (Full Conversion)

**Purpose:** Convert all narrow-gauge entities to standard gauge.

```bash
java -jar rail-converter.jar convert --world "path/to/world"
```

**Interactive Flow:**
```
Rail Converter v1.0.0
Converting: MyWorld

Pre-conversion checks:
  ✓ World format valid (DataVersion: 3465)
  ✓ Create data present
  ✓ Disk space sufficient (2.5 GB required, 10 GB available)
  ✓ No lock file found

Scan results:
  → 1384 narrow blocks
  → 2368 narrow materials in graph
  → 2 trains with narrow bogeys

Conversion plan:
  Files to modify:
    region/*.mca: 50 files
    data/create_tracks.dat
    level.dat
    playerdata/uuid.dat
  
  Backups will be created: 52 files

WARNING: This operation will modify your world save.
Type 'yes' to continue, or Ctrl+C to cancel: yes

Starting conversion...
  [1/52] Backing up region/r.0.-1.mca... done
  [1/52] Converting region/r.0.-1.mca... done (12 blocks, 24 edges)
  [2/52] Backing up region/r.0.0.mca... done
  [2/52] Converting region/r.0.0.mca... done (8 blocks, 16 edges)
  ...
  [51/52] Converting data/create_tracks.dat... done (2368 edges, 2 trains)
  [52/52] Converting level.dat... done (1 item)

Conversion complete in 8.3 seconds.

Post-conversion validation:
  ✓ No narrow IDs remain
  ✓ All materials standard gauge
  ✓ All trains compatible
  ⚠ 2 curves exceed standard placement limit (see warnings below)

Warnings:
  GAMEPLAY_WARNING: Tight curve at world spawn (0, 64, 0)
    Angle: 15.3° (standard minimum: 22.5°)
    Impact: Existing curve remains valid but cannot be manually rebuilt.
  
  GAMEPLAY_WARNING: Tight curve near station (512, 70, -128)
    Angle: 18.7° (standard minimum: 22.5°)

Cleaning up backups...
  → Removed 52 backup files

SUCCESS: World converted to standard gauge.
Backups preserved in world folder (*.backup files).
```

**Options:**
- `--world <path>` — World folder path (required)
- `--no-cleanup` — Keep `.backup` files after success
- `--force` — Skip confirmation prompt (use with caution)

---

### 3. Selective Conversion

**Purpose:** Convert only specific materials (e.g., oak only).

```bash
java -jar rail-converter.jar convert --world "path/to/world" \
  --materials "railways:oak_narrow,railways:spruce_narrow"
```

**Output:**
```
Selective conversion: oak_narrow, spruce_narrow

Dependency check:
  ✓ Train f8e3d2c1-... uses oak_narrow → included in scope
  ✓ No trains depend on excluded materials

Conversion plan:
  Materials in scope: 2
  Blocks to convert: 1369
  Trains to convert: 1
  
Proceeding with selective conversion...
```

**Options:**
- `--materials <list>` — Comma-separated material IDs
- `--exclude-trains` — Convert tracks only (requires no train dependencies)

---

### 4. Rollback (Manual Recovery)

**Purpose:** Restore world from `.backup` files if something goes wrong.

```bash
java -jar rail-converter.jar rollback --world "path/to/world"
```

**Output:**
```
Rollback: MyWorld

Found backups:
  region/*.mca.backup: 50 files
  data/create_tracks.dat.backup
  level.dat.backup
  playerdata/uuid.dat.backup

WARNING: This will restore world to pre-conversion state.
Current files will be overwritten.
Type 'yes' to continue: yes

Restoring files...
  [1/52] region/r.0.-1.mca... restored
  [2/52] region/r.0.0.mca... restored
  ...
  [52/52] level.dat... restored

Rollback complete.
Backups preserved for safety (*.backup files).
```

---

### 5. Cleanup (Remove Backups)

**Purpose:** Delete `.backup` files after confirming conversion success.

```bash
java -jar rail-converter.jar cleanup --world "path/to/world"
```

**Output:**
```
Found 52 backup files in: MyWorld

Delete all backups? (Type 'yes' to confirm): yes

Deleted: region/r.0.-1.mca.backup
Deleted: region/r.0.0.mca.backup
...
Deleted: level.dat.backup

Cleanup complete. 52 files removed.
```

**Options:**
- `--dry-run` — List backups without deleting

---

## Advanced Options

### Logging

```bash
# Enable debug logging
java -jar rail-converter.jar convert --world "path/to/world" --debug

# Save log to file
java -jar rail-converter.jar convert --world "path/to/world" --log-file conversion.log
```

### Performance Tuning

```bash
# Increase heap size for large worlds
java -Xmx4G -jar rail-converter.jar convert --world "path/to/world"

# Parallel processing (experimental)
java -jar rail-converter.jar convert --world "path/to/world" --parallel
```

---

## Troubleshooting

### Error: "DataVersion 3218 < 3465 (MC 1.20.1 required)"

**Cause:** World created in MC 1.19.4 or earlier.  
**Solution:** Update world to MC 1.20.1 in vanilla Minecraft before conversion.

```bash
# Steps:
1. Open world in MC 1.20.1 vanilla
2. Wait for world upgrade
3. Save and exit
4. Run converter
```

---

### Error: "data/create_tracks.dat not found"

**Cause:** Create mod data missing (world never had Create installed).  
**Solution:** Verify world has Create mod data. Run scan to confirm.

```bash
# Check if Create data exists
ls -la "path/to/world/data/create_tracks.dat"

# If missing, world may not have narrow-gauge entities
java -jar rail-converter.jar scan --world "path/to/world"
```

---

### Error: "Insufficient disk space. Required: 1.2 GB, Available: 500 MB"

**Cause:** Not enough space for backups.  
**Solution:** Free up disk space or move world to larger drive.

```bash
# Check disk space
df -h

# Move world to larger drive
mv "path/to/world" "/mnt/larger-drive/world"
```

---

### Error: "World locked by another process (conversion.lock exists)"

**Cause:** Previous converter run crashed or still running.  
**Solution:** Delete lock file if no converter process active.

```bash
# Check for running converter
ps aux | grep rail-converter

# If none, remove lock
rm "path/to/world/conversion.lock"
```

---

### Error: "Narrow blocks remain after conversion"

**Cause:** Conversion bug or unknown narrow block variant.  
**Solution:** Report bug with world sample and logs.

```bash
# Re-run scan to identify remaining narrow blocks
java -jar rail-converter.jar scan --world "path/to/world" --debug

# Rollback to restore world
java -jar rail-converter.jar rollback --world "path/to/world"

# Report issue with scan output
```

---

### Warning: "Tight curve at (x, y, z) exceeds standard placement limit"

**Cause:** Narrow-gauge curve tighter than standard allows.  
**Impact:** Curve remains functional but cannot be manually rebuilt at same radius.  
**Action:** No immediate action required. Consider widening curve if rebuilding.

---

### Conversion Stuck / Hangs

**Symptoms:** Progress bar stops, no CPU activity.  
**Cause:** Large region file or corrupted NBT.  
**Solution:**

```bash
# Kill converter (Ctrl+C or kill process)
# Check last log entry
tail -f conversion.log

# Identify problem file
# Try converting with debug mode
java -jar rail-converter.jar convert --world "path/to/world" --debug
```

---

## Recovery Scenarios

### Scenario 1: Power Failure During Conversion

**Symptoms:** Converter interrupted, world in unknown state.  
**Recovery:**

```bash
# Step 1: Check for .backup files
ls -la "path/to/world/region/" | grep backup

# Step 2: Rollback if backups exist
java -jar rail-converter.jar rollback --world "path/to/world"

# Step 3: Retry conversion
java -jar rail-converter.jar convert --world "path/to/world"
```

---

### Scenario 2: Conversion Failed, Rollback Failed

**Symptoms:** Both conversion and automatic rollback failed.  
**Recovery:**

```bash
# Step 1: Manual rollback
cd "path/to/world"
for f in *.backup; do mv "$f" "${f%.backup}"; done
cd region
for f in *.backup; do mv "$f" "${f%.backup}"; done

# Step 2: Verify world loads in Minecraft
# Step 3: Report bug if world corrupted
```

---

### Scenario 3: Accidentally Deleted Backups

**Symptoms:** Conversion went wrong, backups deleted.  
**Recovery:**

```bash
# Step 1: Restore from manual backup (pre-conversion)
cp -r "backup/MyWorld" "saves/MyWorld"

# Step 2: If no manual backup, use filesystem recovery tools
# (testdisk, photorec on Linux; Recuva on Windows)
```

---

## Best Practices

1. **Always create manual backup** before running converter (copy entire world folder)
2. **Run scan first** to understand scope of changes
3. **Test on world copy** before converting production world
4. **Keep backups** until confirming world works in-game
5. **Update mods** after conversion (may need newer Steam 'n' Rails version)

---

## Support

**Bug Reports:** https://github.com/username/rail-converter/issues  
**Documentation:** https://github.com/username/rail-converter/wiki  
**Discord:** https://discord.gg/rail-converter

---

## Appendix: Exit Codes

| Code | Meaning |
|---|---|
| 0 | Success |
| 1 | Pre-conversion validation failed |
| 2 | Conversion failed (rollback triggered) |
| 3 | Post-conversion validation failed (rollback triggered) |
| 4 | User cancelled |
| 5 | Insufficient disk space |
| 6 | World locked by another process |

**Usage in scripts:**
```bash
java -jar rail-converter.jar convert --world "saves/MyWorld" --force
if [ $? -eq 0 ]; then
  echo "Conversion successful"
else
  echo "Conversion failed with code $?"
fi
```

---

## Version History

- **1.0.0** (2026-12-05) — Initial release
  - Full narrow-to-standard conversion
  - 18 test cases
  - Transactional backup/rollback

---

## Next Steps

1. Download converter JAR from releases
2. Run `scan` on test world
3. Run `convert` on test world copy
4. Verify world in Minecraft
5. Run `convert` on production world (after manual backup)
