package cn.gdeiassistant.core.evaluate.controller;

import cn.gdeiassistant.common.annotation.SessionId;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.evaluate.pojo.dto.EvaluateSubmitDTO;
import cn.gdeiassistant.core.evaluate.service.EvaluateService;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
public class EvaluateController {

    private final EvaluateService evaluateService;

    public EvaluateController(EvaluateService evaluateService) {
        this.evaluateService = evaluateService;
    }

    /**
     * 教学评价提交。统一走 /api/evaluate/submit，从请求头 token 鉴权，返回 JSON。
     * 执行教学评价提交。
     */
    @RequestMapping(value = "/api/evaluate/submit", method = RequestMethod.POST)
    public JsonResult submit(HttpServletRequest request, @SessionId String sessionId,
                             @RequestBody(required = false) EvaluateSubmitDTO body) throws Exception {
        if (StringUtils.isBlank(sessionId)) {
            return new JsonResult(false, Messages.forLanguage("token.missing", request.getHeader("Accept-Language")));
        }
        boolean directlySubmit = body != null && Boolean.TRUE.equals(body.getDirectSubmit());
        evaluateService.teacherEvaluate(sessionId, directlySubmit);
        return new JsonResult(true);
    }
}
