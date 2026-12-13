package com.railconverter.validator;

import com.railconverter.nbt.NBTProcessor;
import com.railconverter.world.WorldContext;
import com.railconverter.world.WorldIO;
import net.querz.nbt.tag.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Pre-conversion world validation
 */
public class WorldValidator {
    private static final Logger logger = LoggerFactory.getLogger(WorldValidator.class);
    private static final int MIN_DATA_VERSION = 3465; // MC 1.20.1
    
    private final WorldIO worldIO;
    private final NBTProcessor nbtProcessor;
    
    public WorldValidator(WorldIO worldIO) {
        this.worldIO = worldIO;
        this.nbtProcessor = new NBTProcessor();
    }
    
    /**
     * Validate world before conversion
     */
    public ValidationResult validate(WorldContext world) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        
        // Check 1: level.dat exists
        if (!Files.exists(world.levelDat())) {
            errors.add("level.dat not found");
            return new ValidationResult(false, errors, warnings);
        }
        
        // Check 2: DataVersion >= 3465
        try {
            byte[] levelData = worldIO.readFile(world.levelDat());
            CompoundTag levelNbt = nbtProcessor.parseCompound(levelData);
            
            CompoundTag data = levelNbt.getCompoundTag("Data");
            if (data == null) {
                errors.add("level.dat missing Data compound");
            } else {
                int dataVersion = data.getInt("DataVersion");
                logger.info("World DataVersion: {}", dataVersion);
                
                if (dataVersion < MIN_DATA_VERSION) {
                    errors.add(String.format("DataVersion %d < %d (MC 1.20.1 required)", 
                        dataVersion, MIN_DATA_VERSION));
                }
            }
        } catch (Exception e) {
            errors.add("Failed to read level.dat: " + e.getMessage());
        }
        
        // Check 3: create_tracks.dat exists
        if (!Files.exists(world.createTracksDat())) {
            warnings.add("data/create_tracks.dat not found (Create mod data missing)");
        }
        
        // Check 4: session.lock (world open in Minecraft/server)
        if (Files.exists(world.path().resolve("session.lock"))) {
            errors.add("World is locked by active Minecraft or server (close it first)");
        }
        
        // Check 5: Region directory exists
        if (!Files.exists(world.regionDir())) {
            errors.add("region/ directory not found");
        } else {
            try {
                List<java.nio.file.Path> regions = worldIO.listRegions(world.path());
                if (regions.isEmpty()) {
                    warnings.add("No region files found");
                }
            } catch (Exception e) {
                errors.add("Failed to list region files: " + e.getMessage());
            }
        }
        
        boolean valid = errors.isEmpty();
        logger.info("Validation result: {} ({} errors, {} warnings)", 
            valid ? "PASSED" : "FAILED", errors.size(), warnings.size());
        
        return new ValidationResult(valid, errors, warnings);
    }
}
