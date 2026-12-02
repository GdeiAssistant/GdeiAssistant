package cn.gdeiassistant.core.express.service;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exception.expressexception.CorrectRecordException;
import cn.gdeiassistant.common.exception.expressexception.NoRealNameException;
import cn.gdeiassistant.common.pojo.entity.ExpressComment;
import cn.gdeiassistant.common.pojo.entity.ExpressLike;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.express.converter.ExpressCommentConverter;
import cn.gdeiassistant.core.express.converter.ExpressConverter;
import cn.gdeiassistant.core.express.mapper.ExpressMapper;
import cn.gdeiassistant.core.express.pojo.dto.ExpressPublishDTO;
import cn.gdeiassistant.core.express.pojo.entity.ExpressEntity;
import cn.gdeiassistant.core.express.pojo.vo.ExpressCommentVO;
import cn.gdeiassistant.core.express.pojo.vo.ExpressVO;
import cn.gdeiassistant.core.message.service.InteractionNotificationService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class ExpressService {

    private final ExpressMapper expressMapper;

    private final ExpressConverter expressConverter;

    private final ExpressCommentConverter expressCommentConverter;

    private final UserCertificateService userCertificateService;

    private final InteractionNotificationService interactionNotificationService;

    public ExpressService(ExpressMapper expressMapper, ExpressConverter expressConverter, ExpressCommentConverter expressCommentConverter, UserCertificateService userCertificateService, InteractionNotificationService interactionNotificationService) {
        this.expressMapper = expressMapper;
        this.expressConverter = expressConverter;
        this.expressCommentConverter = expressCommentConverter;
        this.userCertificateService = userCertificateService;
        this.interactionNotificationService = interactionNotificationService;
    }

    public List<ExpressVO> queryExpressPage(int start, int size, String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<ExpressEntity> list = expressMapper.selectExpress(start, size, user.getUsername());
        return list == null || list.isEmpty() ? new ArrayList<>() : expressConverter.toVOList(list);
    }

    public List<ExpressVO> queryExpressPageByKeyword(String sessionId, int start, int size, String keyword) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<ExpressEntity> list = expressMapper.selectExpressByKeyWord(start, size, user.getUsername(), keyword);
        return list == null || list.isEmpty() ? new ArrayList<>() : expressConverter.toVOList(list);
    }

    public List<ExpressVO> queryMyExpressList(String sessionId, int start, int size) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<ExpressEntity> list = expressMapper.selectExpressByUsername(start, size, user.getUsername(), user.getUsername());
        return list == null || list.isEmpty() ? new ArrayList<>() : expressConverter.toVOList(list);
    }

    public ExpressVO queryExpressById(int expressId, String sessionId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        ExpressEntity entity = expressMapper.selectExpressById(expressId, user.getUsername());
        if (entity == null) {
            throw new DataNotExistException(Messages.get("express.confessionMissing"));
        }
        return expressConverter.toVO(entity);
    }

    public List<ExpressCommentVO> queryExpressComment(int expressId) {
        List<ExpressComment> list = expressMapper.selectExpressComment(expressId);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        return expressCommentConverter.toVOList(list);
    }

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void addExpressComment(int expressId, String sessionId, String comment) throws DataNotExistException {
        if (comment == null || comment.trim().isEmpty() || comment.length() > 50) {
            throw new IllegalArgumentException(Messages.get("express.commentLengthInvalid"));
        }
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        ExpressEntity entity = expressMapper.selectExpressById(expressId, user.getUsername());
        if (entity == null) {
            throw new DataNotExistException(Messages.get("express.confessionMissing"));
        }
        ExpressComment expressComment = new ExpressComment();
        expressComment.setExpressId(expressId);
        expressComment.setUsername(user.getUsername());
        expressComment.setComment(comment);
        expressMapper.insertExpressComment(expressComment);
        interactionNotificationService.createInteractionNotification(
                "express",
                "comment",
                entity.getUsername(),
                user.getUsername(),
                String.valueOf(expressId),
                expressComment.getId() == null ? null : String.valueOf(expressComment.getId()),
                "comment",
                "表白墙收到新评论",
                "有人评论了你的表白：" + comment
        );
    }

    public void addExpress(ExpressPublishDTO dto, String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        ExpressEntity entity = new ExpressEntity();
        entity.setUsername(user.getUsername());
        entity.setNickname(dto.getNickname());
        entity.setRealname(dto.getRealname());
        entity.setSelfGender(dto.getSelfGender());
        entity.setName(dto.getName());
        entity.setContent(dto.getContent());
        entity.setPersonGender(dto.getPersonGender());
        expressMapper.insertExpress(entity);
    }

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void likeExpress(int expressId, String sessionId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        ExpressEntity entity = expressMapper.selectExpressById(expressId, user.getUsername());
        if (entity == null) {
            throw new DataNotExistException(Messages.get("express.confessionMissing"));
        }
        ExpressLike like = expressMapper.selectExpressLike(expressId, user.getUsername());
        if (like == null) {
            int inserted = expressMapper.insertExpressLike(expressId, user.getUsername());
            if (inserted > 0) {
                interactionNotificationService.createInteractionNotification(
                        "express",
                        "like",
                        entity.getUsername(),
                        user.getUsername(),
                        String.valueOf(expressId),
                        null,
                        "like",
                        "表白墙收到新点赞",
                        "有人点赞了你的表白"
                );
            }
        }
    }

    private static final int MAX_GUESS_ATTEMPTS_PER_USER = 5;

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public boolean guessExpress(int expressId, String sessionId, String name) throws NoRealNameException, DataNotExistException, CorrectRecordException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        // 在事务内对表白行加悲观行锁，串行化同一表白的并发猜名字校验与写入，防止突破 5 次上限
        expressMapper.lockExpressById(expressId);
        ExpressEntity entity = expressMapper.selectExpressById(expressId, user.getUsername());
        if (entity == null) {
            throw new DataNotExistException(Messages.get("express.confessionMissing"));
        }
        int correctTime = expressMapper.selectCorrectExpressGuessRecord(expressId, user.getUsername());
        if (correctTime > 0) {
            throw new CorrectRecordException(Messages.get("express.nameAlreadyGuessed"));
        }
        Integer attemptCount = expressMapper.countExpressGuessByUser(expressId, user.getUsername());
        if (attemptCount != null && attemptCount >= MAX_GUESS_ATTEMPTS_PER_USER) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        String realname = entity.getRealname();
        if (StringUtils.isBlank(realname)) {
            throw new NoRealNameException(Messages.get("express.realNameMissing"));
        }
        boolean correct = realname.equals(name);
        expressMapper.insertExpressGuess(expressId, user.getUsername(), correct ? 1 : 0);
        // 仅在猜中或首次参与猜测时发送通知，防止反复猜错刷爆通知箱
        if (correct || attemptCount == null || attemptCount == 0) {
            interactionNotificationService.createInteractionNotification(
                    "express",
                    "guess",
                    entity.getUsername(),
                    user.getUsername(),
                    String.valueOf(expressId),
                    null,
                    "guess",
                    correct ? "表白墙有人猜中了" : "表白墙有人参与猜名字",
                    correct ? "有人猜中了你的表白对象" : "有人参与了你的猜名字"
            );
        }
        return correct;
    }
}
