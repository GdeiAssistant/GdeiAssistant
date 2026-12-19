package cn.gdeiassistant.core.privacy.controller;

import cn.gdeiassistant.common.annotation.SessionId;
import cn.gdeiassistant.common.exception.commonexception.CacheClearException;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.privacy.pojo.dto.PrivacyUpdateDTO;
import cn.gdeiassistant.core.privacy.pojo.vo.PrivacyVO;
import cn.gdeiassistant.core.privacy.service.PrivacyService;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
public class PrivacyController {

    private final PrivacyService privacyService;

    public PrivacyController(PrivacyService privacyService) {
        this.privacyService = privacyService;
    }

    /**
     * 获取用户隐私设置
     * GET /api/privacy
     */
    @RequestMapping(value = "/api/privacy", method = RequestMethod.GET)
    public DataJsonResult<PrivacyVO> getUserPrivacySetting(HttpServletRequest request) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        PrivacyVO privacy = privacyService.getSelfUserPrivacySetting(sessionId);
        return new DataJsonResult<>(true, privacy);
    }

    @RequestMapping(value = "/api/privacy", method = RequestMethod.POST)
    public JsonResult updateUserPrivacySetting(HttpServletRequest request, @SessionId String sessionId, @RequestBody PrivacyUpdateDTO body) throws Exception {
        if (body == null) {
            return new JsonResult(false, Messages.forLanguage("request.body.required", request.getHeader("Accept-Language")));
        }
        boolean faculty = Boolean.TRUE.equals(body.getFacultyOpen());
        boolean major = Boolean.TRUE.equals(body.getMajorOpen());
        boolean location = Boolean.TRUE.equals(body.getLocationOpen());
        boolean hometown = Boolean.TRUE.equals(body.getHometownOpen());
        boolean introduction = Boolean.TRUE.equals(body.getIntroductionOpen());
        boolean enrollment = Boolean.TRUE.equals(body.getEnrollmentOpen());
        boolean age = Boolean.TRUE.equals(body.getAgeOpen());
        boolean cache = Boolean.TRUE.equals(body.getCacheAllow());
        boolean robots = Boolean.TRUE.equals(body.getRobotsIndexAllow());

        try {
            privacyService.updateFaculty(faculty, sessionId);
            privacyService.updateMajor(major, sessionId);
            privacyService.updateLocation(location, sessionId);
            privacyService.updateHometown(hometown, sessionId);
            privacyService.updateIntroduction(introduction, sessionId);
            privacyService.updateEnrollment(enrollment, sessionId);
            privacyService.updateAge(age, sessionId);
            privacyService.updateRobotsIndex(robots, sessionId);
            privacyService.updateCache(cache, sessionId);
            return new JsonResult(true);
        } catch (CacheClearException e) {
            JsonResult result = new JsonResult(true, MessageCatalog.localizeMessage(e.getMessage(), request.getHeader("Accept-Language")));
            result.setCode(206);
            return result;
        }
    }
}
