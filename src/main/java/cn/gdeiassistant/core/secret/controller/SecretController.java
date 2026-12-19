package cn.gdeiassistant.core.secret.controller;

import cn.gdeiassistant.common.annotation.SessionId;
import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.annotation.RecordIPAddress;
import cn.gdeiassistant.common.constant.ValueConstantUtils;
import cn.gdeiassistant.common.enums.ipaddress.IPAddressEnum;
import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.tools.utils.PageUtils;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import cn.gdeiassistant.core.secret.pojo.dto.SecretPublishDTO;
import cn.gdeiassistant.core.secret.pojo.vo.SecretCommentVO;
import cn.gdeiassistant.core.secret.pojo.vo.SecretVO;
import cn.gdeiassistant.core.secret.service.SecretService;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import org.hibernate.validator.constraints.Length;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Range;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.util.List;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
public class SecretController {

    private final SecretService secretService;

    public SecretController(SecretService secretService) {
        this.secretService = secretService;
    }

    private JsonResult failure(HttpServletRequest request, String message) {
        return new JsonResult(false, MessageCatalog.localizeMessage(message, request != null ? request.getHeader("Accept-Language") : null));
    }

    @RequestMapping(value = {"/api/secret/{id}"}, method = RequestMethod.GET)
    public DataJsonResult<SecretVO> getSecretDetail(HttpServletRequest request, @PathVariable("id") int id) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        SecretVO vo = secretService.getSecretDetailInfo(id, sessionId);
        return new DataJsonResult<>(true, vo);
    }

    @RequestMapping(value = {"/api/secret/{id}/comments"}, method = RequestMethod.GET)
    public DataJsonResult<List<SecretCommentVO>> getSecretComments(@PathVariable("id") int id) throws Exception {
        if (!secretService.checkSecretInfoExist(id)) {
            throw new DataNotExistException(Messages.get("secret.notFound"));
        }
        List<SecretCommentVO> list = secretService.getSecretComments(id);
        return new DataJsonResult<>(true, list);
    }

    @RequestMapping(value = "/api/secret/info/start/{start}/size/{size}", method = RequestMethod.GET)
    public DataJsonResult<List<SecretVO>> getMoreSecret(HttpServletRequest request
            , @PathVariable("start") int start, @PathVariable("size") int size) throws Exception {
        size = PageUtils.normalizePageSize(start, size);
        String sessionId = (String) request.getAttribute("sessionId");
        List<SecretVO> list = secretService.getSecretInfo(start, size, sessionId);
        return new DataJsonResult<>(true, list);
    }

    @RequestMapping(value = "/api/secret/profile", method = RequestMethod.GET)
    public DataJsonResult<List<SecretVO>> getMySecrets(HttpServletRequest request) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        List<SecretVO> list = secretService.getSecretInfo(sessionId);
        return new DataJsonResult<>(true, list);
    }

    @RequestMapping(value = "/api/secret/profile/start/{start}/size/{size}", method = RequestMethod.GET)
    public DataJsonResult<List<SecretVO>> getMySecrets(HttpServletRequest request
            , @PathVariable("start") int start, @PathVariable("size") int size) throws Exception {
        size = PageUtils.normalizePageSize(start, size);
        String sessionId = (String) request.getAttribute("sessionId");
        List<SecretVO> list = secretService.getSecretInfo(sessionId, start, size);
        return new DataJsonResult<>(true, list);
    }

    @RateLimit(maxRequests = 5, windowSeconds = 60)
    @RequestMapping(value = "/api/secret/info", method = RequestMethod.POST)
    @RecordIPAddress(type = IPAddressEnum.POST)
    public JsonResult addSecretInfo(HttpServletRequest request, @Validated SecretPublishDTO dto
            , @RequestParam(value = "voice", required = false) MultipartFile file
            , @RequestParam(value = "voiceKey", required = false) String voiceKey) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        if (dto.getType() != null && dto.getType() == 0 && StringUtils.isBlank(dto.getContent())) {
            return failure(request, "树洞信息不能为空");
        }
        if (dto.getType() != null && dto.getType().equals(0)) {
            secretService.addSecretInfo(sessionId, dto);
            return new JsonResult(true);
        } else if (dto.getType() != null && dto.getType().equals(1)) {
            if ((file == null || file.isEmpty() || file.getSize() == 0) && StringUtils.isBlank(voiceKey)) {
                return failure(request, "语音内容不能为空");
            } else if (file != null && file.getSize() > ValueConstantUtils.MAX_VOICE_SIZE) {
                return failure(request, "语音文件大小过大");
            } else {
                try {
                    secretService.publishVoice(sessionId, dto, file, voiceKey);
                } catch (Exception failure) {
                    return failure(request, "上传失败");
                }
                return new JsonResult(true);
            }
        } else {
            return failure(request, "树洞信息类型不合法");
        }
    }

    @RateLimit(maxRequests = 10, windowSeconds = 60)
    @RequestMapping(value = {"/api/secret/{id}/comment"}, method = RequestMethod.POST)
    @RecordIPAddress(type = IPAddressEnum.POST)
    public JsonResult addSecretComment(HttpServletRequest request, @PathVariable("id") int id
            , @Validated @NotBlank @Length(min = 1, max = 50) String comment) throws Exception {
        if (!secretService.checkSecretInfoExist(id)) {
            throw new DataNotExistException(Messages.get("secret.notFound"));
        }
        String sessionId = (String) request.getAttribute("sessionId");
        secretService.addSecretComment(id, sessionId, comment);
        return new JsonResult(true);
    }

    @RateLimit(maxRequests = 20, windowSeconds = 60)
    @RequestMapping(value = {"/api/secret/{id}/like"}, method = RequestMethod.POST)
    public JsonResult updateSecretLikeState(HttpServletRequest request, @SessionId String sessionId
            , @PathVariable("id") int id, @Validated @Range(min = 0, max = 1) int like) throws Exception {
        if (secretService.checkSecretInfoExist(id)) {
            switch (like) {
                case 0:
                    secretService.changeUserLikeState(false, id, sessionId);
                    return new JsonResult(true);
                case 1:
                    secretService.changeUserLikeState(true, id, sessionId);
                    return new JsonResult(true);
                default:
                    return failure(request, "请求参数不合法");
            }
        }
        throw new DataNotExistException(Messages.get("secret.notFound"));
    }
}
