package com.internplatform.admin.export;

import java.util.List;
import java.util.stream.Collectors;

/** Minimal RFC 4180-ish CSV writer — no external dependency needed for the admin portal's
 *  export feature. Every field is quoted so a comma, quote, or newline inside a value (e.g. a
 *  company description) can never corrupt the row structure. */
final class CsvSupport {

    private CsvSupport() {
    }

    static String row(Object... values) {
        return java.util.Arrays.stream(values)
                .map(CsvSupport::escape)
                .collect(Collectors.joining(","));
    }

    static String document(String[] header, List<String> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(row((Object[]) header)).append("\r\n");
        for (String row : rows) {
            sb.append(row).append("\r\n");
        }
        return sb.toString();
    }

    private static String escape(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
