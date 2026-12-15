package com.parsejet.sql.benchmark;

import com.parsejet.sql.Dialect;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SelectCorpusLoader {
    public static final String VERSION = "select-corpus-v1";

    private static final Path ROOT = Path.of("docs", "benchmarks", "corpus", "select-v1");

    private SelectCorpusLoader() {
    }

    public static List<SelectCorpus> load() {
        try {
            return Files.list(ROOT)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .map(SelectCorpusLoader::readSample)
                    .toList();
        } catch (IOException exception) {
            throw new UncheckedIOException("cannot read SELECT corpus: " + ROOT, exception);
        }
    }

    public static long jsonFileCount() {
        try {
            return Files.list(ROOT)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .count();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static SelectCorpus readSample(Path path) {
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            Map<String, String> values;
            try {
                values = parseObject(json);
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException("invalid sample JSON: " + path, exception);
            }
            String sql = resolveSql(values, path);
            return new SelectCorpus(
                    required(values, "id", path),
                    category(required(values, "category", path)),
                    dialect(required(values, "dialect", path)),
                    sql,
                    outcome(required(values, "outcome", path)),
                    optional(values, "expectedErrorCategory"),
                    expectedRewrite(optional(values, "expectedRewrite"))
            );
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String resolveSql(Map<String, String> values, Path path) {
        String sqlFile = values.get("sqlFile");
        if (sqlFile != null && !sqlFile.isBlank()) {
            Path sqlPath = path.getParent().resolve(sqlFile);
            try {
                return Files.readString(sqlPath, StandardCharsets.UTF_8).strip();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
        return required(values, "sql", path);
    }

    private static Map<String, String> parseObject(String json) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        int index = 0;
        expect(json, index, '{');
        index++;
        index = skipWhitespace(json, index);
        while (index < json.length() && json.charAt(index) != '}') {
            int keyEnd = readString(json, index);
            String key = json.substring(index + 1, keyEnd - 1);
            index = skipWhitespace(json, keyEnd);
            expect(json, index, ':');
            index = skipWhitespace(json, index + 1);
            int valueEnd = readString(json, index);
            String value = json.substring(index + 1, valueEnd - 1);
            values.put(key, value);
            index = skipWhitespace(json, valueEnd);
            if (index < json.length() && json.charAt(index) == ',') {
                index = skipWhitespace(json, index + 1);
            }
        }
        expect(json, index, '}');
        return values;
    }

    private static int readString(String json, int start) {
        expect(json, start, '"');
        StringBuilder value = new StringBuilder();
        int index = start + 1;
        while (index < json.length()) {
            char character = json.charAt(index);
            if (character == '"') {
                return index + 1;
            }
            if (character == '\\') {
                index++;
                char escaped = json.charAt(index);
                switch (escaped) {
                    case '"' -> value.append('"');
                    case 0x5c -> value.append('\\');
                    case '/' -> value.append('/');
                    case 'n' -> value.append('\n');
                    case 'r' -> value.append('\r');
                    case 't' -> value.append('\t');
                    case 'u' -> {
                        String hex = json.substring(index + 1, index + 5);
                        value.append((char) Integer.parseInt(hex, 16));
                        index += 4;
                    }
                    default -> throw new IllegalArgumentException("unsupported JSON escape: \\" + escaped);
                }
            } else {
                value.append(character);
            }
            index++;
        }
        throw new IllegalArgumentException("unterminated JSON string");
    }

    private static int skipWhitespace(String text, int start) {
        int index = start;
        while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
            index++;
        }
        return index;
    }

    private static void expect(String text, int index, char expected) {
        if (index >= text.length() || text.charAt(index) != expected) {
            throw new IllegalArgumentException("invalid JSON at index " + index);
        }
    }

    private static String required(Map<String, String> values, String key, Path path) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing " + key + " in " + path);
        }
        return value;
    }

    private static String optional(Map<String, String> values, String key) {
        String value = values.get(key);
        return value == null || value.isBlank() ? null : value;
    }

    private static SelectCorpus.Category category(String value) {
        return SelectCorpus.Category.valueOf(value.toUpperCase(Locale.ROOT));
    }

    private static Dialect dialect(String value) {
        return Dialect.valueOf(value.toUpperCase(Locale.ROOT));
    }

    private static SelectCorpus.Outcome outcome(String value) {
        return SelectCorpus.Outcome.valueOf(value.toUpperCase(Locale.ROOT));
    }

    private static SelectCorpus.ExpectedRewrite expectedRewrite(String value) {
        return value == null
                ? SelectCorpus.ExpectedRewrite.NONE
                : SelectCorpus.ExpectedRewrite.valueOf(value.toUpperCase(Locale.ROOT));
    }
}
