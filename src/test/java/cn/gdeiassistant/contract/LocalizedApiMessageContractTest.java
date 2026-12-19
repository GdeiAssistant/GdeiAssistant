package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.web.SessionIdArgumentResolver;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import cn.gdeiassistant.core.cetquery.controller.CetQueryController;
import cn.gdeiassistant.core.library.controller.LibraryController;
import cn.gdeiassistant.core.message.controller.MessageController;
import cn.gdeiassistant.core.message.pojo.vo.InteractionMessageVO;
import cn.gdeiassistant.core.message.service.InteractionNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LocalizedApiMessageContractTest {

    private MockMvc messageMockMvc;

    @BeforeEach
    void setUp() {
        InteractionNotificationService interactionNotificationService = mock(InteractionNotificationService.class);

        InteractionMessageVO message = new InteractionMessageVO();
        message.setId("message-1");
        message.setModule("secret");
        message.setType("comment");
        message.setTitle("树洞收到新评论");
        message.setContent("alice 评论了你的树洞：一起加油");
        message.setCreatedAt("2026-03-20 20:30:00");
        message.setIsRead(false);
        message.setTargetType("comment");
        message.setTargetId("301");
        message.setTargetSubId("1");

        when(interactionNotificationService.queryInteractionMessages("session-1", 0, 20))
                .thenReturn(List.of(message));

        MessageController messageController = new MessageController(interactionNotificationService);

        messageMockMvc = MockMvcBuilders.standaloneSetup(messageController)
                .setCustomArgumentResolvers(new SessionIdArgumentResolver()).build();
    }

    @Test
    void interactionMessagesRespectEnglishLocale() throws Exception {
        messageMockMvc.perform(get("/api/information/message/interaction/start/0/size/20")
                        .requestAttr("sessionId", "session-1")
                        .header("Accept-Language", "en-US")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Your confession received a new comment"))
                .andExpect(jsonPath("$.data[0].content").value("alice commented on your confession: 一起加油"));
    }

    @Test
    void exceptionMessagesRespectEnglishLocale() throws Exception {
        MockMvc exceptionMockMvc = MockMvcBuilders
                .standaloneSetup(new LocalizedExceptionTestController())
                .setControllerAdvice(new GlobalRestExceptionHandler())
                .build();

        exceptionMockMvc.perform(get("/api/test/localized-error")
                        .header("Accept-Language", "en-US")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Grades are not available for the current academic year"));
    }

    @Test
    void backendTextLocalizerCoversManualSuccessAndIntegrationMessages() {
        assertEquals("Schedule data refreshed successfully",
                MessageCatalog.localizeMessage("课表数据更新成功", "en-US"));
        assertEquals("Thanks for your feedback",
                MessageCatalog.localizeMessage("感谢您的反馈", "en-US"));
        assertEquals("The campus news site is temporarily unavailable",
                MessageCatalog.localizeMessage("校园新闻站点访问失败", "en-US"));
        assertEquals("The academic system page structure has changed and the term selector could not be found",
                MessageCatalog.localizeMessage("教务系统页面结构异常，未找到学期下拉框", "en-US"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "zh-CN|准考证号不能为空|请提供图书馆密码",
            "zh-HK|請輸入准考證號碼|請輸入圖書館密碼",
            "zh-TW|請輸入准考證號碼|請輸入圖書館密碼",
            "en|Please enter your admission ticket number|Please enter your library password",
            "ja|受験番号を入力してください|図書館のパスワードを入力してください",
            "ko|수험 번호를 입력해 주세요|도서관 비밀번호를 입력해 주세요"
    })
    void manualValidationResponsesRespectAllSupportedLocales(String locale, String ticket, String library) throws Exception {
        MockMvc validationMockMvc = MockMvcBuilders
                .standaloneSetup(new CetQueryController(null), new LibraryController(null, null))
                .setCustomArgumentResolvers(new SessionIdArgumentResolver()).build();
        validationMockMvc.perform(post("/api/cet/number")
                        .header("Accept-Language", locale)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"number\":\"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value(ticket));
        validationMockMvc.perform(post("/api/library/renew")
                        .header("Accept-Language", locale)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sn\":\"demo\",\"code\":\"demo\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value(library));
    }

    @RestController
    @RequestMapping("/api/test")
    static class LocalizedExceptionTestController {

        @GetMapping("/localized-error")
        public void localizedError() throws NotAvailableConditionException {
            throw new NotAvailableConditionException("当前学年暂不可查询");
        }
    }
}
