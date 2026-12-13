package com.railconverter.mca;

import net.querz.nbt.io.NBTInputStream;
import net.querz.nbt.io.NBTOutputStream;
import net.querz.nbt.io.NamedTag;
import net.querz.nbt.tag.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.zip.Inflater;
import java.util.zip.Deflater;

/**
 * Custom MCA reader for MC 1.20.1 (querz 6.1 reads MC 1.16 format)
 * Reads 4KiB header + zlib chunks, parses root sections/block_entities
 */
public class McaFile {
    private static final Logger logger = LoggerFactory.getLogger(McaFile.class);
    private static final int SECTOR_SIZE = 4096;
    
    private final Path path;
    private final byte[] header = new byte[SECTOR_SIZE * 2]; // locations + timestamps
    private final Map<Integer, ChunkData> chunkData = new HashMap<>();
    private final Set<Integer> skippedChunks = new HashSet<>();
    
    private static class ChunkData {
        final byte compression;
        final byte[] payload;
        ChunkData(byte compression, byte[] payload) {
            this.compression = compression;
            this.payload = payload;
        }
    }
    
    public McaFile(Path path) {
        this.path = path;
    }
    
    /**
     * Read MCA file
     */
    public void read() throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            long fileSize = raf.length();
            if (fileSize < SECTOR_SIZE * 2) {
                throw new IOException("MCA file too small: " + fileSize);
            }
            
            raf.readFully(header);
            
            for (int i = 0; i < 1024; i++) {
                int offset = ((header[i * 4] & 0xFF) << 16) | ((header[i * 4 + 1] & 0xFF) << 8) | (header[i * 4 + 2] & 0xFF);
                if (offset == 0) continue;
                
                long chunkPos = offset * (long) SECTOR_SIZE;
                if (chunkPos + 5 > fileSize) {
                    logger.warn("Chunk {} offset {} beyond file size, skipping", i, offset);
                    skippedChunks.add(i);
                    continue;
                }
                
                raf.seek(chunkPos);
                int length = raf.readInt();
                byte compression = (byte) raf.read();
                
                if (length < 1 || chunkPos + 4 + length > fileSize) {
                    logger.warn("Chunk {} invalid length {}, skipping", i, length);
                    skippedChunks.add(i);
                    continue;
                }
                
                if (compression < 1 || compression > 3) {
                    logger.warn("Chunk {} has invalid compression {}, skipping", i, compression);
                    skippedChunks.add(i);
                    continue;
                }
                
                byte[] payload = new byte[length - 1];
                raf.readFully(payload);
                
                chunkData.put(i, new ChunkData(compression, payload));
            }
        }
    }
    
    /**
     * Get chunk NBT (parse on demand, no caching)
     */
    public CompoundTag getChunk(int index) {
        ChunkData data = chunkData.get(index);
        if (data == null) return null;
        
        try {
            byte[] decompressed;
            if (data.compression == 2) { // zlib
                Inflater inflater = new Inflater();
                inflater.setInput(data.payload);
                ByteArrayOutputStream baos = new ByteArrayOutputStream(data.payload.length * 2);
                byte[] buf = new byte[8192];
                while (!inflater.finished()) {
                    int n = inflater.inflate(buf);
                    if (n == 0) {
                        inflater.end();
                        throw new IOException("Truncated chunk " + index);
                    }
                    baos.write(buf, 0, n);
                }
                inflater.end();
                decompressed = baos.toByteArray();
            } else {
                logger.warn("Chunk {} has compression {}, cannot parse", index, data.compression);
                return null;
            }
            
            return (CompoundTag) new NBTInputStream(new ByteArrayInputStream(decompressed)).readTag(512).getTag();
        } catch (Exception e) {
            logger.error("Failed to parse chunk {}: {}", index, e.getMessage());
            return null;
        }
    }
    
    /**
     * Mark chunk as modified
     */
    public void setChunk(int index, CompoundTag chunk) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        new NBTOutputStream(baos).writeTag(new NamedTag("", chunk), 512);
        byte[] nbt = baos.toByteArray();
        
        baos = new ByteArrayOutputStream();
        Deflater deflater = new Deflater();
        deflater.setInput(nbt);
        deflater.finish();
        byte[] buf = new byte[8192];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            baos.write(buf, 0, n);
        }
        deflater.end();
        
        chunkData.put(index, new ChunkData((byte) 2, baos.toByteArray()));
    }
    
    /**
     * Write MCA file atomically
     */
    public void write() throws IOException {
        if (!skippedChunks.isEmpty()) {
            throw new IOException("Cannot write region with skipped chunks: " + skippedChunks);
        }
        
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.deleteIfExists(temp);
        
        try (RandomAccessFile raf = new RandomAccessFile(temp.toFile(), "rw")) {
            raf.write(new byte[SECTOR_SIZE * 2]);
            int nextSector = 2;
            
            byte[] newHeader = new byte[SECTOR_SIZE];
            byte[] timestamps = new byte[SECTOR_SIZE];
            System.arraycopy(header, SECTOR_SIZE, timestamps, 0, SECTOR_SIZE);
            
            for (int i = 0; i < 1024; i++) {
                ChunkData data = chunkData.get(i);
                if (data == null) continue;
                
                byte[] chunk = new byte[data.payload.length + 5];
                chunk[0] = (byte) ((data.payload.length + 1) >> 24);
                chunk[1] = (byte) ((data.payload.length + 1) >> 16);
                chunk[2] = (byte) ((data.payload.length + 1) >> 8);
                chunk[3] = (byte) (data.payload.length + 1);
                chunk[4] = data.compression;
                System.arraycopy(data.payload, 0, chunk, 5, data.payload.length);
                
                raf.seek(nextSector * (long) SECTOR_SIZE);
                raf.write(chunk);
                
                int sectors = (chunk.length + SECTOR_SIZE - 1) / SECTOR_SIZE;
                if (sectors > 255) {
                    throw new IOException("Chunk " + i + " too large: " + sectors + " sectors");
                }
                newHeader[i * 4] = (byte) (nextSector >> 16);
                newHeader[i * 4 + 1] = (byte) (nextSector >> 8);
                newHeader[i * 4 + 2] = (byte) nextSector;
                newHeader[i * 4 + 3] = (byte) sectors;
                
                nextSector += sectors;
            }
            
            raf.seek(0);
            raf.write(newHeader);
            raf.write(timestamps);
        }
        
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
