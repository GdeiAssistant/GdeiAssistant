package cn.gdeiassistant.core.graduateexam.controller;

import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.ErrorQueryConditionException;
import cn.gdeiassistant.common.exception.recognitionexception.RecognitionException;
import cn.gdeiassistant.common.pojo.entity.Postgraduate;
import cn.gdeiassistant.core.graduateexam.pojo.GraduateExamQuery;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.core.graduateexam.service.GraduateExamService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GraduateExamController {

    private final GraduateExamService graduateExamService;

    public GraduateExamController(GraduateExamService graduateExamService) {
        this.graduateExamService = graduateExamService;
    }

    @PostMapping("/api/graduate-exam/query")
    public DataJsonResult<Postgraduate> queryPostgraduateScore(HttpServletRequest request,
            @Validated @RequestBody GraduateExamQuery graduateExamQuery)
            throws NetWorkTimeoutException, ServerErrorException, ErrorQueryConditionException, RecognitionException {
        Postgraduate postgraduate = graduateExamService.queryPostgraduateScore(
                (String) request.getAttribute("sessionId"), graduateExamQuery.getName(),
                graduateExamQuery.getExamNumber(),
                graduateExamQuery.getIdNumber()
        );
        return new DataJsonResult<>(true, postgraduate);
    }
}
