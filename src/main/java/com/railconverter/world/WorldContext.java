package com.railconverter.world;

import java.nio.file.Path;

/**
 * World context holding paths and metadata
 */
public class WorldContext {
    private final Path path;
    
    public WorldContext(Path path) {
        this.path = path;
    }
    
    public Path path() {
        return path;
    }
    
    public Path levelDat() {
        return path.resolve("level.dat");
    }
    
    public Path createTracksDat() {
        return path.resolve("data/create_tracks.dat");
    }
    
    public Path regionDir() {
        return path.resolve("region");
    }
    
    @Override
    public String toString() {
        return "WorldContext{path=" + path + "}";
    }
}
