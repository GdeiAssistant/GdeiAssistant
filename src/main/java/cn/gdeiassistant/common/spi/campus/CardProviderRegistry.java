package cn.gdeiassistant.common.spi.campus;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class CardProviderRegistry {

    private final SchoolResolver resolver;
    private final Map<String, CardProvider> providers = new HashMap<>();

    public CardProviderRegistry(SchoolResolver resolver, List<CardProvider> providers) {
        this.resolver = resolver;
        for (CardProvider provider : providers) {
            String schoolId = provider.schoolId();
            if (this.providers.putIfAbsent(schoolId, provider) != null) {
                throw new IllegalStateException("Duplicate card provider for school " + schoolId);
            }
        }
    }

    public CardProvider forUser(String username) {
        return forSchool(resolver.resolve(username));
    }

    public CardProvider forSchool(String schoolId) {
        CardProvider provider = providers.get(schoolId);
        if (provider == null) {
            throw new IllegalStateException("No card provider registered for school " + schoolId);
        }
        return provider;
    }
}
