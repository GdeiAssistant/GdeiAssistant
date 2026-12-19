package cn.gdeiassistant.core.userlogin.controller;

import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SchoolController {

    private final SchoolCatalog catalog;

    public SchoolController(SchoolCatalog catalog) {
        this.catalog = catalog;
    }

    /** 获取可登录的学校 */
    @GetMapping("/api/schools")
    public DataJsonResult<List<SchoolDTO>> schools() {
        var result = new DataJsonResult<>(true, catalog.enabledSchools());
        result.setCode(200);
        return result;
    }
}
