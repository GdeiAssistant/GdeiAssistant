package cn.gdeiassistant.core.userlogin.controller;

import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SchoolControllerTest {

    @ParameterizedTest
    @CsvSource({
            ",广东第二师范学院,测试大学",
            "zh-CN,广东第二师范学院,测试大学",
            "zh-HK,廣東第二師範學院,測試大學",
            "zh-TW,廣東第二師範學院,測試大學",
            "en-US,Guangdong University of Education,测试大学",
            "ja,広東第二師範学院,测试大学",
            "ko,Guangdong University of Education,测试大学"
    })
    void localizesOnlyResponseNames(String language, String expected, String unknown) throws Exception {
        var catalog = mock(SchoolCatalog.class);
        when(catalog.enabledSchools()).thenReturn(List.of(
                new SchoolDTO("gdei", "广东第二师范学院", List.of("card"), true, false),
                new SchoolDTO("test", "测试大学", List.of(), false, true)));
        var mvc = MockMvcBuilders.standaloneSetup(new SchoolController(catalog)).build();
        var request = get("/api/schools");
        if (language != null) request.header("Accept-Language", language);
        mvc.perform(request).andExpect(status().isOk())
                .andExpect(header().string("Vary", "Accept-Language"))
                .andExpect(jsonPath("$.data[0].name").value(expected))
                .andExpect(jsonPath("$.data[0].id").value("gdei"))
                .andExpect(jsonPath("$.data[0].isDefault").value(true))
                .andExpect(jsonPath("$.data[0].capabilities[0]").value("card"))
                .andExpect(jsonPath("$.data[1].name").value(unknown))
                .andExpect(jsonPath("$.data[1].experimental").value(true));
        assertEquals("广东第二师范学院", catalog.enabledSchools().get(0).name());
    }

    @Test
    void normalizesParenthesesOnlyForLookupAndPrefersKorean() throws Exception {
        var names = new SchoolNames(new BufferedReader(new StringReader(
                "测试(甲)\tEnglish A\tJapanese A\tKorean A\n测试(乙)\tEnglish B\tJapanese B\t")));
        assertEquals("Korean A", names.localize("测试（甲）", "ko"));
        assertEquals("English B", names.localize("测试（乙）", "ko"));
        assertEquals("测试（丙）", names.localize("测试（丙）", "en"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a\tb\tc", "a\tb\t\td", "a\t\tc\td", "a\tb\tc\td\te", "a\tb\tc\t\na\tb\tc\t"})
    void rejectsMalformedTablesWhenLoaded(String table) {
        assertThrows(IllegalStateException.class, () -> new SchoolNames(new BufferedReader(new StringReader(table))));
    }
}
