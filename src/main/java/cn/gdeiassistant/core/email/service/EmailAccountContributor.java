package cn.gdeiassistant.core.email.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.email.mapper.EmailMapper;
import org.springframework.stereotype.Component;

/**
 * 注销账号时同步清除绑定邮箱。
 */
@Component
public class EmailAccountContributor implements AccountLifecycleContributor {

    private final EmailMapper emailMapper;

    public EmailAccountContributor(EmailMapper emailMapper) {
        this.emailMapper = emailMapper;
    }

    @Override
    public void purge(AccountClosure closure) {
        if (emailMapper.selectEmail(closure.username()) != null) {
            emailMapper.deleteEmail(closure.username());
        }
    }
}
