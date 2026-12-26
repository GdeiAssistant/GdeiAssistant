package cn.gdeiassistant.core.announcement.controller;

import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.announcement.service.AnnouncementReceiptService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/information/announcement")
public class AnnouncementReadController {

    private final AnnouncementReceiptService receipts;

    public AnnouncementReadController(AnnouncementReceiptService receipts) {
        this.receipts = receipts;
    }

    @GetMapping("/unread")
    public DataJsonResult<Integer> unread(HttpServletRequest request) throws Exception {
        return new DataJsonResult<>(true, receipts.countUnread(sessionId(request)));
    }

    @PostMapping({"/{id}/read"})
    public JsonResult read(HttpServletRequest request, @PathVariable int id) throws Exception {
        if (!receipts.markRead(sessionId(request), id)) {
            return new JsonResult(false, Messages.forLanguage("announcement.notFound", request.getHeader("Accept-Language")));
        }
        return new JsonResult(true);
    }

    @PostMapping("/readall")
    public JsonResult readAll(HttpServletRequest request) throws Exception {
        receipts.markAllRead(sessionId(request));
        return new JsonResult(true);
    }

    private static String sessionId(HttpServletRequest request) {
        return (String) request.getAttribute("sessionId");
    }
}
