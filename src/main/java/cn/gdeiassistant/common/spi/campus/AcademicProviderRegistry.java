package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AcademicProviderRegistry {

    private final SchoolResolver resolver;
    @Autowired(required = false)
    private List<DynamicSource> dynamicSources = List.of();
    private final Map<String, AcademicProvider> providers = new HashMap<>();

    public AcademicProviderRegistry(SchoolResolver resolver, List<AcademicProvider> providers) {
        this.resolver = resolver;
        register(providers);
    }

    public interface Source {
        List<AcademicProvider> providers();
    }

    public interface DynamicSource {
        AcademicProvider forSchool(String schoolId);
    }

    @Autowired(required = false)
    void addSchools(List<Source> sources) {
        sources.forEach(source -> register(source.providers()));
    }

    private void register(List<AcademicProvider> providers) {
        for (AcademicProvider provider : providers) {
            String schoolId = provider.schoolId();
            if (this.providers.putIfAbsent(schoolId, provider) != null) {
                throw new IllegalStateException("Duplicate academic provider for school " + schoolId);
            }
        }
    }

    public AcademicProvider forUser(String username) {
        return forSchool(resolver.resolve(username));
    }

    public AcademicProvider forEligibleUser(String username) {
        return lookup(resolver.resolve(username), !dynamicSources.isEmpty() && username != null && username.contains(":"));
    }

    public AcademicProvider forSchool(String schoolId) {
        return lookup(schoolId, false);
    }

    private AcademicProvider lookup(String schoolId, boolean mayBeWithdrawn) {
        AcademicProvider provider = providers.get(schoolId);
        for (var source : dynamicSources) {
            var candidate = source.forSchool(schoolId);
            if (candidate == null) continue;
            if (provider != null) throw new IllegalStateException("Duplicate academic provider for school " + schoolId);
            provider = candidate;
        }
        if (provider == null) {
            if (mayBeWithdrawn) throw new FeatureNotEnabledException();
            throw new IllegalStateException("No academic provider registered for school " + schoolId);
        }
        return provider;
    }
}
