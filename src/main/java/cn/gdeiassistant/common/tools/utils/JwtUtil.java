package cn.gdeiassistant.common.tools.utils;

import cn.gdeiassistant.common.pojo.config.JWTConfig;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;

/**
 * 无状态 JWT 工具类，用于前后端分离场景下的登录鉴权。
 * Token 载荷包含 sessionId、username（应用内身份）、school（仅供展示）、过期时间等。
 */
@Component
public class JwtUtil {

    private static final String ISSUER = "gdeiassistant";
    private static final int EXPIRE_DAYS = 7;

    private final JWTConfig jwtConfig;

    public JwtUtil(JWTConfig jwtConfig) {
        this.jwtConfig = jwtConfig;
    }

    private void ensureSecretConfigured() {
        String secret = jwtConfig.getSecret();
        if (secret == null || secret.isEmpty()) {
            throw new IllegalStateException("JWT secret is not configured. Set the JWT_SECRET environment variable.");
        }
    }

    /**
     * 为指定用户签发 JWT（载荷含 sessionId，供移动端或兼容场景使用）
     *
     * @param sessionId 会话标识（与 Redis 中用户凭证对应）
     * @param username  应用内身份
     * @param school    登录时的实际学校，仅供客户端展示
     * @return JWT 字符串
     */
    public String createToken(String sessionId, String username, String school) {
        ensureSecretConfigured();
        return JWT.create()
                .withIssuer(ISSUER)
                .withClaim("username", username)
                .withClaim("school", school)
                .withClaim("sessionId", sessionId)
                .withExpiresAt(Date.from(LocalDateTime.now().plusDays(EXPIRE_DAYS).atZone(ZoneId.systemDefault()).toInstant()))
                .sign(Algorithm.HMAC256(jwtConfig.getSecret()));
    }

    /**
     * 校验并解析 JWT，校验签名与过期时间
     *
     * @param token JWT 字符串
     * @return 载荷中的 claims，包含 username、sessionId 等
     * @throws JWTVerificationException 签名无效或已过期
     */
    public Map<String, Claim> verifyAndParse(String token) throws JWTVerificationException {
        ensureSecretConfigured();
        JWTVerifier verifier = JWT.require(Algorithm.HMAC256(jwtConfig.getSecret()))
                .withIssuer(ISSUER)
                .build();
        DecodedJWT decoded = verifier.verify(token);
        return decoded.getClaims();
    }

}
