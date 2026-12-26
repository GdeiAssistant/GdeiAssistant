package cn.gdeiassistant.core.announcement.service;

import cn.gdeiassistant.common.exception.tokenvalidexception.TokenExpiredException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.core.announcement.mapper.AnnouncementMapper;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.springframework.stereotype.Service;

/** Which announcements each account has read; the unread badge is shared by all clients. */
@Service
public class AnnouncementReceiptService {

    private final AnnouncementMapper announcements;
    private final UserCertificateService certificates;

    public AnnouncementReceiptService(AnnouncementMapper announcements, UserCertificateService certificates) {
        this.announcements = announcements;
        this.certificates = certificates;
    }

    public int countUnread(String sessionId) throws TokenExpiredException {
        return announcements.countUnread(username(sessionId));
    }

    /** @return false when the announcement does not exist */
    public boolean markRead(String sessionId, int id) throws TokenExpiredException {
        String username = username(sessionId);
        if (announcements.queryAnnouncementById(id) == null) {
            return false;
        }
        announcements.markRead(username, id);
        return true;
    }

    public void markAllRead(String sessionId) throws TokenExpiredException {
        announcements.markAllRead(username(sessionId));
    }

    private String username(String sessionId) throws TokenExpiredException {
        var user = certificates.getUserLoginCertificate(sessionId);
        if (user == null) {
            throw new TokenExpiredException(Messages.get("token.expired"));
        }
        return user.getUsername();
    }
}
