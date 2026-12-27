package cn.gdeiassistant.common.exception;

import java.util.List;

/**
 * ProviderChain 中所有 provider 均不可用时抛出的异常。
 */
public class ProviderChainExhaustedException extends ProviderException {

    private final List<String> attemptedProviders;

    public ProviderChainExhaustedException(List<String> attemptedProviders) {
        super("capability.providersUnavailable", new Object[]{String.join(" -> ", attemptedProviders)}, null);
        this.attemptedProviders = attemptedProviders;
    }

    public List<String> getAttemptedProviders() {
        return attemptedProviders;
    }
}
