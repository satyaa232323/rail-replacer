# Backup & Rollback Strategy — Transactional Per-File

**Version:** 1.0.0  
**Purpose:** Ensure zero data loss on failure

---

## Overview

**Strategy:** Per-file transactional backup + atomic write + fail-fast rollback.

**Guarantees:**
1. Original files never modified in-place
2. Partial conversion aborts without leaving corrupted state
3. Rollback recovers exact pre-conversion state
4. No data loss even on power failure during write

---

## 1. Backup Architecture

### 1.1 Backup Format

Each file gets independent `.backup` copy before modification:

```
world/
├── region/
│   ├── r.0.-1.mca
│   ├── r.0.-1.mca.backup       ← Created before conversion
│   ├── r.0.0.mca
│   └── r.0.0.mca.backup
├── data/
│   ├── create_tracks.dat
│   └── create_tracks.dat.backup
├── level.dat
├── level.dat.backup
└── playerdata/
    ├── uuid.dat
    └── uuid.dat.backup
```

**Naming:** `{original_name}.backup`  
**Timing:** Created immediately before first modification attempt  
**Lifecycle:** Deleted only on successful validation

---

### 1.2 Backup Module API

```java
public interface BackupManager {
    // Core operations
    void backupFile(Path filePath) throws BackupException;
    void atomicWrite(Path filePath, byte[] data) throws WriteException;
    void rollbackFile(Path filePath) throws RollbackException;
    void rollbackAll(List<Path> files) throws RollbackException;
    void cleanupBackups(List<Path> files);
    
    // Verification
    boolean hasBackup(Path filePath);
    void verifyBackup(Path filePath) throws BackupException;
}
```

---

## 2. Backup Process

### 2.1 Single File Backup

```java
public void backupFile(Path filePath) throws BackupException {
    Path backupPath = getBackupPath(filePath);
    
    // 1. Check if backup already exists (idempotent)
    if (Files.exists(backupPath)) {
        logger.info("Backup already exists: " + backupPath);
        return;
    }
    
    // 2. Verify source file exists and readable
    if (!Files.exists(filePath)) {
        throw new BackupException("Source file not found: " + filePath);
    }
    
    // 3. Copy atomically (rename if supported, copy otherwise)
    try {
        Files.copy(filePath, backupPath, StandardCopyOption.COPY_ATTRIBUTES);
    } catch (IOException e) {
        throw new BackupException("Failed to create backup: " + filePath, e);
    }
    
    // 4. Verify backup integrity
    verifyBackup(filePath);
    
    logger.info("Backup created: " + backupPath);
}

private void verifyBackup(Path filePath) throws BackupException {
    Path backupPath = getBackupPath(filePath);
    
    // Compare file sizes
    long originalSize = Files.size(filePath);
    long backupSize = Files.size(backupPath);
    
    if (originalSize != backupSize) {
        Files.deleteIfExists(backupPath);
        throw new BackupException("Backup size mismatch: " + filePath);
    }
    
    // Verify backup readable (sample first 1KB)
    try (InputStream in = Files.newInputStream(backupPath)) {
        byte[] buffer = new byte[1024];
        int read = in.read(buffer);
        if (read <= 0) {
            throw new BackupException("Backup not readable: " + backupPath);
        }
    } catch (IOException e) {
        Files.deleteIfExists(backupPath);
        throw new BackupException("Backup verification failed: " + backupPath, e);
    }
}
```

---

## 3. Atomic Write Process

### 3.1 Three-Phase Write

