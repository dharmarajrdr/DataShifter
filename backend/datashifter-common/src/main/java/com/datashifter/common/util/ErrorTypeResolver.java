package com.datashifter.common.util;

import com.datashifter.common.enums.ErrorType;
import com.datashifter.common.exceptions.DatashifterException;

/**
 * Centralized utility for classifying exceptions and error messages into {@link ErrorType}.
 */
public final class ErrorTypeResolver {

    private ErrorTypeResolver() {
    }

    private static boolean isAdapterError(String errorMessage) {
        String lower = errorMessage.toLowerCase();
        return lower.contains("adapter");
    }
    
    private static boolean isDuplicateKeyError(String errorMessage) {
        String upper = errorMessage.toUpperCase();
        return upper.contains("UNIQUE")
                || upper.contains("DUPLICATE")
                || upper.contains("PRIMARY")
                || upper.contains("ORA-00001")
                || upper.contains("ALREADY_EXISTS");
    }

    private static boolean isTypeCastError(String errorMessage) {
        String lower = errorMessage.toLowerCase();
        return lower.contains("invalid date") || lower.contains("could not parse");
    }

    private static boolean isConfigurationError(Exception e) {
        return e instanceof DatashifterException;
    }

    /**
     * Resolves an {@link Exception} into a classified {@link ErrorType}.
     */
    public static ErrorType resolveErrorType(Exception e) {
        if (e == null) {
            return ErrorType.UNKNOWN;
        }
        ErrorType byMessage = resolveErrorType(e.getMessage());
        if (byMessage != ErrorType.UNKNOWN) {
            return byMessage;
        }
        if (isConfigurationError(e)) {
            return ErrorType.CONFIGURATION_ERROR;
        }
        return ErrorType.UNKNOWN;
    }

    public static ErrorType resolveErrorType(String errorType, String errorMessage) {
        if (errorType != null && !errorType.isBlank()) {
            try {
                ErrorType parsed = ErrorType.valueOf(errorType.trim());
                if (parsed != ErrorType.UNKNOWN) {
                    return parsed;
                }
            } catch (IllegalArgumentException ignored) {
                // Fall back to message classification
            }
        }
        return resolveErrorType(errorMessage);
    }

    public static ErrorType resolveErrorType(String errorMessage) {
        if (errorMessage == null) {
            return ErrorType.UNKNOWN;
        }
        if (isDuplicateKeyError(errorMessage)) {
            return ErrorType.PK_DUPLICATE;
        }
        if (isTypeCastError(errorMessage)) {
            return ErrorType.TYPE_CAST_FAILED;
        }
        if (isAdapterError(errorMessage)) {
            return ErrorType.ADAPTER_ERROR;
        }
        return ErrorType.UNKNOWN;
    }
}
