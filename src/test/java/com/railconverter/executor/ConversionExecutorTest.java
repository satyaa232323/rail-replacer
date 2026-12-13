package com.railconverter.executor;

import com.railconverter.registry.ConversionRegistry;
import com.railconverter.world.WorldIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test backup and rollback
 */
class ConversionExecutorTest {
    
    @Test
    void testBackupCreatedAtomically(@TempDir Path tempDir) throws IOException {
        Path testFile = tempDir.resolve("test.dat");
        Files.write(testFile, new byte[]{1, 2, 3, 4, 5});
        
        WorldIO io = new WorldIO();
        io.backupFile(testFile);
        
        Path backup = io.getBackupPath(testFile);
        assertTrue(Files.exists(backup), "Backup created");
        assertArrayEquals(new byte[]{1, 2, 3, 4, 5}, Files.readAllBytes(backup), "Backup content correct");
    }
    
    @Test
    void testBackupSizeVerified(@TempDir Path tempDir) throws IOException {
        Path testFile = tempDir.resolve("test.dat");
        Files.write(testFile, new byte[1024]);
        
        WorldIO io = new WorldIO();
        io.backupFile(testFile);
        
        Path backup = io.getBackupPath(testFile);
        assertEquals(1024, Files.size(backup), "Backup size matches original");
    }
}
