package cn.gdeiassistant.core.information.service.announcement;

import cn.gdeiassistant.common.pojo.entity.Announcement;
import cn.gdeiassistant.common.pojo.entity.AnnouncementEntity;
import cn.gdeiassistant.common.spi.AnnouncementStore;
import cn.gdeiassistant.core.i18n.I18nTranslationService;
import cn.gdeiassistant.core.information.converter.AnnouncementConverter;
import cn.gdeiassistant.core.information.pojo.vo.AnnouncementVO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

@Service
public class AnnouncementService {

    private final AnnouncementStore announcementStore;

    private final AnnouncementConverter announcementConverter;

    /** Present only when translation is enabled. */
    private final ObjectProvider<I18nTranslationService> translationService;

    public AnnouncementService(AnnouncementStore announcementStore, AnnouncementConverter announcementConverter,
                               ObjectProvider<I18nTranslationService> translationService) {
        this.announcementStore = announcementStore;
        this.announcementConverter = announcementConverter;
        this.translationService = translationService;
    }

    /**
     * 保存通知公告信息
     *
     * @param announcement 请求体（仅用 title、content）
     */
    public void saveAnnouncement(Announcement announcement) {
        AnnouncementEntity entity = new AnnouncementEntity();
        entity.setTitle(announcement.getTitle());
        entity.setContent(announcement.getContent());
        entity.setPublishTime(new Date());
        announcementStore.insertAnnouncement(entity);
        translationService.ifAvailable(service -> service.prepare(
                Arrays.asList(entity.getTitle(), entity.getContent())));
    }

    public AnnouncementVO queryLatestAnnouncement() {
        AnnouncementEntity entity = announcementStore.queryLatestAnnouncement();
        return entity == null ? null : announcementConverter.toVO(entity);
    }

    public AnnouncementVO queryAnnouncementDetail(Integer id) {
        if (id == null) {
            return null;
        }
        AnnouncementEntity entity = announcementStore.queryAnnouncementById(id);
        return entity == null ? null : announcementConverter.toVO(entity);
    }

    public List<AnnouncementVO> queryAnnouncementPage(Integer start, Integer size) {
        if (start == null || start < 0 || size == null || size <= 0) {
            return new ArrayList<>();
        }
        List<AnnouncementEntity> entityList = announcementStore.queryAnnouncementPage(start, size);
        return entityList == null ? new ArrayList<>() : announcementConverter.toVOList(entityList);
    }
}
