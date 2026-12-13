package com.railconverter.executor;

import com.railconverter.mca.McaFile;
import com.railconverter.processor.DataFileProcessor;
import com.railconverter.processor.RegionProcessor;
import com.railconverter.registry.ConversionRegistry;
import com.railconverter.validator.ValidationResult;
import com.railconverter.validator.WorldValidator;
import com.railconverter.world.WorldContext;
import com.railconverter.world.WorldIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Conversion executor - orchestrates conversion pipeline
 */
public class ConversionExecutor {
    private static final Logger logger = LoggerFactory.getLogger(ConversionExecutor.class);
    
    private final WorldIO worldIO;
    private final ConversionRegistry registry;
    private final WorldValidator validator;
    
    public ConversionExecutor(WorldIO worldIO, ConversionRegistry registry) {
        this.worldIO = worldIO;
        this.registry = registry;
        this.validator = new WorldValidator(worldIO);
    }
    
    /**
     * Execute full conversion pipeline
     */
    public boolean execute(Path worldPath) {
        try {
            logger.info("=== Starting Conversion ===");
            
            // Stage 1: Load world
            WorldContext world = worldIO.loadWorld(worldPath);
            
            // Stage 2: Validate
            logger.info("Validating world...");
            ValidationResult validation = validator.validate(world);
            validation.printToConsole();
            
            if (!validation.isValid()) {
                logger.error("Pre-conversion validation failed");
                return false;
            }
            
            // Stage 3: Convert region files
            logger.info("Converting region files...");
            List<Path> regions = worldIO.listRegions(world.path());
            
            if (regions.isEmpty()) {
                logger.error("No region files found");
                return false;
            }
            
            int totalBlocks = 0;
            int totalMaterials = 0;
            int fileCount = 0;
            
            for (Path regionPath : regions) {
                try {
                    fileCount++;
                    logger.info("Processing [{}/{}]: {}", fileCount, regions.size(), regionPath.getFileName());
                    
                    // Skip empty or truncated regions
                    long size = Files.size(regionPath);
                    if (size < 8192) {
                        logger.warn("  Skipped (file too small: {} bytes)", size);
                        continue;
                    }
                    
                    // Backup
                    worldIO.backupFile(regionPath);
                    
                    // Load MCA
                    McaFile mcaFile = new McaFile(regionPath);
                    mcaFile.read();
                    
                    // Convert
                    RegionProcessor processor = new RegionProcessor(registry);
                    processor.convert(mcaFile);
                    
                    totalBlocks += processor.getBlocksConverted();
                    totalMaterials += processor.getMaterialsConverted();
                    
                    // Save if changes made
                    if (processor.getChunksModified() > 0) {
                        mcaFile.write();
                        logger.info("  Converted: {} blocks, {} materials in {} chunks", 
                            processor.getBlocksConverted(), processor.getMaterialsConverted(), processor.getChunksModified());
                    } else {
                        logger.debug("  No changes needed");
                    }
                    
                } catch (Exception e) {
                    logger.error("Failed to process region: " + regionPath, e);
                    logger.error("Rolling back...");
                    rollbackRegions(regions.subList(0, fileCount));
                    return false;
                }
            }
            
            // Stage 4: Convert create_tracks.dat
            logger.info("Converting create_tracks.dat...");
            try {
                Path tracksPath = world.createTracksDat();
                if (Files.exists(tracksPath)) {
                    worldIO.backupFile(tracksPath);
                }
                
                DataFileProcessor dataProcessor = new DataFileProcessor(registry);
                dataProcessor.convert(tracksPath);
            } catch (Exception e) {
                logger.error("Failed to convert create_tracks.dat", e);
                logger.error("Rolling back...");
                rollbackRegions(regions);
                rollbackDataFile(world.createTracksDat());
                return false;
            }
            
            logger.info("=== Conversion Complete ===");
            logger.info("Total: {} blocks, {} materials converted", totalBlocks, totalMaterials);
            logger.info("Backups preserved as *.backup files");
            
            return true;
            
        } catch (Exception e) {
            logger.error("Conversion failed", e);
            return false;
        }
    }
    
    /**
     * Rollback region files from backups
     */
    private void rollbackRegions(List<Path> regions) {
        for (Path region : regions) {
            try {
                Path backup = worldIO.getBackupPath(region);
                if (worldIO.hasBackup(region)) {
                    byte[] backupData = worldIO.readFile(backup);
                    worldIO.writeFile(region, backupData);
                    logger.info("Rolled back: {}", region.getFileName());
                }
            } catch (Exception e) {
                logger.error("Failed to rollback: " + region, e);
            }
        }
    }
    
    /**
     * Rollback create_tracks.dat from backup
     */
    private void rollbackDataFile(Path tracksPath) {
        try {
            Path backup = worldIO.getBackupPath(tracksPath);
            if (worldIO.hasBackup(tracksPath)) {
                byte[] backupData = worldIO.readFile(backup);
                worldIO.writeFile(tracksPath, backupData);
                logger.info("Rolled back: {}", tracksPath.getFileName());
            }
        } catch (Exception e) {
            logger.error("Failed to rollback create_tracks.dat", e);
        }
    }
}
