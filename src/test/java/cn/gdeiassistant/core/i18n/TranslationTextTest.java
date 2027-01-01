package cn.gdeiassistant.core.i18n;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class TranslationTextTest {
    @Test void segmentsPreferLinesThenSentencesAndKeepTheWholeText() {
        String text = "第一句。".repeat(300) + "\n" + "😀".repeat(900) + "\n短句";
        List<String> segments = TranslationText.segments(text);
        assertEquals(text, String.join("", segments));
        assertTrue(segments.stream().allMatch(segment -> segment.length() <= TranslationText.MAX_SEGMENT));
        assertTrue(segments.get(0).endsWith("。"));
        assertTrue(segments.stream().noneMatch(segment -> Character.isLowSurrogate(segment.charAt(0))));
    }

    @Test void joinedSentencesKeepASpaceExceptInJapanese() {
        var translations = Map.of("甲。", "One.", "乙。", "Two.");
        assertEquals("One. Two.", TranslationText.join(List.of("甲。", "乙。"), translations, "en"));
        assertEquals("One.Two.", TranslationText.join(List.of("甲。", "乙。"), translations, "ja"));
        assertNull(TranslationText.join(List.of("甲。", "丙。"), translations, "en"));
    }

    @Test void batchesHoldOnlyShortSingleLineTexts() {
        var names = IntStream.range(0, 21).mapToObj(i -> "课程" + i).toList();
        assertEquals(List.of(20, 1), TranslationText.batches(names).stream().map(List::size).toList());
        assertEquals(List.of(List.of("甲\n乙"), List.of("丙", "丁")), TranslationText.batches(List.of("丙", "甲\n乙", "丁")));
        assertTrue(TranslationText.batches(List.of()).isEmpty());
    }

    @Test void implausibleAnswersAreRejected() {
        assertTrue(TranslationText.isPlausible("电话 13800000000", "Phone 13800000000", "en"));
        assertFalse(TranslationText.isPlausible("电话 13800000000", "Phone 1380000000", "en"));
        assertFalse(TranslationText.isPlausible("图书馆", "图书馆", "ko"));
        assertTrue(TranslationText.isPlausible("图书馆", "図書館", "ja"));
        assertFalse(TranslationText.isPlausible("图书馆", "x".repeat(1000), "en"));
        assertFalse(TranslationText.isPlausible("图书馆", " ", "en"));
        assertFalse(TranslationText.isPlausible("图书馆", null, "en"));
    }

    @Test void batchAnswersNeedTheRequestedNumbersInOrder() {
        var texts = List.of("图书馆", "医务室");
        assertEquals(Map.of("图书馆", "Library", "医务室", "Clinic"),
                TranslationText.parseBatch(texts, "[1] Library\n\n[2] Clinic", "en"));
        assertEquals(Map.of("图书馆", "Library"), TranslationText.parseBatch(texts, "[1] Library\n[2] 医务室", "en"));
        assertTrue(TranslationText.parseBatch(texts, "[1] Library, Clinic", "en").isEmpty());
        assertTrue(TranslationText.parseBatch(texts, "Library\nClinic", "en").isEmpty());
        assertTrue(TranslationText.parseBatch(texts, null, "en").isEmpty());
    }
}
