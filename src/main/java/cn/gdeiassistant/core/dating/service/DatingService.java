package cn.gdeiassistant.core.dating.service;

import org.springframework.beans.factory.annotation.Qualifier;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exception.databaseexception.NoAccessException;
import cn.gdeiassistant.common.exception.datingexception.RepeatPickException;
import cn.gdeiassistant.common.exception.datingexception.SelfPickException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.user.service.PublicAuthorResolver;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import cn.gdeiassistant.core.dating.mapper.DatingMapper;
import cn.gdeiassistant.core.message.service.InteractionNotificationService;
import cn.gdeiassistant.core.dating.pojo.dto.DatingPickSubmitDTO;
import cn.gdeiassistant.core.dating.pojo.dto.DatingPublishDTO;
import cn.gdeiassistant.core.dating.pojo.entity.DatingPickEntity;
import cn.gdeiassistant.core.dating.pojo.entity.DatingProfileEntity;
import cn.gdeiassistant.core.dating.pojo.vo.DatingPickVO;
import cn.gdeiassistant.core.dating.pojo.vo.DatingProfileVO;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.common.tools.springutils.R2StorageService;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class DatingService {

    private static final Logger logger = LoggerFactory.getLogger(DatingService.class);
    private static final int MY_PICK_LIMIT = 50;
    private final UserCertificateService userCertificateService;

    private final DatingMapper datingMapper;

    private final R2StorageService r2StorageService;

    private final cn.gdeiassistant.core.objectstorage.service.UploadService uploads;

    private final cn.gdeiassistant.core.objectstorage.service.StoredAssetService storedAssets;

    private final InteractionNotificationService interactionNotificationService;

    private final PublicAuthorResolver publicAuthorResolver;

    public DatingService(UserCertificateService userCertificateService, @Qualifier("datingMapper") DatingMapper datingMapper, R2StorageService r2StorageService, cn.gdeiassistant.core.objectstorage.service.UploadService uploads, cn.gdeiassistant.core.objectstorage.service.StoredAssetService storedAssets, InteractionNotificationService interactionNotificationService, PublicAuthorResolver publicAuthorResolver) {
        this.userCertificateService = userCertificateService;
        this.datingMapper = datingMapper;
        this.r2StorageService = r2StorageService;
        this.uploads = uploads;
        this.storedAssets = storedAssets;
        this.interactionNotificationService = interactionNotificationService;
        this.publicAuthorResolver = publicAuthorResolver;
    }

    public DatingProfileVO queryDatingProfile(Integer id) throws DataNotExistException {
        DatingProfileEntity entity = datingMapper.selectDatingProfileById(id);
        if (entity == null) throw new DataNotExistException(Messages.get("dating.roommatePostMissing"));
        if (entity.getState() != null && entity.getState() == 0) {
            throw new DataNotExistException(Messages.get("dating.roommatePostMissing"));
        }
        return profileEntityToVO(entity);
    }

    public List<DatingProfileVO> queryDatingProfile(Integer start, Integer size, Integer area) {
        List<DatingProfileEntity> list = datingMapper.selectDatingProfilePage(start, size, area);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolved = resolveAuthors(
                list.stream().map(DatingProfileEntity::getUsername).toList());
        return list.stream().map(e -> {
            DatingProfileVO vo = profileEntityToVO(e, resolved);
            String hint = Messages.forRequest("dating.contactDetails");
            vo.setQq(hint);
            vo.setWechat(hint);
            return vo;
        }).collect(Collectors.toList());
    }

    public List<DatingProfileVO> queryMyRoommateProfiles(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<DatingProfileEntity> list = datingMapper.selectDatingProfileByUsername(user.getUsername());
        if (list == null || list.isEmpty()) return new ArrayList<>();
        List<DatingProfileEntity> visible = list.stream()
                .filter(e -> e.getState() == null || e.getState() != 0)
                .toList();
        if (visible.isEmpty()) return new ArrayList<>();
        java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolved = resolveAuthors(
                visible.stream().map(DatingProfileEntity::getUsername).toList());
        return visible.stream().map(e -> {
            DatingProfileVO vo = profileEntityToVO(e, resolved);
            vo.setPictureURL(getRoommateProfilePictureURL(e.getProfileId()));
            return vo;
        }).collect(Collectors.toList());
    }

    public void updateRoommateProfile(DatingPublishDTO dto, Integer profileId) {
        DatingProfileEntity entity = datingMapper.selectDatingProfileById(profileId);
        if (entity == null) return;
        dtoToProfileEntity(dto, entity);
        datingMapper.updateRoommateProfile(entity);
    }

    public void updateRoommateProfileState(Integer id, Integer state) {
        if (state == null || (state != 0 && state != 1)) {
            throw new IllegalArgumentException("state must be 0 (hidden) or 1 (visible)");
        }
        datingMapper.updateRoommateProfileState(id, state);
    }

    public void verifyRoommateProfileOwner(String sessionId, Integer profileId) throws DataNotExistException, NoAccessException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingProfileEntity profile = datingMapper.selectDatingProfileById(profileId);
        if (profile == null) throw new DataNotExistException(Messages.get("dating.roommatePostMissing"));
        if (!user.getUsername().equals(profile.getUsername())) throw new NoAccessException(Messages.get("dating.noAccess"));
    }

    public Integer addRoommateProfile(String sessionId, DatingPublishDTO dto) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingProfileEntity entity = new DatingProfileEntity();
        entity.setUsername(user.getUsername());
        dtoToProfileEntity(dto, entity);
        datingMapper.insertRoommateProfile(entity);
        return entity.getProfileId();
    }

    public void uploadPicture(int id, InputStream inputStream) {
        try {
            storedAssets.uploadObject("dating/" + id + ".jpg", inputStream);
        } catch (Exception e) {
            logger.error("上传室友信息图片失败，id={}", id, e);
            throw new RuntimeException(Messages.get("upload.failed"), e);
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    logger.warn("关闭室友信息图片上传输入流失败，id={}", id, e);
                }
            }
        }
    }

    public void movePictureFromTempObject(int id, String objectKey, String sessionId) {
        uploads.moveUpload(sessionId, objectKey, "dating/" + id + ".jpg");
    }

    public DatingPickVO queryRoommatePick(Integer profileId, String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingPickEntity entity = datingMapper.selectDatingPick(profileId, user.getUsername());
        return entity == null ? null : pickEntityToVO(entity);
    }

    public boolean checkIsPickPageHidden(String sessionId, int pickId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingPickEntity entity = queryRoommatePickById(pickId);
        if (entity != null) {
            if (Integer.valueOf(1).equals(entity.getState())) return true;
            return entity.getUsername().equals(user.getUsername());
        }
        return false;
    }

    public DatingPickEntity queryRoommatePickById(int id) {
        return datingMapper.selectDatingPickById(id);
    }

    /** 按 ID 查询撩一下记录并转为 VO（供 Controller 详情页使用） */
    public DatingPickVO getRoommatePickDetailVo(int id) {
        DatingPickEntity e = datingMapper.selectDatingPickById(id);
        return e == null ? null : pickEntityToVO(e);
    }

    /** 提交撩一下前校验：资料未隐藏、非本人发布、未重复撩。 */
    public void verifyRoommatePickRequestAccess(String sessionId, Integer profileId) throws RepeatPickException, SelfPickException, DataNotExistException {
        if (profileId == null) return;
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingProfileEntity profile = datingMapper.selectDatingProfileById(profileId);
        if (profile == null || (profile.getState() != null && profile.getState() == 0))
            throw new DataNotExistException(Messages.get("dating.roommatePostMissing"));
        if (user.getUsername().equals(profile.getUsername()))
            throw new SelfPickException(Messages.get("dating.selfPickNotAllowed"));
        DatingPickEntity existing = datingMapper.selectDatingPick(profileId, user.getUsername());
        if (existing != null && !Integer.valueOf(-1).equals(existing.getState()))
            throw new RepeatPickException(Messages.get("dating.duplicatePick"));
    }

    public void verifyRoommatePickViewAccess(String sessionId, int id) throws DataNotExistException, NoAccessException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingPickEntity entity = datingMapper.selectDatingPickById(id);
        if (entity == null) throw new DataNotExistException(Messages.get("dating.pickMissing"));
        if (entity.getRoommateProfile() != null && entity.getRoommateProfile().getUsername().equals(user.getUsername()))
            return;
        throw new NoAccessException(Messages.get("dating.pickViewNoAccess"));
    }

    @Transactional("appTransactionManager")
    public void addRoommatePick(String sessionId, DatingPickSubmitDTO dto) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DatingPickEntity pick = new DatingPickEntity();
        DatingProfileEntity ref = new DatingProfileEntity();
        ref.setProfileId(dto.getProfileId());
        pick.setRoommateProfile(ref);
        pick.setUsername(user.getUsername());
        pick.setContent(dto.getContent());
        datingMapper.insertRoommatePick(pick);
        DatingProfileEntity profile = datingMapper.selectDatingProfileById(dto.getProfileId());
        interactionNotificationService.createInteractionNotification(
                "dating",
                "pick_received",
                profile != null ? profile.getUsername() : null,
                user.getUsername(),
                toStringValue(pick.getPickId()),
                toStringValue(profile != null ? profile.getProfileId() : null),
                "received",
                "收到新的撩一下",
                StringUtils.isNotBlank(dto.getContent())
                        ? user.getUsername() + " 向你发起了撩一下：" + dto.getContent()
                        : user.getUsername() + " 向你发起了撩一下"
        );
    }

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void updateRoommatePickState(Integer id, Integer state) throws DataNotExistException, NoAccessException {
        DatingPickEntity entity = datingMapper.selectDatingPickById(id);
        if (entity == null) throw new DataNotExistException(Messages.get("dating.pickRecordMissing"));
        if (Integer.valueOf(0).equals(entity.getState())) {
            datingMapper.updateRoommatePickState(id, state);
            String nickname = entity.getRoommateProfile() != null && StringUtils.isNotBlank(entity.getRoommateProfile().getNickname())
                    ? entity.getRoommateProfile().getNickname()
                    : "对方";
            boolean accepted = Integer.valueOf(1).equals(state);
            interactionNotificationService.createInteractionNotification(
                    "dating",
                    accepted ? "pick_accepted" : "pick_rejected",
                    entity.getUsername(),
                    entity.getRoommateProfile() != null ? entity.getRoommateProfile().getUsername() : null,
                    toStringValue(entity.getPickId()),
                    toStringValue(entity.getRoommateProfile() != null ? entity.getRoommateProfile().getProfileId() : null),
                    "sent",
                    accepted ? "撩一下已通过" : "撩一下未通过",
                    accepted ? nickname + " 通过了你的请求" : nickname + " 拒绝了你的请求"
            );
            return;
        }
        throw new NoAccessException(Messages.get("dating.pickAlreadyHandled"));
    }

    public List<DatingPickVO> queryMySentPicks(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<DatingPickEntity> list = datingMapper.selectDatingPickListByUsername(user.getUsername(), MY_PICK_LIMIT);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolved = resolvePickProfileAuthors(list);
        return list.stream().map(e -> {
            DatingPickVO vo = pickEntityToVO(e, resolved);
            if (e.getRoommateProfile() != null && e.getRoommateProfile().getProfileId() != null)
                vo.getRoommateProfile().setPictureURL(getRoommateProfilePictureURL(e.getRoommateProfile().getProfileId()));
            // Only expose target's contact info if the pick has been accepted (state == 1)
            if (!Integer.valueOf(1).equals(e.getState()) && vo.getRoommateProfile() != null) {
                vo.getRoommateProfile().setQq(null);
                vo.getRoommateProfile().setWechat(null);
            }
            return vo;
        }).collect(Collectors.toList());
    }

    public List<DatingPickVO> queryMyReceivedPicks(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<DatingPickEntity> list = datingMapper.selectReceivedRoommatePickListByProfileOwner(user.getUsername(), MY_PICK_LIMIT);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolved = resolvePickProfileAuthors(list);
        return list.stream().map(e -> {
            DatingPickVO vo = pickEntityToVO(e, resolved);
            if (e.getRoommateProfile() != null && e.getRoommateProfile().getProfileId() != null) {
                vo.getRoommateProfile().setPictureURL(getRoommateProfilePictureURL(e.getRoommateProfile().getProfileId()));
            }
            return vo;
        }).collect(Collectors.toList());
    }

    public void deleteDatingImage(int id) {
        try {
            storedAssets.deleteObject("dating/" + id + ".jpg");
        } catch (Exception e) {
            logger.warn("删除室友信息图片失败，id={}", id, e);
        }
    }

    public void deleteDatingProfile(int id) {
        datingMapper.deleteRoommateProfile(id);
    }

    public String getRoommateProfilePictureURL(int id) {
        return storedAssets.generatePresignedUrl("dating/" + id + ".jpg", 30, TimeUnit.MINUTES);
    }

    private void dtoToProfileEntity(DatingPublishDTO dto, DatingProfileEntity entity) {
        entity.setNickname(dto.getNickname());
        entity.setGrade(dto.getGrade());
        entity.setFaculty(dto.getFaculty());
        entity.setHometown(dto.getHometown());
        entity.setContent(dto.getContent());
        entity.setQq(dto.getQq());
        entity.setWechat(dto.getWechat());
        entity.setArea(dto.getArea());
    }

    private java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolveAuthors(List<String> usernames) {
        if (publicAuthorResolver == null || usernames == null || usernames.isEmpty()) {
            return java.util.Map.of();
        }
        return publicAuthorResolver.resolveAll(usernames);
    }

    private java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolvePickProfileAuthors(List<DatingPickEntity> list) {
        List<String> usernames = list.stream()
                .map(DatingPickEntity::getRoommateProfile)
                .filter(java.util.Objects::nonNull)
                .map(DatingProfileEntity::getUsername)
                .toList();
        return resolveAuthors(usernames);
    }

    private DatingProfileVO profileEntityToVO(DatingProfileEntity e) {
        PublicAuthorResolver.AuthorPublic author = publicAuthorResolver == null
                ? new PublicAuthorResolver.AuthorPublic(null, null)
                : publicAuthorResolver.resolve(e.getUsername());
        return profileEntityToVO(e, author);
    }

    private DatingProfileVO profileEntityToVO(
            DatingProfileEntity e,
            java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolvedAuthors) {
        PublicAuthorResolver.AuthorPublic fallback = new PublicAuthorResolver.AuthorPublic(null, null);
        PublicAuthorResolver.AuthorPublic author = resolvedAuthors.getOrDefault(e.getUsername(), fallback);
        return profileEntityToVO(e, author);
    }

    private DatingProfileVO profileEntityToVO(DatingProfileEntity e, PublicAuthorResolver.AuthorPublic author) {
        DatingProfileVO vo = new DatingProfileVO();
        vo.setProfileId(e.getProfileId());
        // authorId 指向发布者，不是被介绍的室友人物
        vo.setAuthorId(author.authorId());
        vo.setUsername(author.responseName());
        vo.setNickname(e.getNickname());
        vo.setGrade(e.getGrade());
        vo.setFaculty(e.getFaculty());
        vo.setHometown(e.getHometown());
        vo.setContent(e.getContent());
        vo.setQq(e.getQq());
        vo.setWechat(e.getWechat());
        vo.setArea(e.getArea());
        vo.setState(e.getState());
        return vo;
    }

    private DatingPickVO pickEntityToVO(DatingPickEntity e) {
        DatingPickVO vo = new DatingPickVO();
        vo.setPickId(e.getPickId());
        vo.setUsername(e.getUsername());
        vo.setContent(e.getContent());
        vo.setState(e.getState());
        if (e.getRoommateProfile() != null) vo.setRoommateProfile(profileEntityToVO(e.getRoommateProfile()));
        return vo;
    }

    private DatingPickVO pickEntityToVO(
            DatingPickEntity e,
            java.util.Map<String, PublicAuthorResolver.AuthorPublic> resolvedAuthors) {
        DatingPickVO vo = new DatingPickVO();
        vo.setPickId(e.getPickId());
        vo.setUsername(e.getUsername());
        vo.setContent(e.getContent());
        vo.setState(e.getState());
        if (e.getRoommateProfile() != null) {
            vo.setRoommateProfile(profileEntityToVO(e.getRoommateProfile(), resolvedAuthors));
        }
        return vo;
    }

    private String toStringValue(Integer value) {
        return value == null ? null : String.valueOf(value);
    }
    @org.springframework.transaction.annotation.Transactional(value="appTransactionManager", rollbackFor=Exception.class)
    public void publishProfile(String sessionId, DatingPublishDTO dto,
            org.springframework.web.multipart.MultipartFile file, String objectKey) throws Exception {
        int id = addRoommateProfile(sessionId, dto);
        if (file != null && !file.isEmpty()) uploadPicture(id, file.getInputStream());
        else if (objectKey != null && !objectKey.isBlank()) movePictureFromTempObject(id, objectKey, sessionId);
    }

}
