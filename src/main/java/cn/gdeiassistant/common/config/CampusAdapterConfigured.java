package cn.gdeiassistant.common.config;

import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Shared infrastructure is needed when at least one adapter is configured. */
public final class CampusAdapterConfigured extends AnyNestedCondition {

    public CampusAdapterConfigured() {
        super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnProperty("campus.adapters.zfsoft.base-url")
    static class Zfsoft { }

    @ConditionalOnProperty("campus.adapters.qiangzhi.base-url")
    static class Qiangzhi { }

    @ConditionalOnProperty("campus.adapters.supwisdom.base-url")
    static class Supwisdom { }
}
