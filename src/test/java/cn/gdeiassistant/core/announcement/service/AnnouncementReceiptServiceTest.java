package cn.gdeiassistant.core.announcement.service;

import cn.gdeiassistant.common.exception.tokenvalidexception.TokenExpiredException;
import cn.gdeiassistant.common.pojo.entity.AnnouncementEntity;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.announcement.mapper.AnnouncementMapper;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnnouncementReceiptServiceTest {

    private final AnnouncementMapper mapper = mock(AnnouncementMapper.class);
    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final AnnouncementReceiptService receipts = new AnnouncementReceiptService(mapper, certificates);

    @BeforeEach
    void signIn() {
        when(certificates.getUserLoginCertificate("session-1")).thenReturn(new User("alice"));
    }

    @Test
    void marksOnlyExistingAnnouncements() throws Exception {
        when(mapper.queryAnnouncementById(1)).thenReturn(new AnnouncementEntity());

        assertTrue(receipts.markRead("session-1", 1));
        assertFalse(receipts.markRead("session-1", 2));

        verify(mapper).markRead("alice", 1);
        verify(mapper, never()).markRead("alice", 2);
    }

    @Test
    void openingStillWorksWhenTheReceiptCannotBeStored() {
        doThrow(new IllegalStateException("database unavailable")).when(mapper).markRead(anyString(), anyInt());

        assertDoesNotThrow(() -> receipts.recordOpened("session-1", 1));
        assertDoesNotThrow(() -> receipts.recordOpened("expired", 1));
    }

    @Test
    void markingAllReadNeedsASession() throws Exception {
        receipts.markAllRead("session-1");
        verify(mapper).markAllRead("alice");

        assertThrows(TokenExpiredException.class, () -> receipts.markAllRead("expired"));
    }
}
