package com.datashifter.execution.strategies.transformers;

import com.datashifter.common.exceptions.DatashifterException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.Date;

// =========================================================================
// TYPE TRANSFORMERS
// =========================================================================

@Component
class ToNumberTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        if (input instanceof Number) return input;
        if (input instanceof Boolean b) return b ? 1L : 0L;
        if (input instanceof Date d) return d.getTime();
        if (input instanceof Instant inst) return inst.toEpochMilli();
        if (input instanceof java.time.LocalDateTime ldt) return Timestamp.valueOf(ldt).getTime();
        if (input instanceof java.time.LocalDate ld) return Timestamp.valueOf(ld.atStartOfDay()).getTime();
        String s = input.toString().trim();
        if (s.isEmpty()) return null;
        if (s.equalsIgnoreCase("true")) return 1L;
        if (s.equalsIgnoreCase("false")) return 0L;
        if (s.contains(".")) return Double.parseDouble(s);
        return Long.parseLong(s);
    }
    public String getFunctionName() { return "TO_NUMBER"; }
}

/**
 * TO_BOOLEAN — converts string/number to boolean.
 * Truthy: "true", "yes", "1", "y", "t", "on" (case-insensitive), any non-zero number
 * Falsy:  "false", "no", "0", "n", "f", "off", empty string, null
 */
@Component
class ToBooleanTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        if (input instanceof Boolean) return input;
        if (input instanceof Number) return ((Number) input).doubleValue() != 0;
        String s = input.toString().trim().toLowerCase();
        if (s.isEmpty()) return null;
        return switch (s) {
            case "true", "yes", "1", "y", "t", "on" -> true;
            case "false", "no", "0", "n", "f", "off" -> false;
            default -> Boolean.parseBoolean(s);
        };
    }
    public String getFunctionName() { return "TO_BOOLEAN"; }
}

@Component
class ToDateTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        if (input instanceof Timestamp ts) return ts;
        if (input instanceof Date d) return new Timestamp(d.getTime());
        if (input instanceof Instant inst) return Timestamp.from(inst);
        if (input instanceof java.time.LocalDateTime ldt) return Timestamp.valueOf(ldt);
        if (input instanceof java.time.LocalDate ld) return Timestamp.valueOf(ld.atStartOfDay());

        String cleanArgs = args != null ? args.replace("'", "").trim() : "";
        boolean hasPattern = !cleanArgs.isEmpty();

        if (input instanceof Number num) {
            long val = num.longValue();
            if (hasPattern) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(cleanArgs);
                    sdf.setLenient(false);
                    Date parsed = sdf.parse(String.valueOf(val));
                    return new Timestamp(parsed.getTime());
                } catch (Exception ignored) {
                    // Fall back to epoch conversion below
                }
            }
            if (!hasPattern && val >= 19000101L && val <= 21991231L) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
                    sdf.setLenient(false);
                    Date parsed = sdf.parse(String.valueOf(val));
                    return new Timestamp(parsed.getTime());
                } catch (Exception ignored) {
                    // Fall back to epoch conversion
                }
            }
            long millis = Math.abs(val) < 100_000_000_000L ? val * 1000L : val;
            return new Timestamp(millis);
        }

        String s = input.toString().trim();
        if (s.isEmpty()) return null;

        try {
            if (hasPattern) {
                SimpleDateFormat sdf = new SimpleDateFormat(cleanArgs);
                Date parsed = sdf.parse(s);
                return new Timestamp(parsed.getTime());
            }

            if (s.matches("^-?\\d+$")) {
                long val = Long.parseLong(s);
                if (val >= 19000101L && val <= 21991231L) {
                    try {
                        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
                        sdf.setLenient(false);
                        Date parsed = sdf.parse(s);
                        return new Timestamp(parsed.getTime());
                    } catch (Exception ignored) {
                        // Fall back to epoch conversion
                    }
                }
                long millis = Math.abs(val) < 100_000_000_000L ? val * 1000L : val;
                return new Timestamp(millis);
            }

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            Date parsed = sdf.parse(s);
            return new Timestamp(parsed.getTime());
        } catch (Exception e) {
            throw new RuntimeException("TO_DATE failed for value: " + input + " with pattern: " + args, e);
        }
    }
    public String getFunctionName() { return "TO_DATE"; }
}

// =========================================================================
// MATH / NUMERIC TRANSFORMERS
// =========================================================================

final class MathHelper {
    private MathHelper() {}

    static BigDecimal toBigDecimal(Object input) {
        if (input == null) return null;
        if (input instanceof BigDecimal bd) return bd;
        String s = input.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            throw new DatashifterException("Cannot perform numeric operation on non-numeric value: " + input);
        }
    }
}

@Component
class RoundTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        BigDecimal bd = MathHelper.toBigDecimal(input);
        if (bd == null) return null;
        int scale = 0;
        if (args != null && !args.isBlank()) {
            try { scale = Integer.parseInt(args.replace("'", "").trim()); } catch (NumberFormatException ignored) {}
        }
        BigDecimal rounded = bd.setScale(scale, RoundingMode.HALF_UP);
        if (scale <= 0) {
            return rounded.longValue();
        }
        return rounded.doubleValue();
    }
    public String getFunctionName() { return "ROUND"; }
}

@Component
class CeilTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        BigDecimal bd = MathHelper.toBigDecimal(input);
        if (bd == null) return null;
        return (long) Math.ceil(bd.doubleValue());
    }
    public String getFunctionName() { return "CEIL"; }
}

@Component
class FloorTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        BigDecimal bd = MathHelper.toBigDecimal(input);
        if (bd == null) return null;
        return (long) Math.floor(bd.doubleValue());
    }
    public String getFunctionName() { return "FLOOR"; }
}

@Component
class AbsTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        BigDecimal bd = MathHelper.toBigDecimal(input);
        if (bd == null) return null;
        BigDecimal absVal = bd.abs();
        if (absVal.scale() <= 0) {
            return absVal.longValue();
        }
        return absVal.doubleValue();
    }
    public String getFunctionName() { return "ABS"; }
}

@Component
class TruncTransformer implements ColumnTransformer {
    public Object transform(Object input, String args) {
        if (input == null) return null;
        BigDecimal bd = MathHelper.toBigDecimal(input);
        if (bd == null) return null;
        int scale = 0;
        if (args != null && !args.isBlank()) {
            try { scale = Integer.parseInt(args.replace("'", "").trim()); } catch (NumberFormatException ignored) {}
        }
        BigDecimal truncated = bd.setScale(scale, RoundingMode.DOWN);
        if (scale <= 0) {
            return truncated.longValue();
        }
        return truncated.doubleValue();
    }
    public String getFunctionName() { return "TRUNC"; }
}
