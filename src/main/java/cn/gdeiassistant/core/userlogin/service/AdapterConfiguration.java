package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.OkHttpCampusAdapterClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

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
    @ConditionalOnProperty("campus.adapters.zfsoft.base-url")
    AdapterAuthProvider zfsoftAuthProvider(@Qualifier("zfsoftAdapterClient") CampusAdapterClient client) {
        return new AdapterAuthProvider(AdapterKind.ZFSOFT, properties, client, data, certificates, cache, encryption, directory);
    }

    @Bean
    @ConditionalOnProperty("campus.adapters.qiangzhi.base-url")
    AdapterAuthProvider qiangzhiAuthProvider(@Qualifier("qiangzhiAdapterClient") CampusAdapterClient client) {
        return new AdapterAuthProvider(AdapterKind.QIANGZHI, properties, client, data, certificates, cache, encryption, directory);
    }
}