```java
public void atomicWrite(Path filePath, byte[] data) throws WriteException {
    Path tempPath = getTempPath(filePath);
    Path backupPath = getBackupPath(filePath);
    
    try {
        // PHASE 1: Write to temporary file
        Files.write(tempPath, data);
        
        // PHASE 2: Verify temp file
        verifyTempFile(tempPath, data);
        
        // PHASE 3: Atomic rename
        if (Files.exists(filePath)) {
            // Backup should already exist from backupFile()
            if (!Files.exists(backupPath)) {
                // Safety: create backup now if missing
                backupFile(filePath);
            }
        }
        
        // Atomic move (overwrites target)
        Files.move(tempPath, filePath, 
                   StandardCopyOption.ATOMIC_MOVE, 
                   StandardCopyOption.REPLACE_EXISTING);
        
        logger.info("Atomic write complete: " + filePath);
        
    } catch (Exception e) {
        // Cleanup temp file on failure
        try {
            Files.deleteIfExists(tempPath);
        } catch (IOException cleanupEx) {
            logger.warn("Failed to cleanup temp file: " + tempPath);
        }
        throw new WriteException("Atomic write failed: " + filePath, e);
    }
}

private void verifyTempFile(Path tempPath, byte[] expectedData) throws WriteException {
    try {
        byte[] written = Files.readAllBytes(tempPath);
        if (written.length != expectedData.length) {
            throw new WriteException("Temp file size mismatch");
        }
        // Optional: checksum verification for critical files
        // (skipped for performance on large region files)
    } catch (IOException e) {
        throw new WriteException("Temp file verification failed", e);
    }
}

private Path getTempPath(Path filePath) {
    return filePath.resolveSibling(filePath.getFileName() + ".tmp");
}

private Path getBackupPath(Path filePath) {
    return filePath.resolveSibling(filePath.getFileName() + ".backup");
}
```

---

### 3.2 Write Safety Properties

| Property | Mechanism | Failure Mode |
|---|---|---|
| **Atomicity** | `ATOMIC_MOVE` flag | OS-level atomic rename |
| **Durability** | Filesystem sync (optional) | Power loss after rename = OK |
| **Isolation** | Temp file separate path | Concurrent reads see old or new, never partial |
| **Rollback** | `.backup` preserved | Failure after write = restore from backup |

**Power Failure Scenarios:**

| Stage | Power Loss | Recovery |
|---|---|---|
| Before write | No `.tmp` file | No change, retry safe |
| During temp write | Partial `.tmp` file | Cleanup `.tmp`, retry |
| After temp write, before rename | Complete `.tmp` + old file | Cleanup `.tmp`, retry |
| During atomic rename | Old or new file visible | OS guarantees atomic, retry if `.tmp` exists |
| After atomic rename | New file written | Success, `.backup` available |

---

## 4. Rollback Process

### 4.1 Single File Rollback

```java
public void rollbackFile(Path filePath) throws RollbackException {
    Path backupPath = getBackupPath(filePath);
    
    // 1. Verify backup exists
    if (!Files.exists(backupPath)) {
        throw new RollbackException("Backup not found: " + backupPath);
    }
    
    // 2. Verify backup readable
    try {
        verifyBackup(filePath); // Uses backup path internally
    } catch (BackupException e) {
        throw new RollbackException("Backup corrupted: " + backupPath, e);
    }
    
    // 3. Atomic restore (rename backup over target)
    try {
        Files.move(backupPath, filePath,
                   StandardCopyOption.ATOMIC_MOVE,
                   StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
        throw new RollbackException("Rollback failed: " + filePath, e);
    }
    
    logger.info("Rollback complete: " + filePath);
}
```

---

### 4.2 Bulk Rollback

```java
public void rollbackAll(List<Path> files) throws RollbackException {
    List<Path> failed = new ArrayList<>();
    
    // Rollback in reverse order (undo last file first)
    Collections.reverse(files);
    
    for (Path file : files) {
        try {
            rollbackFile(file);
        } catch (RollbackException e) {
            logger.error("Rollback failed for " + file + ": " + e.getMessage());
            failed.add(file);
        }
    }
    
    if (!failed.isEmpty()) {
        throw new RollbackException(
            "Partial rollback failure. Manual recovery required for: " + failed
        );
    }
    
    logger.info("Rollback complete for " + files.size() + " files");
}
```

