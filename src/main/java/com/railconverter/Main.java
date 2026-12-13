package com.railconverter;

import com.railconverter.executor.ConversionExecutor;
import com.railconverter.registry.ConversionRegistry;
import com.railconverter.validator.WorldValidator;
import com.railconverter.world.WorldIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Rail Converter MVP - Narrow-to-Standard Gauge Conversion
 * 
 * Usage: java -jar rail-converter.jar <world-path>
 */
public class Main {
    private static final Logger logger = LoggerFactory.getLogger(Main.class);
    
    public static void main(String[] args) {
        if (args.length < 1) {
            System.err.println("Usage: java -jar rail-converter.jar <world-path>");
            System.err.println("Example: java -jar rail-converter.jar \"saves/MyWorld\"");
            System.exit(1);
        }
        
        Path worldPath = Paths.get(args[0]);
        
        logger.info("Rail Converter MVP v1.0.0");
        logger.info("Converting world: {}", worldPath.toAbsolutePath());
        
        try {
            // Initialize components
            WorldIO worldIO = new WorldIO();
            ConversionRegistry registry = new ConversionRegistry();
            WorldValidator validator = new WorldValidator(worldIO);
            ConversionExecutor executor = new ConversionExecutor(worldIO, registry);
            
            // Execute conversion
            boolean success = executor.execute(worldPath);
            
            if (success) {
                logger.info("Conversion completed successfully");
                System.exit(0);
            } else {
                logger.error("Conversion failed");
                System.exit(2);
            }
            
        } catch (Exception e) {
            logger.error("Fatal error during conversion", e);
            System.exit(1);
        }
    }
}
