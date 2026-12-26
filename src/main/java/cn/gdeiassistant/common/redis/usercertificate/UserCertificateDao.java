package cn.gdeiassistant.common.redis.usercertificate;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;

public interface UserCertificateDao {

    User queryUserCookieCertificate(String cookieId);

    void saveUserCookieCertificate(String cookieId, String username, String password);

    void updateUserCookieCertificateExpiration(String cookieId);

    User queryUserLoginCertificate(String sessionId);

    void saveUserLoginCertificate(String session, String username, String password);

    void saveBoundLogin(String session, String username, String password, String binding);

    void updateUserLoginCertificateExpiration(String sessionId);

    void deleteUserLoginCertificate(String sessionId);

    void deleteUserSessionCertificate(String sessionId);

    void deleteUserLoginCertificatesByUsername(String username);

    void deleteUserSessionCertificatesByUsername(String username);

    UserCertificateEntity queryUserSessionCertificate(String sessionId);

    void saveUserSessionCertificate(String sessionId, UserCertificateEntity user);

}
