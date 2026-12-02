package cn.gdeiassistant.core.feedback.service;

import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.account.AccountLifecycleContributor;
import cn.gdeiassistant.core.feedback.mapper.FeedbackMapper;
import org.springframework.stereotype.Component;

/**
 * 注销账号时匿名化历史反馈并清除联系方式，避免同名新账号读取旧反馈。
 */
@Component
public class FeedbackAccountContributor implements AccountLifecycleContributor {

    private final FeedbackMapper feedbackMapper;

    public FeedbackAccountContributor(FeedbackMapper feedbackMapper) {
        this.feedbackMapper = feedbackMapper;
    }

    @Override
    public void purge(AccountClosure closure) {
        feedbackMapper.anonymizeByUsername(closure.username(), closure.anonymizedUsername());
    }
}
