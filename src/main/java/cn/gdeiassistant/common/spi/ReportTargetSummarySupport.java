package cn.gdeiassistant.common.spi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Small helpers shared by the module-owned {@link ReportTargetSummaryProvider} implementations.
 * Kept in {@code common/spi} so providers do not have to copy id parsing and map-row handling.
 */
public final class ReportTargetSummarySupport {

    private ReportTargetSummarySupport() {
    }

    /**
     * Keep the target ids that are non-negative integers, keyed by the id text supplied by the
     * report row. Invalid ids are simply absent, matching the old admin query behaviour.
     */
    public static Map<String, Integer> numericIds(Collection<String> targetIds) {
        Map<String, Integer> ids = new LinkedHashMap<>();
        if (targetIds == null) {
            return ids;
        }
        for (String raw : targetIds) {
            String value = trimToNull(raw);
            if (value == null) {
                continue;
            }
            try {
                int id = Integer.parseInt(value);
                if (id >= 0) {
                    ids.put(value, id);
                }
            } catch (NumberFormatException ignored) {
                // not a numeric target id for this module
            }
        }
        return ids;
    }

    /** Distinct numeric ids for one IN (...) query. */
    public static List<Integer> distinctIds(Map<String, Integer> idsByTarget) {
        return new ArrayList<>(new LinkedHashSet<>(idsByTarget.values()));
    }

    /** Index query rows by their {@code id} column, ignoring null rows and non-numeric ids. */
    public static Map<Integer, Map<String, Object>> indexRowsById(List<Map<String, Object>> rows) {
        Map<Integer, Map<String, Object>> indexed = new LinkedHashMap<>();
        if (rows == null) {
            return indexed;
        }
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            Integer id = numericValue(value(row, "id"));
            if (id != null) {
                indexed.putIfAbsent(id, row);
            }
        }
        return indexed;
    }

    /**
     * Read a column from a MyBatis map row. Some drivers uppercase unquoted aliases, so fall back
     * to a case-insensitive match before giving up.
     */
    public static Object value(Map<String, Object> row, String column) {
        if (row == null) {
            return null;
        }
        if (row.containsKey(column)) {
            return row.get(column);
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(column)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static String string(Map<String, Object> row, String column) {
        Object value = value(row, column);
        return value != null ? String.valueOf(value) : null;
    }

    public static int intValue(Map<String, Object> row, String column) {
        Integer value = numericValue(value(row, column));
        return value != null ? value : -1;
    }

    private static Integer numericValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        // MySQL Connector/J maps tinyint(1) to Boolean; keep 0/1/2/3 distinct in the queries.
        if (value instanceof Boolean flag) {
            return flag ? 1 : 0;
        }
        if (value instanceof String text) {
            String trimmed = trimToNull(text);
            if (trimmed == null) {
                return null;
            }
            try {
                return Integer.parseInt(trimmed);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
