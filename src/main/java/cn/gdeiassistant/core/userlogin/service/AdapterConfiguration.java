package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.OkHttpCampusAdapterClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;

@Configuration(proxyBeanMethods = false)
@Conditional(CampusAdapterConfigured.class)
public record AdapterConfiguration(CampusProperties properties, SchoolDirectory directory, UserDataService data,
                                   UserCertificateService certificates, AdapterSessionCache cache,
                                   StringEncryptUtils encryption) {

    private CampusAdapterClient client(AdapterKind kind) {
        var adapter = properties.adapters().get(kind);
        return new OkHttpCampusAdapterClient(kind, adapter.baseUrl(), adapter.token(), adapter.timeoutMs());
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.zfsoft.base-url")
    CampusAdapterClient zfsoftAdapterClient() {
        return client(AdapterKind.ZFSOFT);
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.qiangzhi.base-url")
    CampusAdapterClient qiangzhiAdapterClient() {
        return client(AdapterKind.QIANGZHI);
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.supwisdom.base-url")
    CampusAdapterClient supwisdomAdapterClient() {
        return client(AdapterKind.SUPWISDOM);
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.zfsoft.base-url")
    AdapterAuthProvider zfsoftAuthProvider(@Qualifier("zfsoftAdapterClient") CampusAdapterClient client,
                                          Optional<SchoolHealthService> health) {
        return new AdapterAuthProvider(AdapterKind.ZFSOFT, properties, client, data, certificates, cache,
                encryption, directory, health.orElse(null));
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.qiangzhi.base-url")
    AdapterAuthProvider qiangzhiAuthProvider(@Qualifier("qiangzhiAdapterClient") CampusAdapterClient client,
                                            Optional<SchoolHealthService> health) {
        return new AdapterAuthProvider(AdapterKind.QIANGZHI, properties, client, data, certificates, cache,
                encryption, directory, health.orElse(null));
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.supwisdom.base-url")
    AdapterAuthProvider supwisdomAuthProvider(@Qualifier("supwisdomAdapterClient") CampusAdapterClient client,
                                             Optional<SchoolHealthService> health) {
        return new AdapterAuthProvider(AdapterKind.SUPWISDOM, properties, client, data, certificates, cache,
                encryption, directory, health.orElse(null));
    }

    @Bean
    @ConditionalOnProperty(prefix = "campus.directory", name = {"enabled", "health-enabled"}, havingValue = "true")
    ThreadPoolTaskExecutor schoolHealthExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(256);
        executor.setThreadNamePrefix("school-health-");
        return executor;
    }

    @Bean
    @ConditionalOnProperty(prefix = "campus.directory", name = {"enabled", "health-enabled"}, havingValue = "true")
    SchoolHealthService schoolHealthService(SchoolDirectoryMapper mapper, Map<String, CampusAdapterClient> clients,
                                            Optional<Clock> clock, @Qualifier("schoolHealthExecutor") Executor feedback) {
        return new SchoolHealthService(mapper, directory, properties, clients, clock.orElseGet(Clock::systemUTC), feedback);
    }

    @Bean
    @ConditionalOnProperty(prefix = "campus.directory", name = {"enabled", "health-enabled", "discovery-enabled"}, havingValue = "true")
    SchoolDiscoveryService schoolDiscoveryService(SchoolDirectoryMapper mapper, SchoolCatalog catalog, Optional<Clock> clock) {
        return new SchoolDiscoveryService(mapper, directory, catalog.configuredNames, clock.orElseGet(Clock::systemUTC));
    }
}