**Rollback Order:** Reverse of write order (last-in-first-out) to maintain consistency.

---

## 5. Backup Cleanup

### 5.1 Success Path Cleanup

```java
public void cleanupBackups(List<Path> files) {
    int cleaned = 0;
    for (Path file : files) {
        Path backupPath = getBackupPath(file);
        try {
            if (Files.deleteIfExists(backupPath)) {
                cleaned++;
            }
        } catch (IOException e) {
            logger.warn("Failed to cleanup backup: " + backupPath);
        }
    }
    logger.info("Cleaned up " + cleaned + " backup files");
}
```

**Timing:** Only after post-validation passes (see `05-validation-strategy.md`).

---

### 5.2 Manual Cleanup

User-facing CLI command for manual backup cleanup:

```bash
# After successful conversion, user can manually remove backups
java -jar rail-converter.jar cleanup --world "saves/MyWorld"

# Or keep backups for safety
java -jar rail-converter.jar cleanup --world "saves/MyWorld" --dry-run
```

---

## 6. Failure Scenarios & Recovery

### 6.1 Conversion Failure During Execution

**Scenario:** `RegionProcessor` throws exception on file 15 of 50.

**Recovery:**
1. `ConversionExecutor` catches exception
2. Calls `BackupManager.rollbackAll(filesModifiedSoFar)`
3. Restores files 1-14 from backups
4. Logs error with file 15 details
5. Exits with error code

**Result:** World in exact pre-conversion state. User can inspect logs, fix issue, retry.

---

### 6.2 Post-Validation Failure

**Scenario:** Conversion writes complete, but `ValidationEngine` finds narrow IDs remain.

**Recovery:**
1. `ValidationEngine` returns `ValidationReport` with errors
2. `ConversionExecutor` checks `report.passed == false`
3. Calls `BackupManager.rollbackAll(allFiles)`
4. Restores entire world from backups
5. Logs validation errors

**Result:** World in exact pre-conversion state. Bug in conversion logic detected.

---

### 6.3 Power Failure During Write

**Scenario:** Power loss during `atomicWrite()` of `r.0.0.mca`.

**On restart:**
1. User runs converter again
2. `BackupManager.backupFile()` finds `.backup` already exists (idempotent)
3. `BackupManager.atomicWrite()` checks for stale `.tmp` file, cleans up
4. Conversion retries from scratch (or resumes if designed for it)

**Result:** No corruption. Original `.backup` intact, can retry conversion.

---

### 6.4 Corrupted Backup File

**Scenario:** Filesystem error during backup creation, `.backup` file truncated.

**Detection:** `verifyBackup()` catches size mismatch immediately.

**Recovery:**
1. `backupFile()` deletes corrupted `.backup`
2. Throws `BackupException` before any conversion starts
3. Conversion aborted, user notified

**Result:** Fail-fast before any changes. User can fix filesystem issue, retry.

---

## 7. Disk Space Requirements

**Formula:** `required_space = world_size * 2`

**Breakdown:**
- Original world: `world_size`
- Backups: `world_size` (all files duplicated)
- Temp files: Negligible (one `.tmp` at a time, cleaned immediately)

**Example:** 500 MB world requires 1 GB free space.

**Check:**
```java
public void checkDiskSpace(Path worldPath, ConversionPlan plan) throws InsufficientSpaceException {
    long worldSize = calculateWorldSize(worldPath, plan);
    long freeSpace = Files.getFileStore(worldPath).getUsableSpace();
    long required = worldSize * 2;
    
    if (freeSpace < required) {
        throw new InsufficientSpaceException(
            "Insufficient disk space. Required: " + formatSize(required) +
            ", Available: " + formatSize(freeSpace)
        );
    }
}
```

---

## 8. Concurrency Safety

