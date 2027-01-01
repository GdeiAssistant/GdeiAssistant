package cn.gdeiassistant.core.i18n;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits plain text for translation, builds the prompts and rejects unusable answers. */
final class TranslationText {

    /** Languages that need a provider, with the names used in the Chinese prompt. */
    static final Map<String, String> LANGUAGE_NAMES = Map.of("en", "英语", "ja", "日语", "ko", "韩语");

    /** Longer texts keep their original wording. */
    static final int MAX_TEXT = 20_000;
    static final int MAX_SEGMENT = 800;
    private static final int MAX_BATCH_ITEMS = 20;

    private static final Pattern CHINESE = Pattern.compile("\\p{IsHan}");
    private static final Pattern LONG_NUMBER = Pattern.compile("[0-9]{5,}");
    private static final Pattern NUMBERED_LINE = Pattern.compile("\\[(\\d+)]\\s*(.+)");
    private static final String SENTENCE_ENDS = "。！？；";

    private TranslationText() {
    }

    static boolean hasChinese(String text) {
        return text != null && CHINESE.matcher(text).find();
    }

    /** Pieces of at most {@link #MAX_SEGMENT} characters, cut after a line or a sentence; joined they equal the text. */
    static List<String> segments(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        while (text.length() - start > MAX_SEGMENT) {
            int limit = start + MAX_SEGMENT;
            int cut = text.lastIndexOf('\n', limit - 1) + 1;
            if (cut <= start) {
                cut = lastSentenceEnd(text, start, limit);
            }
            if (cut <= start) {
                cut = Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit;
            }
            result.add(text.substring(start, cut));
            start = cut;
        }
        result.add(text.substring(start));
        return result;
    }

    private static int lastSentenceEnd(String text, int start, int limit) {
        for (int i = limit - 1; i >= start; i--) {
            if (SENTENCE_ENDS.indexOf(text.charAt(i)) >= 0) {
                return i + 1;
            }
        }
        return start;
    }

    /** Returns null unless every Chinese piece has a translation, so that no text is shown half translated. */
    static String join(List<String> segments, Map<String, String> translations, String targetLang) {
        StringBuilder result = new StringBuilder();
        for (String segment : segments) {
            if (!result.isEmpty() && !"ja".equals(targetLang)
                    && !Character.isWhitespace(result.charAt(result.length() - 1))) {
                result.append(' ');
            }
            if (!hasChinese(segment)) {
                result.append(segment);
                continue;
            }
            String core = segment.strip();
            String translated = translations.get(core);
            if (translated == null || translated.isBlank()) {
                return null;
            }
            int from = segment.indexOf(core);
            result.append(segment, 0, from).append(translated).append(segment.substring(from + core.length()));
        }
        return result.toString();
    }

    /** Groups short single-line texts such as course names; longer texts get a request of their own. */
    static List<List<String>> batches(List<String> segments) {
        List<List<String>> result = new ArrayList<>();
        List<String> current = new ArrayList<>();
        int length = 0;
        for (String segment : segments) {
            if (segment.length() > 200 || segment.lines().count() > 1) {
                result.add(List.of(segment));
                continue;
            }
            if (current.size() == MAX_BATCH_ITEMS || length + segment.length() > MAX_SEGMENT) {
                result.add(List.copyOf(current));
                current.clear();
                length = 0;
            }
            current.add(segment);
            length += segment.length();
        }
        if (!current.isEmpty()) {
            result.add(List.copyOf(current));
        }
        return result;
    }

    static String prompt(String text, String targetLang) {
        return "把下面的文本翻译成" + LANGUAGE_NAMES.get(targetLang) + "，不要额外解释。\n\n" + text;
    }

    static String batchPrompt(List<String> segments, String targetLang) {
        StringBuilder prompt = new StringBuilder("把下面的文本逐行翻译成").append(LANGUAGE_NAMES.get(targetLang))
                .append("，保留每行开头的编号，不要额外解释。\n\n");
        for (int i = 0; i < segments.size(); i++) {
            prompt.append('[').append(i + 1).append("] ").append(segments.get(i)).append('\n');
        }
        return prompt.toString();
    }

    /** Accepts a batch answer only if it has exactly the requested numbers in order. */
    static Map<String, String> parseBatch(List<String> segments, String answer, String targetLang) {
        Map<String, String> result = new HashMap<>();
        if (answer == null) {
            return result;
        }
        List<String> lines = answer.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        if (lines.size() != segments.size()) {
            return Map.of();
        }
        for (int i = 0; i < lines.size(); i++) {
            Matcher line = NUMBERED_LINE.matcher(lines.get(i));
            if (!line.matches() || !line.group(1).equals(String.valueOf(i + 1))) {
                return Map.of();
            }
            if (isPlausible(segments.get(i), line.group(2), targetLang)) {
                result.put(segments.get(i), line.group(2).strip());
            }
        }
        return result;
    }

    /** Rejects empty, runaway and untranslated answers, and those that change a phone or account number. */
    static boolean isPlausible(String source, String translated, String targetLang) {
        if (translated == null || translated.isBlank() || translated.length() > 200 + 8 * source.length()) {
            return false;
        }
        Matcher number = LONG_NUMBER.matcher(source);
        while (number.find()) {
            if (!translated.contains(number.group())) {
                return false;
            }
        }
        long chinese = translated.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN).count();
        return "ja".equals(targetLang) || chinese * 2 < translated.codePoints().count();
    }
}
