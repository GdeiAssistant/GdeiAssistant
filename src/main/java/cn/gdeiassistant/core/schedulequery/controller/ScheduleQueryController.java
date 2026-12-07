package cn.gdeiassistant.core.schedulequery.controller;

import cn.gdeiassistant.common.annotation.QueryLogPersistence;
import cn.gdeiassistant.common.exception.customscheduleexception.CountOverLimitException;
import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exception.customscheduleexception.GenerateScheduleException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.pojo.entity.CustomSchedule;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import cn.gdeiassistant.core.schedulequery.pojo.ScheduleQueryResult;
import cn.gdeiassistant.core.schedulequery.pojo.vo.SectionTimesVO;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.schedulequery.service.SectionTimesService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
public class ScheduleQueryController {

    private final ScheduleService scheduleService;

    private final SectionTimesService sectionTimesService;

    public ScheduleQueryController(ScheduleService scheduleService, SectionTimesService sectionTimesService) {
        this.scheduleService = scheduleService;
        this.sectionTimesService = sectionTimesService;
    }

    /**
     * 作息时间：每个校区各节课的起止时间（参考值，以教务官方校历为准）
     * GET /api/schedule/section-times
     */
    @RequestMapping(value = "/api/schedule/section-times", method = RequestMethod.GET)
    public DataJsonResult<SectionTimesVO> getSectionTimes() {
        return new DataJsonResult<>(true, sectionTimesService.getSectionTimes());
    }

    @RequestMapping(value = "/api/schedule", method = RequestMethod.GET)
    @QueryLogPersistence
    public DataJsonResult<ScheduleQueryResult> getSchedule(HttpServletRequest request
            , @RequestParam(value = "week", required = false) Integer week) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        ScheduleQueryResult scheduleQueryResult = scheduleService.querySchedule(sessionId, week);
        return new DataJsonResult<>(true, scheduleQueryResult);
    }

    /**
     * 强制刷新当前用户的课表缓存（清空 MongoDB 缓存并实时同步一次教务数据）
     * POST /api/schedule/update
     * 清空缓存并实时同步一次教务数据。
     *
     * @param request
     * @return
     */
    @RequestMapping(value = "/api/schedule/update", method = RequestMethod.POST)
    public JsonResult updateScheduleCache(HttpServletRequest request) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        scheduleService.updateScheduleCache(sessionId);
        return new JsonResult(true, Messages.forLanguage("schedule.cache.updated", request.getHeader("Accept-Language")));
    }

    /**
     * 添加自定义课程（REST JSON）
     * POST /api/schedule/custom
     */
    @RequestMapping(value = "/api/schedule/custom", method = RequestMethod.POST)
    public JsonResult addCustomSchedule(HttpServletRequest request, @RequestBody @Validated CustomSchedule customSchedule)
            throws GenerateScheduleException, CountOverLimitException, NotAvailableConditionException {
        String sessionId = (String) request.getAttribute("sessionId");
        scheduleService.addCustomSchedule(sessionId, customSchedule);
        return new JsonResult(true, Messages.forLanguage("common.addSuccess", request.getHeader("Accept-Language")));
    }

    /**
     * 删除自定义课程（按 position 定位，CustomSchedule 无 id 字段）
     * DELETE /api/schedule/custom?position=xxx
     */
    @RequestMapping(value = "/api/schedule/custom", method = RequestMethod.DELETE)
    public JsonResult deleteCustomSchedule(HttpServletRequest request, @RequestParam("position") Integer position, @RequestParam(value = "courseId", required = false) String courseId) throws DataNotExistException {
        String sessionId = (String) request.getAttribute("sessionId");
        scheduleService.deleteCustomSchedule(sessionId, position, courseId);
        return new JsonResult(true);
    }
}
