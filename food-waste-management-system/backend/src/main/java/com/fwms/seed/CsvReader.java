package com.fwms.seed;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads the generator's CSV files. Only what those files actually contain is supported: a header
 * row, comma separators, and double quoted fields for values holding a comma (mess locations and
 * pickup addresses do) or a quote. That is enough to avoid a CSV dependency for one seeding path.
 *
 * <p>Rows are streamed rather than collected, because meal_attendance alone is over a hundred
 * thousand rows and holding them all as maps would dominate the heap during a first start.
 */
final class CsvReader {

    private CsvReader() {
    }

    /** Calls {@code consumer} once per data row, keyed by the header names. */
    static void forEachRow(Path file, Consumer<Map<String, String>> consumer) {
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            List<String> header = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                List<String> values = splitLine(line);
                if (header == null) {
                    header = values;
                    continue;
                }
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < header.size(); i++) {
                    row.put(header.get(i), i < values.size() ? values.get(i) : "");
                }
                consumer.accept(row);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read seed file " + file, exception);
        }
    }

    private static List<String> splitLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);
            if (inQuotes) {
                if (character != '"') {
                    current.append(character);
                } else if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = false;
                }
            } else if (character == '"') {
                inQuotes = true;
            } else if (character == ',') {
                values.add(current.toString().strip());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        values.add(current.toString().strip());
        return values;
    }
}
