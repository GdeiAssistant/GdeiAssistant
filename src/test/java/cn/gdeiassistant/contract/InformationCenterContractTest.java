package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.core.announcement.controller.AnnouncementController;
import cn.gdeiassistant.core.announcement.controller.AnnouncementReadController;
import cn.gdeiassistant.core.announcement.service.AnnouncementReceiptService;
import cn.gdeiassistant.core.information.pojo.vo.AnnouncementVO;
import cn.gdeiassistant.core.information.service.announcement.AnnouncementService;
import cn.gdeiassistant.core.information.service.schoolnews.SchoolNewsService;
import cn.gdeiassistant.core.message.controller.MessageController;
import cn.gdeiassistant.core.message.pojo.vo.InteractionMessageVO;
import cn.gdeiassistant.core.message.service.InteractionNotificationService;
import cn.gdeiassistant.core.schoolnews.controller.SchoolNewsController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.text.SimpleDateFormat;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InformationCenterContractTest {

    private MockMvc mockMvc;
    private SchoolNewsService schoolNewsService;
    private AnnouncementService announcementService;
    private AnnouncementReceiptService announcementReceipts;
    private InteractionNotificationService interactionNotificationService;

    @BeforeEach
    void setUp() {
        schoolNewsService = mock(SchoolNewsService.class);
        announcementService = mock(AnnouncementService.class);
        announcementReceipts = mock(AnnouncementReceiptService.class);
        interactionNotificationService = mock(InteractionNotificationService.class);

        SchoolNewsController schoolNewsController = new SchoolNewsController(schoolNewsService);

        AnnouncementController announcementController = new AnnouncementController(announcementService, announcementReceipts);

        MessageController messageController = new MessageController(interactionNotificationService);

        mockMvc = MockMvcBuilders.standaloneSetup(
                schoolNewsController,
                announcementController,
                new AnnouncementReadController(announcementReceipts),
                messageController
        ).setControllerAdvice(new GlobalRestExceptionHandler()).build();
    }

    @Test
    void newsListReturnsEmptyPayloadWhenSourceHasNoData() throws Exception {
        when(schoolNewsService.queryNewsItems(1, 0, 10))
                .thenThrow(new DataNotExistException("no data"));

        mockMvc.perform(get("/api/information/news/type/1/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-news.empty.json")
                ));
    }

    @Test
    void newsListCapsPageSizeAtFifty() throws Exception {
        when(schoolNewsService.queryNewsItems(1, 0, 50))
                .thenThrow(new DataNotExistException("no data"));

        mockMvc.perform(get("/api/information/news/type/1/start/0/size/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(schoolNewsService).queryNewsItems(1, 0, 50);
    }

    @Test
    void announcementListReturnsCanonicalPayload() throws Exception {
        AnnouncementVO announcement = new AnnouncementVO();
        announcement.setId("announcement-1");
        announcement.setTitle("系统维护通知");
        announcement.setContent("信息中心将于今晚 23:00 维护。");
        announcement.setPublishTime(new SimpleDateFormat("yyyy-MM-dd").parse("2026-03-20"));

        when(announcementService.queryAnnouncementPage(0, 10))
                .thenReturn(List.of(announcement));

        mockMvc.perform(get("/api/information/announcement/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-announcements.success.json")
                ));
    }

    @Test
    void announcementListCapsPageSizeAtFifty() throws Exception {
        when(announcementService.queryAnnouncementPage(0, 50)).thenReturn(List.of());

        mockMvc.perform(get("/api/information/announcement/start/0/size/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(announcementService).queryAnnouncementPage(0, 50);
    }

    @Test
    void openingAnAnnouncementRecordsItsReceipt() throws Exception {
        AnnouncementVO announcement = new AnnouncementVO();
        announcement.setId("7");
        when(announcementService.queryAnnouncementDetail(7)).thenReturn(announcement);

        mockMvc.perform(get("/api/information/announcement/7").requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("7"));
        mockMvc.perform(get("/api/information/announcement/8").requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk());

        verify(announcementReceipts).recordOpened("session-1", 7);
        verify(announcementReceipts, never()).recordOpened("session-1", 8);
    }

    @Test
    void everyAnnouncementCanBeMarkedReadAtOnce() throws Exception {
        mockMvc.perform(post("/api/information/announcement/readall").requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(announcementReceipts).markAllRead("session-1");
    }

    @Test
    void unreadCountReturnsCanonicalPayload() throws Exception {
        when(interactionNotificationService.queryInteractionUnreadCount("session-1")).thenReturn(3);

        mockMvc.perform(get("/api/information/message/unread")
                        .requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-message-unread.success.json")
                ));
    }

    @Test
    void interactionMessagesReturnCanonicalPayload() throws Exception {
        InteractionMessageVO message = new InteractionMessageVO();
        message.setId("message-1");
        message.setModule("marketplace");
        message.setType("comment");
        message.setTitle("有人评论了你的二手帖子");
        message.setContent("这台计算器还在吗？");
        message.setCreatedAt("2026-03-20 20:30:00");
        message.setIsRead(false);
        message.setTargetType("post");
        message.setTargetId("marketplace-post-1");
        message.setTargetSubId("comment-1");

        when(interactionNotificationService.queryInteractionMessages("session-1", 0, 20))
                .thenReturn(List.of(message));

        mockMvc.perform(get("/api/information/message/interaction/start/0/size/20")
                        .requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-message-list.success.json")
                ));
    }

    @Test
    void interactionMessagesCapPageSizeAtFifty() throws Exception {
        when(interactionNotificationService.queryInteractionMessages("session-1", 0, 50))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/information/message/interaction/start/0/size/100")
                        .requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(interactionNotificationService).queryInteractionMessages("session-1", 0, 50);
    }

    @Test
    void interactionMessagesReturnStableEmptyPayload() throws Exception {
        when(interactionNotificationService.queryInteractionMessages("session-1", 20, 20))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/information/message/interaction/start/20/size/20")
                        .requestAttr("sessionId", "session-1"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-message-list.empty.json")
                ));
    }

    @Test
    void newsDetailReturnsStableNotFoundPayload() throws Exception {
        when(schoolNewsService.queryNewsDetail("news-missing"))
                .thenThrow(new DataNotExistException("没有对应的新闻通知信息"));

        mockMvc.perform(get("/api/information/news/news-missing"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        ContractResourceSupport.loadJson("contracts/information-news-detail.not-found.json")
                ));
    }
}
