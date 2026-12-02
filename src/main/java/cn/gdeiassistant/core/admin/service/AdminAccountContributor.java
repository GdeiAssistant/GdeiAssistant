package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.admin.mapper.AdminRoleMapper;
import cn.gdeiassistant.core.admin.mapper.AdminSanctionMapper;
import org.springframework.stereotype.Component;

/**
 * 注销账号时撤销所有管理员角色授权并解除处罚记录，防止复用校园账号的新用户继承权限。
 */
@Component
public class AdminAccountContributor implements AccountLifecycleContributor {

    private final AdminRoleMapper adminRoleMapper;
    private final AdminSanctionMapper adminSanctionMapper;

    public AdminAccountContributor(
            AdminRoleMapper adminRoleMapper,
            AdminSanctionMapper adminSanctionMapper) {
        this.adminRoleMapper = adminRoleMapper;
        this.adminSanctionMapper = adminSanctionMapper;
    }

    @Override
    public void purge(AccountClosure closure) {
        adminRoleMapper.deleteAllRolesByUsername(closure.username());
        adminSanctionMapper.liftActiveSanctions(closure.username());
    }
}
