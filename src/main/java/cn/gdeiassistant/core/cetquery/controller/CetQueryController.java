package cn.gdeiassistant.core.cetquery.controller;

import cn.gdeiassistant.common.annotation.SessionId;
import cn.gdeiassistant.common.pojo.entity.Cet;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.cetquery.pojo.dto.CetNumberSaveDTO;
import cn.gdeiassistant.core.cetquery.pojo.dto.CetQueryDTO;
import cn.gdeiassistant.core.cetquery.pojo.vo.CetNumberVO;
import cn.gdeiassistant.core.cetquery.service.CetQueryService;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
public class CetQueryController {

    private final CetQueryService cetQueryService;

    public CetQueryController(CetQueryService cetQueryService) {
        this.cetQueryService = cetQueryService;
    }

    @RequestMapping(value = "/api/cet/number", method = RequestMethod.GET)
    public DataJsonResult<CetNumberVO> getCetNumber(HttpServletRequest request) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        CetNumberVO vo = cetQueryService.getCetNumber(sessionId);
        return new DataJsonResult<>(true, vo);
    }

    @RequestMapping(value = "/api/cet/number", method = RequestMethod.POST)
    public JsonResult saveCetNumber(HttpServletRequest request, @SessionId String sessionId, @RequestBody CetNumberSaveDTO body) throws Exception {
        if (body == null || body.getNumber() == null || body.getNumber().trim().isEmpty()) {
            return new JsonResult(false, Messages.forLanguage("cet.ticket.required", request.getHeader("Accept-Language")));
        }
        String numStr = body.getNumber().trim();
        if (numStr.length() != 15) {
            return new JsonResult(false, Messages.forLanguage("cet.ticket.length", request.getHeader("Accept-Language")));
        }
        long number;
        try {
            number = Long.parseLong(numStr);
        } catch (NumberFormatException e) {
            return new JsonResult(false, Messages.forLanguage("cet.ticket.digits", request.getHeader("Accept-Language")));
        }
        String name = (body.getName() != null && !body.getName().trim().isEmpty()) ? body.getName().trim() : null;
        cetQueryService.saveCetNumber(sessionId, number, name);
        return new JsonResult(true);
    }

    @RequestMapping(value = "/api/cet/query", method = RequestMethod.GET)
    public DataJsonResult<Cet> cetQuery(HttpServletRequest request,
                                        @RequestParam("ticketNumber") String ticketNumber,
                                        @RequestParam("name") String name,
                                        @RequestParam(value = "checkcode", required = false) String checkcode) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        Cet cet = cetQueryService.queryCetScore(sessionId, ticketNumber, name, checkcode != null ? checkcode : "");
        return new DataJsonResult<>(true, cet);
    }

    @RequestMapping(value = "/api/cet/checkcode", method = RequestMethod.GET)
    public DataJsonResult<String> getCheckCodeImage(HttpServletRequest request) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        String checkCode = cetQueryService.cetIndex(sessionId);
        return new DataJsonResult<>(true, checkCode);
    }
}
