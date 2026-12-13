package com.railconverter.world;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * World file I/O operations
 */
public class WorldIO {
    private static final Logger logger = LoggerFactory.getLogger(WorldIO.class);
    
    /**
     * Load world context from path
     */
    public WorldContext loadWorld(Path worldPath) throws IOException {
        if (!Files.exists(worldPath)) {
            throw new IOException("World path does not exist: " + worldPath);
        }
        
        if (!Files.isDirectory(worldPath)) {
            throw new IOException("World path is not a directory: " + worldPath);
        }
        
        logger.info("Loading world from: {}", worldPath.toAbsolutePath());
        
        return new WorldContext(worldPath);
    }
    
    /**
     * List all region files in world (overworld + entities)
     */
    public List<Path> listRegions(Path worldPath) throws IOException {
        List<Path> regions = new ArrayList<>();
        
        Path regionDir = worldPath.resolve("region");
        if (Files.exists(regionDir)) {
            try (Stream<Path> paths = Files.list(regionDir)) {
                paths.filter(p -> p.toString().endsWith(".mca")).sorted().forEach(regions::add);
            }
        }
        
        Path entitiesDir = worldPath.resolve("entities");
        if (Files.exists(entitiesDir)) {
            try (Stream<Path> paths = Files.list(entitiesDir)) {
                paths.filter(p -> p.toString().endsWith(".mca")).sorted().forEach(regions::add);
            }
        }
        
        logger.info("Found {} region files", regions.size());
        return regions;
    }
    
    /**
     * Read file bytes
     */
    public byte[] readFile(Path filePath) throws IOException {
        return Files.readAllBytes(filePath);
    }
    
    /**
     * Write file bytes atomically
     */
    public void writeFile(Path filePath, byte[] data) throws IOException {
        Path temp = filePath.resolveSibling(filePath.getFileName() + ".tmp");
        
        // Write to temp
        Files.write(temp, data);
        
        // Atomic move
        Files.move(temp, filePath, 
            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
    
    /**
     * Create backup of file atomically
     */
    public void backupFile(Path filePath) throws IOException {
        if (!Files.exists(filePath)) {
            return;
        }
        
        Path backupPath = getBackupPath(filePath);
        
        if (Files.exists(backupPath)) {
            logger.debug("Backup already exists: {}", backupPath);
            return;
        }
        
        Path temp = backupPath.resolveSibling(backupPath.getFileName() + ".tmp");
        Files.copy(filePath, temp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        
        // Verify
        long originalSize = Files.size(filePath);
        long backupSize = Files.size(temp);
        if (originalSize != backupSize) {
            Files.delete(temp);
            throw new IOException("Backup size mismatch: " + originalSize + " != " + backupSize);
        }
        
        Files.move(temp, backupPath, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        logger.info("Backup created: {}", backupPath.getFileName());
    }
    
    /**
     * Get backup path for file
     */
    public Path getBackupPath(Path filePath) {
        return filePath.resolveSibling(filePath.getFileName() + ".backup");
    }
    
    /**
     * Check if backup exists
     */
    public boolean hasBackup(Path filePath) {
        return Files.exists(getBackupPath(filePath));
    }
}
