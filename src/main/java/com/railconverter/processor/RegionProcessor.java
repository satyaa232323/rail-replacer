package com.railconverter.processor;

import com.railconverter.mca.McaFile;
import com.railconverter.registry.ConversionRegistry;
import net.querz.nbt.tag.CompoundTag;
import net.querz.nbt.tag.ListTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Region file converter - MC 1.20.1 format (root sections/block_entities)
 */
public class RegionProcessor {
    private static final Logger logger = LoggerFactory.getLogger(RegionProcessor.class);
    
    private final ConversionRegistry registry;
    private int blocksConverted = 0;
    private int materialsConverted = 0;
    private int chunksModified = 0;
    
    public RegionProcessor(ConversionRegistry registry) {
        this.registry = registry;
    }
    
    /**
     * Convert all chunks in MCA file
     */
    public void convert(McaFile mcaFile) throws IOException {
        blocksConverted = 0;
        materialsConverted = 0;
        chunksModified = 0;
        
        for (int i = 0; i < 1024; i++) {
            CompoundTag chunk = mcaFile.getChunk(i);
            if (chunk != null) {
                boolean modified = convertChunk(chunk);
                if (modified) {
                    mcaFile.setChunk(i, chunk);
                    chunksModified++;
                }
            }
        }
        
        logger.debug("Region conversion: {} blocks, {} materials, {} chunks", blocksConverted, materialsConverted, chunksModified);
    }
    
    /**
     * Convert single chunk
     */
    private boolean convertChunk(CompoundTag chunk) {
        boolean modified = false;
        
        // Convert block palette in sections
        ListTag<?> sections = chunk.getListTag("sections");
        if (sections != null) {
            for (CompoundTag section : sections.asCompoundTagList()) {
                if (convertSection(section)) {
                    modified = true;
                }
            }
        }
        
        // Convert block entities
        ListTag<?> blockEntities = chunk.getListTag("block_entities");
        if (blockEntities != null) {
            for (CompoundTag be : blockEntities.asCompoundTagList()) {
                if (convertBlockEntity(be)) {
                    modified = true;
                }
            }
        }
        
        // Convert scheduled block ticks
        if (convertTickList(chunk, "block_ticks")) modified = true;
        
        // Convert entity items
        if (convertEntities(chunk)) modified = true;
        
        return modified;
    }
    
    /**
     * Convert section palette
     */
    private boolean convertSection(CompoundTag section) {
        boolean modified = false;
        CompoundTag blockStates = section.getCompoundTag("block_states");
        if (blockStates == null) return false;
        
        ListTag<?> palette = blockStates.getListTag("palette");
        if (palette == null) return false;
        
        for (CompoundTag blockState : palette.asCompoundTagList()) {
            String name = blockState.getString("Name");
            if (name != null && registry.isNarrowBlock(name)) {
                String standardName = registry.convertBlock(name);
                blockState.putString("Name", standardName);
                blocksConverted++;
                modified = true;
                
                logger.trace("Block: {} -> {}", name, standardName);
                
                // Buffer blockstate property conversion
                if (name.equals("railways:buffer_narrow")) {
                    CompoundTag properties = blockState.getCompoundTag("Properties");
                    if (properties != null && "mono".equals(properties.getString("style"))) {
                        properties.putString("style", "standard");
                        logger.trace("Buffer style: mono -> standard");
                    }
                }
            }
        }
        
        return modified;
    }
    
    /**
     * Convert block entity
     */
    private boolean convertBlockEntity(CompoundTag be) {
        String id = be.getString("id");
        if (id == null) return false;
        
        boolean modified = false;
        
        // Track block entity materials
        if ("create:track".equals(id)) {
            if (convertTrackBE(be)) modified = true;
        }
        // Bogey block entity
        else if ("railways:bogey".equals(id)) {
            be.putString("id", "create:bogey");
            if (convertBogeyBE(be)) modified = true;
            modified = true;
        }
        // Generic crossing materials
        else if ("railways:generic_crossing".equals(id)) {
            if (convertGenericCrossingBE(be)) modified = true;
        }
        
        // Container inventories
        if (convertInventory(be)) modified = true;
        
        return modified;
    }
    
