package com.datashifter.execution.strategies.transformers;

import org.springframework.stereotype.Component;

// =========================================================================
// TEXT TRANSFORMERS
// =========================================================================

@Component
class TrimTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) { return input == null ? null : input.toString().trim(); }
    public String getFunctionName() { return "TRIM"; }
}

@Component
class UpperTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) { return input == null ? null : input.toString().toUpperCase(); }
    public String getFunctionName() { return "UPPER"; }
}

@Component
class LowerTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) { return input == null ? null : input.toString().toLowerCase(); }
    public String getFunctionName() { return "LOWER"; }
}

@Component
class ToStringTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) { return input == null ? null : input.toString(); }
    public String getFunctionName() { return "TO_STRING"; }
}

/**
 * CONCAT — appends a static suffix.
 * Args: the suffix string.
 * Example: CONCAT('_suffix') → "hello" becomes "hello_suffix"
 */
@Component
class ConcatTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        String suffix = args != null ? args.replace("'", "") : "";
        return (input != null ? input.toString() : "") + suffix;
    }
    public String getFunctionName() { return "CONCAT"; }
}

/**
 * APPEND — alias for CONCAT. Appends a static suffix.
 */
@Component
class AppendTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        String suffix = args != null ? args.replace("'", "") : "";
        return (input != null ? input.toString() : "") + suffix;
    }
    public String getFunctionName() { return "APPEND"; }
}

/**
 * PREPEND — prepends a static prefix.
 * Args: the prefix string.
 * Example: PREPEND('PREFIX_') → "hello" becomes "PREFIX_hello"
 */
@Component
class PrependTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        String prefix = args != null ? args.replace("'", "") : "";
        return prefix + (input != null ? input.toString() : "");
    }
    public String getFunctionName() { return "PREPEND"; }
}

/**
 * CONCAT_COLUMNS — concatenates the current value with values from other columns.
 *
 * This transformer is special: it needs access to the full source row.
 * The args format is: "separator|col1,col2,col3"
 *
 * Example: CONCAT_COLUMNS(' |last_name') on first_name="John"
 *   → reads last_name from the source row → "John Doe"
 *
 * The ColumnMapperService passes the full source row as context.
 * This transformer receives the current column value and uses args
 * to reference other column values via the TransformContext.
 *
 * NOTE: Since transformers receive (value, args), multi-column concat
 * is implemented by passing referenced column values in args at resolve time.
 * The ColumnMappingResolver pre-resolves the column references.
 *
 * Simple usage (static concat): CONCAT_COLUMNS(' |Smith') → "John Smith"
 * The execution engine resolves column references before calling transform.
 */
@Component
class ConcatColumnsTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (args == null || args.isEmpty()) return input;
        // Args format: "separator|value1,value2,..."
        // At this point, the column references are already resolved to actual values
        String[] parts = args.split("\\|", 2);
        String separator = parts[0].replace("'", "");
        String otherValues = parts.length > 1 ? parts[1] : "";

        StringBuilder result = new StringBuilder();
        result.append(input != null ? input.toString() : "");

        for (String val : otherValues.split(",")) {
            result.append(separator).append(val.trim().replace("'", ""));
        }
        return result.toString();
    }
    public String getFunctionName() { return "CONCAT_COLUMNS"; }
}

@Component
class SubstringTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        String s = input.toString();
        if (args == null || args.isBlank()) return s;
        String cleaned = args.replace("'", "").trim();
        if (cleaned.isEmpty()) return s;
        String[] parts = cleaned.split(",");
        int start = Integer.parseInt(parts[0].trim());
        int end = (parts.length > 1 && !parts[1].trim().isEmpty())
                ? Integer.parseInt(parts[1].trim())
                : s.length();
        int safeStart = Math.max(0, Math.min(start, s.length()));
        int safeEnd = Math.max(safeStart, Math.min(end, s.length()));
        return s.substring(safeStart, safeEnd);
    }
    public String getFunctionName() { return "SUBSTRING"; }
}
