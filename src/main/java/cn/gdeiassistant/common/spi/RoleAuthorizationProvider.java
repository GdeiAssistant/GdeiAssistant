package cn.gdeiassistant.common.spi;

/**
 * 角色鉴权窄接口，避免 common 层反向依赖 core.admin。
 */
public interface RoleAuthorizationProvider {

    /**
     * 判断指定校园账号是否拥有任一目标角色（SUPER_ADMIN 拥有全部权限）。
     */
    boolean hasAnyRole(String username, String... roles);
}
