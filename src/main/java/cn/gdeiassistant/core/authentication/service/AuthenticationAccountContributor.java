package cn.gdeiassistant.core.authentication.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.authentication.mapper.AuthenticationMapper;
import org.springframework.stereotype.Component;

/**
 * 注销账号时同步清除实名认证敏感信息。
 */
@Component
public class AuthenticationAccountContributor implements AccountLifecycleContributor {

    private final AuthenticationMapper authenticationMapper;

    public AuthenticationAccountContributor(AuthenticationMapper authenticationMapper) {
        this.authenticationMapper = authenticationMapper;
    }

    @Override
    public void purge(AccountClosure closure) {
        if (authenticationMapper.selectAuthentication(closure.username()) != null) {
            authenticationMapper.deleteAuthentication(closure.username());
        }
    }
}
