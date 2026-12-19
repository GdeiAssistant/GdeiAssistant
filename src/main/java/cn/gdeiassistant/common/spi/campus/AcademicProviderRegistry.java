package cn.gdeiassistant.common.spi.campus;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AcademicProviderRegistry {

    private final SchoolResolver resolver;
    private final Map<String, AcademicProvider> providers = new HashMap<>();

    public AcademicProviderRegistry(SchoolResolver resolver, List<AcademicProvider> providers) {
        this.resolver = resolver;
        register(providers);
    }

    public interface Source {
        List<AcademicProvider> providers();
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

    public AcademicProvider forSchool(String schoolId) {
        AcademicProvider provider = providers.get(schoolId);
        if (provider == null) {
            throw new IllegalStateException("No academic provider registered for school " + schoolId);
        }
        return provider;
    }
}
