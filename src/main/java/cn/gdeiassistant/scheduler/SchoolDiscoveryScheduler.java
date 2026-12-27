package cn.gdeiassistant.scheduler;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.core.userlogin.service.SchoolDiscoveryService;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Conditional(CampusAdapterConfigured.class)
@ConditionalOnProperty(prefix = "campus.directory", name = {"enabled", "health-enabled", "discovery-enabled"}, havingValue = "true")
public record SchoolDiscoveryScheduler(SchoolDiscoveryService service,
        @Value("${campus.directory.warehouse-url:https://codeload.github.com/ShiGuangSchedule/shiguang_warehouse/zip/refs/heads/main}")
        String url) {
    @Scheduled(cron = "0 0 3 * * *")
    public void checkDue() {
        try {
            service.sync(url);
        } catch (Exception failure) {
            LoggerFactory.getLogger(getClass()).warn("School discovery failed ({})", failure.getClass().getSimpleName());
        }
    }
}
