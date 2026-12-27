package cn.gdeiassistant.core.deletion.controller;

import cn.gdeiassistant.common.i18n.MessageCatalog;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.deletion.service.AccountDeletionService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class AccountDeletionController {

    private final AccountDeletionService accountDeletionService;

    public AccountDeletionController(AccountDeletionService accountDeletionService) {
        this.accountDeletionService = accountDeletionService;
    }

    /**
     * 删除账号（强拦截测试用户）
     *
     * @param request
     * @param password
     * @return
     */
    @RequestMapping(value = "/api/close/submit", method = RequestMethod.POST)
    public JsonResult deleteAccount(HttpServletRequest request, @org.springframework.web.bind.annotation.RequestBody cn.gdeiassistant.common.pojo.dto.PasswordRequest body) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        //检查是否符合删除账号条件
        DataJsonResult<Map<String,String>> result = accountDeletionService.checkAccountDeletability(sessionId, body.password());
        if (result.isSuccess()) {
            //符合删除账号条件，进行账号删除
            accountDeletionService.deleteAccount(sessionId);
        } else if (result.getData() != null) {
            String language = request.getHeader("Accept-Language");
            Map<String, String> localized = new LinkedHashMap<>();
            result.getData().forEach((reason, advice) -> localized.put(
                    MessageCatalog.localizeMessage(reason, language), MessageCatalog.localizeMessage(advice, language)));
            result.setData(localized);
        }
        return result;
    }
}