    /**
     * Convert container Items
     */
    private boolean convertInventory(CompoundTag be) {
        ListTag<?> items = be.getListTag("Items");
        if (items == null) return false;
        
        boolean modified = false;
        for (CompoundTag item : items.asCompoundTagList()) {
            String itemId = item.getString("id");
            if (itemId != null && registry.isNarrowBlock(itemId)) {
                item.putString("id", registry.convertBlock(itemId));
                modified = true;
                logger.trace("Item: {} -> {}", itemId, registry.convertBlock(itemId));
            }
        }
        return modified;
    }
    
    /**
     * Convert track block entity connections
     */
    private boolean convertTrackBE(CompoundTag be) {
        boolean modified = false;
        ListTag<?> connections = be.getListTag("Connections");
        if (connections == null) return false;
        
        for (CompoundTag conn : connections.asCompoundTagList()) {
            String material = conn.getString("Material");
            if (material != null && registry.isNarrowMaterial(material)) {
                String standardMaterial = registry.convertMaterial(material);
                conn.putString("Material", standardMaterial);
                materialsConverted++;
                modified = true;
                logger.trace("Track material: {} -> {}", material, standardMaterial);
            }
        }
        
        return modified;
    }
    
    /**
     * Convert bogey block entity
     */
    private boolean convertBogeyBE(CompoundTag be) {
        boolean modified = false;
        CompoundTag bogeyData = be.getCompoundTag("BogeyData");
        if (bogeyData != null) {
            String style = bogeyData.getString("BogeyStyle");
            if (style != null && registry.isNarrowBogeyStyle(style)) {
                String standardStyle = registry.convertBogeyStyle(style);
                bogeyData.putString("BogeyStyle", standardStyle);
                modified = true;
                logger.trace("Bogey style: {} -> {}", style, standardStyle);
            }
        }
        return modified;
    }
    
    /**
     * Convert generic crossing materials
     */
    private boolean convertGenericCrossingBE(CompoundTag be) {
        boolean modified = false;
        
        String primary = be.getString("PrimaryMaterial");
        if (primary != null && registry.isNarrowMaterial(primary)) {
            String standardPrimary = registry.convertMaterial(primary);
            be.putString("PrimaryMaterial", standardPrimary);
            materialsConverted++;
            modified = true;
        }
        
        String secondary = be.getString("SecondaryMaterial");
        if (secondary != null && registry.isNarrowMaterial(secondary)) {
            String standardSecondary = registry.convertMaterial(secondary);
            be.putString("SecondaryMaterial", standardSecondary);
            materialsConverted++;
            modified = true;
        }
        
        return modified;
    }
    
    public int getBlocksConverted() {
        return blocksConverted;
    }
    
    public int getMaterialsConverted() {
        return materialsConverted;
    }
    
    public int getChunksModified() {
        return chunksModified;
    }
    
    /**
     * Convert scheduled tick IDs
     */
    private boolean convertTickList(CompoundTag chunk, String key) {
        ListTag<?> ticks = chunk.getListTag(key);
        if (ticks == null) return false;
        
        boolean modified = false;
        for (CompoundTag tick : ticks.asCompoundTagList()) {
            String id = tick.getString("i");
            if (id != null && registry.isNarrowBlock(id)) {
                tick.putString("i", registry.convertBlock(id));
                blocksConverted++;
                modified = true;
                logger.trace("Tick: {} -> {}", id, registry.convertBlock(id));
            }
        }
        return modified;
    }
    
    /**
     * Convert entity item IDs
     */
    private boolean convertEntities(CompoundTag chunk) {
        ListTag<?> entities = chunk.getListTag("Entities");
        if (entities == null) return false;
        
        boolean modified = false;
        for (CompoundTag entity : entities.asCompoundTagList()) {
            CompoundTag item = entity.getCompoundTag("Item");
            if (item != null) {
                String itemId = item.getString("id");
                if (itemId != null && registry.isNarrowBlock(itemId)) {
                    item.putString("id", registry.convertBlock(itemId));
                    modified = true;
                    logger.trace("Entity item: {} -> {}", itemId, registry.convertBlock(itemId));
                }
            }
        }
        return modified;
    }
}
