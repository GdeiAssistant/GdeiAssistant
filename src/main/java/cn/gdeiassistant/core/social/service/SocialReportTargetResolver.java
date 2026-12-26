package cn.gdeiassistant.core.social.service;

import cn.gdeiassistant.common.spi.ReportTargetResolver;
import cn.gdeiassistant.core.social.exception.SocialException;
import org.springframework.stereotype.Component;

/** Clients only ever see a user's public id; the username stays inside the moderation queue. */
@Component
public class SocialReportTargetResolver implements ReportTargetResolver {

    private final SocialIdentityService identities;

    public SocialReportTargetResolver(SocialIdentityService identities) {
        this.identities = identities;
    }

    @Override
    public String module() {
        return "social";
    }

    @Override
    public String storedTargetId(String reportedId) {
        try {
            return identities.requireActiveByPublicId(reportedId).getUsername();
        } catch (SocialException e) {
            return null;
        }
    }
}
