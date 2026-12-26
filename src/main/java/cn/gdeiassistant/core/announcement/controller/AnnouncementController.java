package cn.gdeiassistant.core.announcement.controller;

import cn.gdeiassistant.common.annotation.RequireRole;
import cn.gdeiassistant.common.pojo.entity.Announcement;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.tools.utils.PageUtils;
import cn.gdeiassistant.core.announcement.service.AnnouncementReceiptService;
import cn.gdeiassistant.core.information.pojo.vo.AnnouncementVO;
import cn.gdeiassistant.core.information.service.announcement.AnnouncementService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;

@RestController
@RequestMapping("/api/information/announcement")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    private final AnnouncementReceiptService receipts;

    public AnnouncementController(AnnouncementService announcementService, AnnouncementReceiptService receipts) {
        this.announcementService = announcementService;
        this.receipts = receipts;
    }

    /**
     * 获取通知公告信息
     */
    @RequestMapping(value = "", method = RequestMethod.GET)
    public DataJsonResult<AnnouncementVO> queryLatestAnnouncement() {
        AnnouncementVO announcement = announcementService.queryLatestAnnouncement();
        return new DataJsonResult<>(true, announcement);
    }

    @RequestMapping(value = "/start/{start}/size/{size}", method = RequestMethod.GET)
    public DataJsonResult<List<AnnouncementVO>> queryAnnouncementPage(@PathVariable("start") Integer start,
            @PathVariable("size") Integer size) {
        size = PageUtils.normalizePageSize(start, size);
        return new DataJsonResult<>(true, announcementService.queryAnnouncementPage(start, size));
    }

    @RequestMapping(value = {"/{id}"}, method = RequestMethod.GET)
    public DataJsonResult<AnnouncementVO> queryAnnouncementDetail(HttpServletRequest request,
            @PathVariable("id") Integer id) {
        AnnouncementVO announcement = announcementService.queryAnnouncementDetail(id);
        if (announcement != null) {
            receipts.recordOpened((String) request.getAttribute("sessionId"), id);
        }
        return new DataJsonResult<>(true, announcement);
    }

    /**
     * 发布通知公告信息，仅用户组为管理员的用户可以使用该数据接口
     *
     * @param request
     * @param announcement
     * @return
     */
    @RequireRole({"SUPER_ADMIN", "OPERATOR"})
    @RequestMapping(value = "", method = RequestMethod.POST)
    public JsonResult saveAnnouncement(HttpServletRequest request, @Validated Announcement announcement) {
        announcementService.saveAnnouncement(announcement);
        return new JsonResult(true);
    }
}
