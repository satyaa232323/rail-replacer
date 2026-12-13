package com.railconverter.registry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test ConversionRegistry mappings
 */
class ConversionRegistryTest {
    
    private ConversionRegistry registry;
    
    @BeforeEach
    void setUp() {
        registry = new ConversionRegistry();
    }
    
    @Test
    void testConvertMaterialVanillaWoods() {
        assertEquals("railways:oak", registry.convertMaterial("railways:oak_narrow"));
        assertEquals("railways:spruce", registry.convertMaterial("railways:spruce_narrow"));
        assertEquals("railways:birch", registry.convertMaterial("railways:birch_narrow"));
    }
    
    @Test
    void testConvertMaterialCrossMod() {
        assertEquals("create:andesite", registry.convertMaterial("railways:create_andesite_narrow"));
    }
    
    @Test
    void testConvertMaterialSpecial() {
        assertEquals("railways:tieless", registry.convertMaterial("railways:tieless_narrow"));
        assertEquals("railways:ender", registry.convertMaterial("railways:ender_narrow"));
    }
    
    @Test
    void testConvertMaterialUnknown() {
        assertThrows(IllegalArgumentException.class, 
            () -> registry.convertMaterial("railways:unknown_narrow"));
    }
    
    @Test
    void testConvertBlockTracks() {
        assertEquals("railways:track_oak", registry.convertBlock("railways:track_oak_narrow"));
        assertEquals("create:track", registry.convertBlock("railways:track_create_andesite_narrow"));
    }
    
    @Test
    void testConvertBlockBuffer() {
        assertEquals("railways:buffer", registry.convertBlock("railways:buffer_narrow"));
    }
    
    @Test
    void testConvertBlockBogeys() {
        assertEquals("create:small_bogey", registry.convertBlock("railways:narrow_small_bogey"));
        assertEquals("create:large_bogey", registry.convertBlock("railways:narrow_scotch_bogey"));
        assertEquals("create:large_bogey", registry.convertBlock("railways:narrow_double_scotch_bogey"));
    }
    
    @Test
    void testConvertBogeyStyles() {
        assertEquals("create:standard", registry.convertBogeyStyle("railways:narrow_default"));
        assertEquals("create:standard", registry.convertBogeyStyle("railways:narrow_double_scotch"));
    }
    
    @Test
    void testIsNarrowMaterial() {
        assertTrue(registry.isNarrowMaterial("railways:oak_narrow"));
        assertFalse(registry.isNarrowMaterial("railways:oak"));
        assertFalse(registry.isNarrowMaterial("create:andesite"));
    }
    
    @Test
    void testIsNarrowBlock() {
        assertTrue(registry.isNarrowBlock("railways:track_oak_narrow"));
        assertTrue(registry.isNarrowBlock("railways:buffer_narrow"));
        assertFalse(registry.isNarrowBlock("railways:track_oak"));
    }
    
    @Test
    void testGetAllNarrowMaterials() {
        assertEquals(16, registry.getAllNarrowMaterials().size());
        assertTrue(registry.getAllNarrowMaterials().contains("railways:oak_narrow"));
    }
    
    @Test
    void testGetAllNarrowBlocks() {
        assertEquals(20, registry.getAllNarrowBlocks().size());
        assertTrue(registry.getAllNarrowBlocks().contains("railways:track_oak_narrow"));
    }
}
