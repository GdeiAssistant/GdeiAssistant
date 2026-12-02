package cn.gdeiassistant.core.campuscredential.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.campuscredential.mapper.CampusCredentialConsentMapper;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 注销账号时撤回所有活跃的校园凭证保存授权记录。
 */
@Component
public class CampusCredentialAccountContributor implements AccountLifecycleContributor {

    private final CampusCredentialConsentMapper campusCredentialConsentMapper;

    public CampusCredentialAccountContributor(CampusCredentialConsentMapper campusCredentialConsentMapper) {
        this.campusCredentialConsentMapper = campusCredentialConsentMapper;
    }

    @Override
    public void purge(AccountClosure closure) {
        campusCredentialConsentMapper.revokeActiveConsents(
                closure.username(),
                CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL,
                new Date(),
                "ACCOUNT_CLOSED"
        );
    }
}
