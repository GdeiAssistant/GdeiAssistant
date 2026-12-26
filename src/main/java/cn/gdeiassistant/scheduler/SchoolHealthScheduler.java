package cn.gdeiassistant.scheduler;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.core.userlogin.service.SchoolHealthService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
@Conditional(CampusAdapterConfigured.class)
@ConditionalOnProperty(prefix = "campus.directory", name = {"enabled", "health-enabled"}, havingValue = "true")
public record SchoolHealthScheduler(SchoolHealthService health) {
    @Scheduled(cron = "0 */10 * * * *")
    public void checkDue() {
        health.checkDue();
    }
}