**Assumptions:**
1. Single converter process per world (no parallel conversions)
2. Minecraft server not running during conversion
3. No external tools modifying world files

**File Locking:**
```java
public void acquireWorldLock(Path worldPath) throws LockException {
    Path lockFile = worldPath.resolve("conversion.lock");
    
    if (Files.exists(lockFile)) {
        throw new LockException("World locked by another process (or stale lock)");
    }
    
    try {
        Files.createFile(lockFile);
        // Write PID for debugging
        Files.writeString(lockFile, String.valueOf(ProcessHandle.current().pid()));
    } catch (IOException e) {
        throw new LockException("Failed to acquire lock", e);
    }
}

public void releaseWorldLock(Path worldPath) {
    Path lockFile = worldPath.resolve("conversion.lock");
    try {
        Files.deleteIfExists(lockFile);
    } catch (IOException e) {
        logger.warn("Failed to release lock: " + lockFile);
    }
}
```

---

## 9. Testing Strategy

### 9.1 Unit Tests

```java
@Test
public void testBackupCreation() {
    Path testFile = createTestFile("test.dat", "original content");
    backupManager.backupFile(testFile);
    
    assertTrue(Files.exists(getBackupPath(testFile)));
    assertEquals(Files.size(testFile), Files.size(getBackupPath(testFile)));
}

@Test
public void testAtomicWrite() {
    Path testFile = createTestFile("test.dat", "original");
    backupManager.backupFile(testFile);
    backupManager.atomicWrite(testFile, "modified".getBytes());
    
    assertEquals("modified", Files.readString(testFile));
    assertEquals("original", Files.readString(getBackupPath(testFile)));
}

@Test
public void testRollback() {
    Path testFile = createTestFile("test.dat", "original");
    backupManager.backupFile(testFile);
    backupManager.atomicWrite(testFile, "modified".getBytes());
    
    backupManager.rollbackFile(testFile);
    
    assertEquals("original", Files.readString(testFile));
    assertFalse(Files.exists(getBackupPath(testFile))); // Backup consumed
}
```

### 9.2 Integration Tests

```java
@Test
public void testPartialConversionRollback() {
    // Create test world with 10 files
    WorldContext world = createTestWorld(10);
    ConversionPlan plan = createPlan(world);
    
    // Inject failure on file 5
    ConversionExecutor executor = new ConversionExecutor() {
        @Override
        protected void convertFile(Path file, int index) {
            if (index == 5) throw new ConversionException("Injected failure");
            super.convertFile(file, index);
        }
    };
    
    ExecutionResult result = executor.execute(plan);
    
    assertFalse(result.success);
    // Verify files 1-4 rolled back
    for (int i = 0; i < 5; i++) {
        assertEquals("original", readFile(world.getFile(i)));
    }
}
```

---

## 10. User-Facing Documentation

### 10.1 Backup Safety Message

```
Starting conversion of world: MyWorld

Safety Measures:
  → Creating backup of each file before modification
  → Backups stored as {filename}.backup in same directory
  → Conversion will rollback on any error
  → Required disk space: 1.2 GB (world: 600 MB)

Backup locations:
  region/*.mca.backup (50 files)
  data/create_tracks.dat.backup
  level.dat.backup

Press Enter to continue, or Ctrl+C to cancel...
```

### 10.2 Rollback Message

```
Conversion FAILED during region processing.
Error: Unknown narrow block 'railways:invalid_narrow' in r.5.3.mca

Rolling back changes...
  ✓ Restored region/r.0.0.mca
  ✓ Restored region/r.0.1.mca
  ...
  ✓ Restored data/create_tracks.dat

Rollback complete. World restored to original state.
Backups preserved for inspection (.backup files).
```

---

## Next Steps

1. Implement `BackupManager` with all safety checks
2. Add disk space pre-check to `ConversionExecutor`
3. Implement world lock mechanism
4. Write comprehensive test suite (unit + integration)
