package cn.gdeiassistant.core.ipaddress.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.ipaddress.mapper.IPAddressMapper;
import org.springframework.stereotype.Component;

/**
 * IP records live in the log database, outside the closure transaction, so they are erased by the
 * retried cleanup after commit.
 */
@Component
public class IPAddressAccountContributor implements AccountLifecycleContributor {

    private final IPAddressMapper ipAddressMapper;

    public IPAddressAccountContributor(IPAddressMapper ipAddressMapper) {
        this.ipAddressMapper = ipAddressMapper;
    }

    @Override
    public void cleanupAfterCommit(AccountClosure closure) {
        ipAddressMapper.deleteByUsername(closure.username());
    }
}
