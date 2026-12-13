package com.railconverter.registry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Registry of narrow-to-standard gauge ID mappings
 */
public class ConversionRegistry {
    private static final Logger logger = LoggerFactory.getLogger(ConversionRegistry.class);
    
    private final Map<String, String> materialMap = new HashMap<>();
    private final Map<String, String> blockMap = new HashMap<>();
    private final Map<String, String> bogeyStyleMap = new HashMap<>();
    
    public ConversionRegistry() {
        initializeMaterialMappings();
        initializeBlockMappings();
        initializeBogeyStyleMappings();
        
        logger.info("Registry initialized: {} materials, {} blocks, {} styles",
            materialMap.size(), blockMap.size(), bogeyStyleMap.size());
    }
    
    private void initializeMaterialMappings() {
        // Vanilla woods
        materialMap.put("railways:oak_narrow", "railways:oak");
        materialMap.put("railways:spruce_narrow", "railways:spruce");
        materialMap.put("railways:birch_narrow", "railways:birch");
        materialMap.put("railways:jungle_narrow", "railways:jungle");
        materialMap.put("railways:acacia_narrow", "railways:acacia");
        materialMap.put("railways:dark_oak_narrow", "railways:dark_oak");
        materialMap.put("railways:mangrove_narrow", "railways:mangrove");
        materialMap.put("railways:cherry_narrow", "railways:cherry");
        materialMap.put("railways:bamboo_narrow", "railways:bamboo");
        materialMap.put("railways:stripped_bamboo_narrow", "railways:stripped_bamboo");
        materialMap.put("railways:crimson_narrow", "railways:crimson");
        materialMap.put("railways:warped_narrow", "railways:warped");
        
        // Special materials
        materialMap.put("railways:blackstone_narrow", "railways:blackstone");
        materialMap.put("railways:tieless_narrow", "railways:tieless");
        materialMap.put("railways:ender_narrow", "railways:ender");
        
        // Cross-mod (Create compatibility)
        materialMap.put("railways:create_andesite_narrow", "create:andesite");
    }
    
    private void initializeBlockMappings() {
        // Track blocks
        blockMap.put("railways:track_oak_narrow", "railways:track_oak");
        blockMap.put("railways:track_spruce_narrow", "railways:track_spruce");
        blockMap.put("railways:track_birch_narrow", "railways:track_birch");
        blockMap.put("railways:track_jungle_narrow", "railways:track_jungle");
        blockMap.put("railways:track_acacia_narrow", "railways:track_acacia");
        blockMap.put("railways:track_dark_oak_narrow", "railways:track_dark_oak");
        blockMap.put("railways:track_mangrove_narrow", "railways:track_mangrove");
        blockMap.put("railways:track_cherry_narrow", "railways:track_cherry");
        blockMap.put("railways:track_bamboo_narrow", "railways:track_bamboo");
        blockMap.put("railways:track_stripped_bamboo_narrow", "railways:track_stripped_bamboo");
        blockMap.put("railways:track_crimson_narrow", "railways:track_crimson");
        blockMap.put("railways:track_warped_narrow", "railways:track_warped");
        blockMap.put("railways:track_blackstone_narrow", "railways:track_blackstone");
        blockMap.put("railways:track_tieless_narrow", "railways:track_tieless");
        blockMap.put("railways:track_ender_narrow", "railways:track_ender");
        
        // Cross-mod track
        blockMap.put("railways:track_create_andesite_narrow", "create:track");
        
        // Buffers
        blockMap.put("railways:buffer_narrow", "railways:buffer");
        
        // Bogeys
        blockMap.put("railways:narrow_small_bogey", "create:small_bogey");
        blockMap.put("railways:narrow_scotch_bogey", "create:large_bogey");
        blockMap.put("railways:narrow_double_scotch_bogey", "create:large_bogey");
    }
    
    private void initializeBogeyStyleMappings() {
        bogeyStyleMap.put("railways:narrow_default", "create:standard");
        bogeyStyleMap.put("railways:narrow_double_scotch", "create:standard");
    }
    
    /**
     * Convert narrow material ID to standard
     */
    public String convertMaterial(String narrowMaterial) {
        String standard = materialMap.get(narrowMaterial);
        if (standard == null) {
            throw new IllegalArgumentException("Unknown narrow material: " + narrowMaterial);
        }
        return standard;
    }
    
    /**
     * Convert narrow block ID to standard
     */
    public String convertBlock(String narrowBlock) {
        String standard = blockMap.get(narrowBlock);
        if (standard == null) {
            throw new IllegalArgumentException("Unknown narrow block: " + narrowBlock);
        }
        return standard;
    }
    
    /**
     * Convert narrow bogey style to standard
     */
    public String convertBogeyStyle(String narrowStyle) {
        String standard = bogeyStyleMap.get(narrowStyle);
        if (standard == null) {
            throw new IllegalArgumentException("Unknown narrow bogey style: " + narrowStyle);
        }
        return standard;
    }
    
    /**
     * Check if ID is narrow material
     */
    public boolean isNarrowMaterial(String id) {
        return materialMap.containsKey(id);
    }
    
    /**
     * Check if ID is narrow block
     */
    public boolean isNarrowBlock(String id) {
        return blockMap.containsKey(id);
    }
    
    /**
     * Check if ID is narrow bogey style
     */
    public boolean isNarrowBogeyStyle(String id) {
        return bogeyStyleMap.containsKey(id);
    }
    
    /**
     * Get all narrow material IDs
     */
    public Set<String> getAllNarrowMaterials() {
        return materialMap.keySet();
    }
    
    /**
     * Get all narrow block IDs
     */
    public Set<String> getAllNarrowBlocks() {
        return blockMap.keySet();
    }
}
