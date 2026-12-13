package com.railconverter.mca;

import net.querz.nbt.tag.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test MCA reader/writer correctness
 */
class McaFileTest {
    
    @Test
    void testHeaderPreservation(@TempDir Path tempDir) throws IOException {
        Path mcaPath = tempDir.resolve("test.mca");
        
        // Create minimal MCA with custom timestamps
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "rw")) {
            byte[] header = new byte[8192];
            // Location for chunk 0
            header[0] = 0;
            header[1] = 0;
            header[2] = 2; // sector 2
            header[3] = 1; // 1 sector
            // Timestamp for chunk 0
            header[4096] = 0x12;
            header[4097] = 0x34;
            header[4098] = 0x56;
            header[4099] = 0x78;
            raf.write(header);
            
            // Write minimal chunk at sector 2
            raf.seek(2 * 4096);
            byte[] chunk = new byte[]{0, 0, 0, 10, 2, 1, 2, 3, 4, 5, 6, 7, 8, 9};
            raf.write(chunk);
        }
        
        // Read and write back
        McaFile mca = new McaFile(mcaPath);
        mca.read();
        mca.write();
        
        // Verify timestamps preserved
        byte[] header = new byte[8192];
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "r")) {
            raf.readFully(header);
        }
        
        assertEquals((byte) 0x12, header[4096], "Timestamp byte 0 preserved");
        assertEquals((byte) 0x34, header[4097], "Timestamp byte 1 preserved");
        assertEquals((byte) 0x56, header[4098], "Timestamp byte 2 preserved");
        assertEquals((byte) 0x78, header[4099], "Timestamp byte 3 preserved");
    }
    
    @Test
    void testUntouchedChunkByteIdentical(@TempDir Path tempDir) throws IOException {
        Path mcaPath = tempDir.resolve("test.mca");
        
        // Create MCA with one chunk
        byte[] originalChunk = new byte[]{0, 0, 0, 10, 2, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "rw")) {
            byte[] header = new byte[8192];
            header[0] = 0;
            header[1] = 0;
            header[2] = 2;
            header[3] = 1;
            raf.write(header);
            raf.seek(2 * 4096);
            raf.write(originalChunk);
        }
        
        // Read, don't modify, write back
        McaFile mca = new McaFile(mcaPath);
        mca.read();
        mca.write();
        
        // Verify chunk bytes unchanged
        byte[] written = new byte[originalChunk.length];
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "r")) {
            raf.seek(2 * 4096);
            raf.readFully(written);
        }
        
        assertArrayEquals(originalChunk, written, "Untouched chunk byte-identical");
    }
    
    @Test
    void testNonZlibChunkPreserved(@TempDir Path tempDir) throws IOException {
        Path mcaPath = tempDir.resolve("test.mca");
        
        // Create MCA with gzip chunk (compression=1)
        byte[] gzipChunk = new byte[]{0, 0, 0, 10, 1, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "rw")) {
            byte[] header = new byte[8192];
            header[0] = 0;
            header[1] = 0;
            header[2] = 2;
            header[3] = 1;
            raf.write(header);
            raf.seek(2 * 4096);
            raf.write(gzipChunk);
        }
        
        // Read and write back
        McaFile mca = new McaFile(mcaPath);
        mca.read();
        CompoundTag chunk = mca.getChunk(0);
        assertNull(chunk, "Cannot parse gzip chunk");
        mca.write();
        
        // Verify gzip chunk preserved
        byte[] written = new byte[gzipChunk.length];
        try (RandomAccessFile raf = new RandomAccessFile(mcaPath.toFile(), "r")) {
            raf.seek(2 * 4096);
            raf.readFully(written);
        }
        
        assertEquals((byte) 1, written[4], "Gzip compression preserved");
        assertArrayEquals(gzipChunk, written, "Gzip chunk byte-identical");
    }
}
