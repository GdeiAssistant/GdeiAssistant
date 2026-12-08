package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.core.schedulequery.controller.ScheduleQueryController;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.schedulequery.service.SectionTimesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SectionTimesContractTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ScheduleQueryController controller =
                new ScheduleQueryController(mock(ScheduleService.class), new SectionTimesService());
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalRestExceptionHandler())
                .build();
    }

    @Test
    void sectionTimesReturnsExpectedShape() throws Exception {
        mockMvc.perform(get("/api/schedule/section-times"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.version").isString())
                .andExpect(jsonPath("$.data.effectiveFrom").isString())
                .andExpect(jsonPath("$.data.reference").value(false))
                .andExpect(jsonPath("$.data.timeZone").value("Asia/Shanghai"))
                .andExpect(jsonPath("$.data.defaultCampus").value("haizhu"))
                .andExpect(jsonPath("$.data.campuses.length()").value(2))
                .andExpect(jsonPath("$.data.campuses[0].id").value("haizhu"))
                .andExpect(jsonPath("$.data.campuses[0].name").value("海珠校区"))
                .andExpect(jsonPath("$.data.campuses[0].periods[0].number").value(1))
                .andExpect(jsonPath("$.data.campuses[0].periods[0].start").value("08:30"))
                .andExpect(jsonPath("$.data.campuses[0].periods[0].end").value("09:10"))
                .andExpect(jsonPath("$.data.campuses[0].periods[4].start").value("14:00"))
                .andExpect(jsonPath("$.data.campuses[1].id").value("huadu"))
                .andExpect(jsonPath("$.data.campuses[1].periods[4].start").value("13:50"))
                .andExpect(jsonPath("$.data.campuses[1].periods[9].end").value("20:00"));
    }
}
