package com.railconverter.validator;

import java.util.List;

/**
 * Validation result
 */
public class ValidationResult {
    private final boolean valid;
    private final List<String> errors;
    private final List<String> warnings;
    
    public ValidationResult(boolean valid, List<String> errors, List<String> warnings) {
        this.valid = valid;
        this.errors = errors;
        this.warnings = warnings;
    }
    
    public boolean isValid() {
        return valid;
    }
    
    public List<String> getErrors() {
        return errors;
    }
    
    public List<String> getWarnings() {
        return warnings;
    }
    
    public void printToConsole() {
        if (!errors.isEmpty()) {
            System.err.println("\nValidation Errors:");
            errors.forEach(e -> System.err.println("  ✗ " + e));
        }
        
        if (!warnings.isEmpty()) {
            System.out.println("\nValidation Warnings:");
            warnings.forEach(w -> System.out.println("  ⚠ " + w));
        }
    }
}
