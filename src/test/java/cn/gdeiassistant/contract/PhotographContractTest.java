package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.web.SessionIdArgumentResolver;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.core.photograph.controller.PhotographController;
import cn.gdeiassistant.core.photograph.pojo.dto.PhotographPublishDTO;
import cn.gdeiassistant.core.photograph.pojo.vo.PhotographCommentVO;
import cn.gdeiassistant.core.photograph.pojo.vo.PhotographVO;
import cn.gdeiassistant.core.photograph.service.PhotographService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class PhotographContractTest {

    @Mock
    private PhotographService photographService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        PhotographController controller = new PhotographController(photographService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setCustomArgumentResolvers(new SessionIdArgumentResolver())
                .setControllerAdvice(new GlobalRestExceptionHandler())
                .build();
    }

    @Test
    void listPhotographs_returnsDataArrayWithExpectedFields() throws Exception {
        PhotographVO vo = new PhotographVO();
        vo.setId(1);
        vo.setTitle("sunset");
        vo.setContent("campus sunset");
        vo.setType(0);
        vo.setLikeCount(10);
        vo.setCommentCount(3);

        when(photographService.queryPhotographList(eq(0), eq(10), eq(1), any()))
                .thenReturn(List.of(vo));

        mockMvc.perform(get("/api/photograph/type/1/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].title").value("sunset"))
                .andExpect(jsonPath("$.data[0].content").value("campus sunset"))
                .andExpect(jsonPath("$.data[0].type").value(0))
                .andExpect(jsonPath("$.data[0].likeCount").value(10))
                .andExpect(jsonPath("$.data[0].commentCount").value(3));
    }

    @Test
    void listPhotographs_rejectsLowerBoundViolations() throws Exception {
        mockMvc.perform(get("/api/photograph/type/1/start/-1/size/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/photograph/profile/start/0/size/0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(photographService);
    }

    @Test
    void listPhotographs_rejectsInvalidType() throws Exception {
        mockMvc.perform(get("/api/photograph/type/4/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/photograph/type/-1/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(photographService);
    }

    @Test
    void listPhotographs_allowsTypeTwo() throws Exception {
        when(photographService.queryPhotographList(eq(0), eq(10), eq(2), any()))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/photograph/type/2/start/0/size/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void getPhotographById_returnsDataObjectWithExpectedFields() throws Exception {
        PhotographVO vo = new PhotographVO();
        vo.setId(1);
        vo.setTitle("morning");
        vo.setContent("early bird");
        vo.setType(1);
        vo.setLikeCount(5);
        vo.setCommentCount(2);

        when(photographService.getPhotographById(eq(1), any())).thenReturn(vo);

        mockMvc.perform(get("/api/photograph/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.title").value("morning"))
                .andExpect(jsonPath("$.data.content").value("early bird"))
                .andExpect(jsonPath("$.data.type").value(1))
                .andExpect(jsonPath("$.data.likeCount").value(5))
                .andExpect(jsonPath("$.data.commentCount").value(2));
    }

    @Test
    void getPhotographComments_returnsDataArrayWithExpectedFields() throws Exception {
        PhotographCommentVO comment = new PhotographCommentVO();
        comment.setCommentId(10);
        comment.setComment("great shot");
        comment.setCreateTime(new Date(1700000000000L));

        when(photographService.queryPhotographCommentList(1)).thenReturn(List.of(comment));

        mockMvc.perform(get("/api/photograph/1/comment"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].commentId").value(10))
                .andExpect(jsonPath("$.data[0].comment").value("great shot"))
                .andExpect(jsonPath("$.data[0].createTime").exists());
    }

    @Test
    void addPhotographCommentAcceptsValidComment() throws Exception {
        mockMvc.perform(post("/api/photograph/1/comment")
                        .requestAttr("sessionId", "test-session")
                        .param("comment", "great shot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(photographService).addPhotographComment(1, "great shot", "test-session");
    }

    @Test
    void addPhotographCommentRejectsBlankOrOverlongComment() throws Exception {
        mockMvc.perform(post("/api/photograph/1/comment")
                        .requestAttr("sessionId", "test-session")
                        .param("comment", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/photograph/1/comment")
                        .requestAttr("sessionId", "test-session")
                        .param("comment", "x".repeat(51)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(photographService);
    }

    @Test
    void publishEndpointDerivesCountFromImageKeysWhenCountParamIsMissing() throws Exception {

        mockMvc.perform(post("/api/photograph")
                        .requestAttr("sessionId", "test-session")
                        .param("title", "毕业季")
                        .param("content", "校园照片")
                        .param("type", "1")
                        .param("imageKeys", "upload/photo-1.jpg", "upload/photo-2.jpg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<PhotographPublishDTO> captor = ArgumentCaptor.forClass(PhotographPublishDTO.class);
        verify(photographService).publishPhotograph(captor.capture(), eq("test-session"), any(), any());
        PhotographPublishDTO dto = captor.getValue();
        assertEquals("毕业季", dto.getTitle());
        assertEquals("校园照片", dto.getContent());
        assertEquals(2, dto.getCount());
        assertEquals(1, dto.getType());
    }

    @Test
    void publishEndpointRejectsInvalidImageKeysBeforeService() throws Exception {
        mockMvc.perform(post("/api/photograph")
                        .requestAttr("sessionId", "test-session")
                        .param("title", "毕业季")
                        .param("content", "校园照片")
                        .param("type", "1")
                        .param("imageKeys", "upload/photo-1.jpg", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/photograph")
                        .requestAttr("sessionId", "test-session")
                        .param("title", "毕业季")
                        .param("content", "校园照片")
                        .param("type", "1")
                        .param("imageKeys", "upload/photo-1.jpg", "upload/photo-2.jpg", "upload/photo-3.jpg",
                                "upload/photo-4.jpg", "upload/photo-5.jpg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(photographService);
    }

    @Test
    void publishEndpointStillRequiresTypeBeforeService() throws Exception {
        mockMvc.perform(post("/api/photograph")
                        .requestAttr("sessionId", "test-session")
                        .param("title", "毕业季")
                        .param("content", "校园照片")
                        .param("imageKeys", "upload/photo-1.jpg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(photographService);
    }
}
