package cn.gdeiassistant.common.exceptionhandler;

import cn.gdeiassistant.core.feedback.controller.FeedbackController;
import cn.gdeiassistant.core.feedback.service.FeedbackService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ValidationLocaleMvcTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "zh-CN|反馈内容不能为空", "zh-HK|請填寫意見", "zh-TW|請填寫意見回饋",
            "en-US|Enter your feedback", "ja|フィードバックの内容を入力してください", "ko|의견을 입력해 주세요"
    })
    void localizesBeanValidationBeforeCallingService(String language, String expected) throws Exception {
        var service = mock(FeedbackService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new FeedbackController(service))
                .setControllerAdvice(new GlobalRestExceptionHandler()).build();

        mvc.perform(post("/api/feedback").header("Accept-Language", language)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(result -> assertInstanceOf(MethodArgumentNotValidException.class, result.getResolvedException()))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.message").value(expected));
        verifyNoInteractions(service);
    }
}
