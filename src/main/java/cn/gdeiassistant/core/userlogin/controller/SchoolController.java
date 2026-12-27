package cn.gdeiassistant.core.userlogin.controller;

import cn.gdeiassistant.common.i18n.ApiLanguageResolver;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SchoolController {

    private static final SchoolNames NAMES = SchoolNames.load();
    private final SchoolCatalog catalog;

    public SchoolController(SchoolCatalog catalog) {
        this.catalog = catalog;
    }

    /** 获取可登录的学校 */
    @GetMapping("/api/schools")
    public DataJsonResult<List<SchoolDTO>> schools(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE);
        String language = ApiLanguageResolver.normalizeLanguage(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        var schools = catalog.enabledSchools();
        if (!"zh-CN".equals(language)) {
            schools = schools.stream().map(school -> new SchoolDTO(school.id(),
                    NAMES.localize(school.name(), language), school.capabilities(),
                    school.isDefault(), school.experimental())).toList();
        }
        var result = new DataJsonResult<>(true, schools);
        result.setCode(200);
        return result;
    }
}
