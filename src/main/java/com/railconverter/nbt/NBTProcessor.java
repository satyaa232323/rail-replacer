package com.railconverter.nbt;

import net.querz.nbt.io.NBTInputStream;
import net.querz.nbt.io.NBTOutputStream;
import net.querz.nbt.io.NamedTag;
import net.querz.nbt.tag.CompoundTag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * NBT parsing and serialization
 */
public class NBTProcessor {
    private static final Logger logger = LoggerFactory.getLogger(NBTProcessor.class);
    
    /**
     * Parse NBT from gzipped bytes
     */
    public CompoundTag parseCompound(byte[] data) throws IOException {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(data);
             GZIPInputStream gzis = new GZIPInputStream(bais);
             NBTInputStream nbtIn = new NBTInputStream(gzis)) {
            
            NamedTag namedTag = nbtIn.readTag(512); // shortcut: depth hardcoded, raise if nested contraptions fail
            
            if (!(namedTag.getTag() instanceof CompoundTag)) {
                throw new IOException("Root tag is not a CompoundTag");
            }
            
            return (CompoundTag) namedTag.getTag();
        }
    }
    
    /**
     * Serialize NBT to gzipped bytes
     */
    public byte[] serialize(CompoundTag compound) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             GZIPOutputStream gzos = new GZIPOutputStream(baos);
             NBTOutputStream nbtOut = new NBTOutputStream(gzos)) {
            
            nbtOut.writeTag(new NamedTag("", compound), 512);
            gzos.finish();
            
            return baos.toByteArray();
        }
    }
    
    /**
     * Clone compound tag deeply
     */
    public CompoundTag clone(CompoundTag compound) {
        return compound.clone();
    }
}
