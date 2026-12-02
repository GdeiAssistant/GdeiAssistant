package cn.gdeiassistant.common.spi;

/**
 * 用户处罚状态查询窄接口，避免 common 层反向依赖 core.admin。
 */
public interface UserSanctionProvider {

    /**
     * 判断指定用户当前是否处于生效中的禁言期。
     */
    boolean isUserMuted(String username);
}
