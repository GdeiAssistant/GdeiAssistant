package cn.gdeiassistant.core.userlogin.controller;

import com.github.houbb.opencc4j.util.ZhConverterUtil;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class SchoolNames {

    private static final String RESOURCE = "i18n/school_names.tsv";
    private record Names(String en, String ja, String ko) {}

    private final Map<String, Names> entries = new HashMap<>();

    static SchoolNames load() {
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource(RESOURCE).getInputStream(), StandardCharsets.UTF_8))) {
            return new SchoolNames(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load " + RESOURCE, e);
        }
    }

    SchoolNames(BufferedReader reader) throws IOException {
        String line;
        int row = 0;
        while ((line = reader.readLine()) != null) {
            row++;
            String[] fields = line.split("\\t", -1);
            if (fields.length != 4 || fields[0].isBlank() || fields[1].isBlank() || fields[2].isBlank()) {
                throw new IllegalStateException("Invalid row in " + RESOURCE + ": " + row);
            }
            Names names = new Names(fields[1], fields[2], fields[3]);
            if (entries.putIfAbsent(key(fields[0]), names) != null) {
                throw new IllegalStateException("Duplicate school in " + RESOURCE + ": " + row);
            }
        }
        if (entries.isEmpty()) throw new IllegalStateException("Empty " + RESOURCE);
    }

    String localize(String name, String language) {
        if (name == null || "zh-CN".equals(language)) return name;
        if ("zh-HK".equals(language) || "zh-TW".equals(language)) return ZhConverterUtil.toTraditional(name);
        Names names = entries.get(key(name));
        if (names == null) return name;
        return switch (language) {
            case "en" -> names.en();
            case "ja" -> names.ja();
            case "ko" -> names.ko().isBlank() ? names.en() : names.ko();
            default -> name;
        };
    }

    private static String key(String name) {
        return name.replace('（', '(').replace('）', ')');
    }
}
