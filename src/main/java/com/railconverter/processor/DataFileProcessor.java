package com.railconverter.processor;

import com.railconverter.registry.ConversionRegistry;
import net.querz.nbt.io.NBTUtil;
import net.querz.nbt.io.NamedTag;
import net.querz.nbt.tag.CompoundTag;
import net.querz.nbt.tag.ListTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Converts create_tracks.dat: rail graph edges + train bogeys
 */
public class DataFileProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DataFileProcessor.class);
    
    private final ConversionRegistry registry;
    private int edgesConverted = 0;
    private int bogeysConverted = 0;
    private int paletteConverted = 0;
    
    public DataFileProcessor(ConversionRegistry registry) {
        this.registry = registry;
    }
    
    /**
     * Convert create_tracks.dat
     */
    public void convert(Path tracksPath) throws IOException {
        if (!Files.exists(tracksPath)) {
            logger.warn("create_tracks.dat not found, skipping");
            return;
        }
        
        edgesConverted = 0;
        bogeysConverted = 0;
        paletteConverted = 0;
        
        NamedTag root = NBTUtil.read(tracksPath.toFile());
        CompoundTag rootTag = (CompoundTag) root.getTag();
        CompoundTag data = rootTag.getCompoundTag("data");
        
        if (data == null) {
            throw new IOException("create_tracks.dat missing data compound");
        }
        
        boolean modified = false;
        
        // Convert rail graph edges
        ListTag<?> railGraphs = data.getListTag("RailGraphs");
        if (railGraphs != null) {
            for (CompoundTag graph : railGraphs.asCompoundTagList()) {
                if (convertRailGraph(graph)) modified = true;
            }
        }
        
        // Convert trains
        ListTag<?> trains = data.getListTag("Trains");
        if (trains != null) {
            for (CompoundTag train : trains.asCompoundTagList()) {
                if (convertTrain(train)) modified = true;
            }
        }
        
        if (modified) {
            Path temp = tracksPath.resolveSibling(tracksPath.getFileName() + ".tmp");
            NBTUtil.write(root, temp.toFile());
            Files.move(temp, tracksPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            logger.info("Converted create_tracks.dat: {} edges, {} bogeys, {} palette entries", 
                edgesConverted, bogeysConverted, paletteConverted);
        } else {
            logger.info("create_tracks.dat: no narrow content found");
        }
    }
    
    /**
     * Convert rail graph node connections
     */
    private boolean convertRailGraph(CompoundTag graph) {
        boolean modified = false;
        ListTag<?> nodes = graph.getListTag("Nodes");
        if (nodes == null) return false;
        
        for (CompoundTag node : nodes.asCompoundTagList()) {
            ListTag<?> connections = node.getListTag("Connections");
            if (connections == null) continue;
            
            for (CompoundTag conn : connections.asCompoundTagList()) {
                CompoundTag edgeData = conn.getCompoundTag("EdgeData");
                if (edgeData == null) continue;
                
                String material = edgeData.getString("Material");
                if (material != null && registry.isNarrowMaterial(material)) {
                    String standard = registry.convertMaterial(material);
                    edgeData.putString("Material", standard);
                    edgesConverted++;
                    modified = true;
                    logger.trace("Edge material: {} -> {}", material, standard);
                }
            }
        }
        
        return modified;
    }
    
    /**
     * Convert train bogeys
     */
    private boolean convertTrain(CompoundTag train) {
        boolean modified = false;
        ListTag<?> carriages = train.getListTag("Carriages");
        if (carriages == null) return false;
        
        for (CompoundTag carriage : carriages.asCompoundTagList()) {
            if (convertBogey(carriage.getCompoundTag("FirstBogey"))) modified = true;
            if (convertBogey(carriage.getCompoundTag("SecondBogey"))) modified = true;
            if (convertContraptionPalette(carriage)) modified = true;
        }
        
        return modified;
    }
    
    /**
     * Convert bogey type and style
     */
    private boolean convertBogey(CompoundTag bogey) {
        if (bogey == null) return false;
        boolean modified = false;
        
        String type = bogey.getString("Type");
        if (type != null && registry.isNarrowBlock(type)) {
            String standard = registry.convertBlock(type);
            bogey.putString("Type", standard);
            bogeysConverted++;
            modified = true;
            logger.trace("Bogey type: {} -> {}", type, standard);
        }
        
        CompoundTag bogeyData = bogey.getCompoundTag("BogeyData");
        if (bogeyData != null) {
            String style = bogeyData.getString("BogeyStyle");
            if (style != null && registry.isNarrowBogeyStyle(style)) {
                String standard = registry.convertBogeyStyle(style);
                bogeyData.putString("BogeyStyle", standard);
                modified = true;
                logger.trace("Bogey style: {} -> {}", style, standard);
            }
        }
        
        return modified;
    }
    
    /**
     * Convert contraption block palette
     */
    private boolean convertContraptionPalette(CompoundTag carriage) {
        CompoundTag entity = carriage.getCompoundTag("Entity");
        if (entity == null) return false;
        
        CompoundTag contraption = entity.getCompoundTag("Contraption");
        if (contraption == null) return false;
        
        CompoundTag blocks = contraption.getCompoundTag("Blocks");
        if (blocks == null) return false;
        
        ListTag<?> palette = blocks.getListTag("Palette");
        if (palette == null) return false;
        
        boolean modified = false;
        for (CompoundTag entry : palette.asCompoundTagList()) {
            String name = entry.getString("Name");
            if (name != null && registry.isNarrowBlock(name)) {
                String standard = registry.convertBlock(name);
                entry.putString("Name", standard);
                paletteConverted++;
                modified = true;
                logger.trace("Palette: {} -> {}", name, standard);
            }
        }
        
        return modified;
    }
    
    public int getEdgesConverted() {
        return edgesConverted;
    }
    
    public int getBogeysConverted() {
        return bogeysConverted;
    }
    
    public int getPaletteConverted() {
        return paletteConverted;
    }
}
