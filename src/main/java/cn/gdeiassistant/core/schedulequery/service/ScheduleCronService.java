package cn.gdeiassistant.core.schedulequery.service;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import org.springframework.beans.factory.annotation.Qualifier;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.schedulequery.pojo.ScheduleQueryResult;
import cn.gdeiassistant.core.schedulequery.pojo.vo.ScheduleQueryVO;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.common.spi.CacheAllowUserProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;

@Service
@Profile("production")
public class ScheduleCronService {

    private final java.util.concurrent.Executor campusSyncExecutor;
    private final java.util.concurrent.atomic.AtomicBoolean running = new java.util.concurrent.atomic.AtomicBoolean();

    private final Logger logger = LoggerFactory.getLogger(ScheduleCronService.class);

    private final UserLoginService userLoginService;

    private final ScheduleService scheduleService;

    private final CacheAllowUserProvider cacheAllowUserProvider;

    private final ScheduleDao scheduleDao;

    private final CampusCredentialService campusCredentialService;

    private final AcademicProviderRegistry providers;

    public ScheduleCronService(@Qualifier("campusSyncExecutor") java.util.concurrent.Executor campusSyncExecutor,
            UserLoginService userLoginService, ScheduleService scheduleService,
            CacheAllowUserProvider cacheAllowUserProvider, ScheduleDao scheduleDao,
            CampusCredentialService campusCredentialService, AcademicProviderRegistry providers) {
        this.campusSyncExecutor = campusSyncExecutor;
        this.userLoginService = userLoginService;
        this.scheduleService = scheduleService;
        this.cacheAllowUserProvider = cacheAllowUserProvider;
        this.scheduleDao = scheduleDao;
        this.campusCredentialService = campusCredentialService;
        this.providers = providers;
    }

    /**
     * 同步教务系统实时课表信息（可由 Scheduler 或 HTTP /cron/schedule 触发）。
     */
    public void synchronizeScheduleData() {
        if (!running.compareAndSet(false, true)) return;
        logger.info("{}启动了查询保存用户课表信息的任务", LocalDateTime.now().atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm:ss")));
        List<CompletableFuture<Void>> pendingTasks = new ArrayList<>();
        try {
            List<User> userList = campusCredentialService.filterUsersWithEffectiveQuickAuth(
                    cacheAllowUserProvider.listCacheAllowUsers()
            );
            //设置线程信号量，限制最大同时查询的线程数为5
            Semaphore semaphore = new Semaphore(5);
            for (User user : userList) {
                if (user == null || !LegacyCampus.allowsLogin(user.getUsername())) continue;
                try {
                    if (!providers.forUser(user.getUsername()).usesCache()) continue;
                    ScheduleDocument scheduleDocument = scheduleDao.querySchedule(user.getUsername());
                    //如果最后更新日期距今已超过3天，则进行更新
                    if (scheduleDocument == null || Duration.between(scheduleDocument.getUpdateDateTime()
                            .toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime(), LocalDateTime.now()).toDays() >= 3) {
                        CompletableFuture<ScheduleQueryVO> future = CompletableFuture.supplyAsync(() -> asyncQuerySchedule(semaphore, user).join(), campusSyncExecutor);
                        User finalUser = user;
                        CompletableFuture<Void> completion = future.handle((result, throwable) -> {
                            if (throwable != null) {
                                logger.error("定时查询保存课表信息异常：", throwable);
                                return null;
                            }
                            try {
                                if (result != null) {
                                    ScheduleDocument document = new ScheduleDocument();
                                    if (scheduleDocument != null && scheduleDocument.getId() != null) {
                                        document.setId(scheduleDocument.getId());
                                    }
                                    document.setUsername(finalUser.getUsername());
                                    document.setScheduleList(result.getScheduleList());
                                    document.setUpdateDateTime(new Date());
                                    scheduleDao.saveSchedule(document);
                                }
                            } catch (Exception e) {
                                logger.error("定时查询保存课表信息异常：", e);
                            }
                            return null;
                        });
                        pendingTasks.add(completion);
                        if (pendingTasks.size() == 5) {
                            CompletableFuture.allOf(pendingTasks.toArray(new CompletableFuture[0])).join();
                            pendingTasks.clear();
                        }
                    }
                } catch (Exception e) {
                    logger.error("定时查询保存课表信息异常：", e);
                }
            }
        } catch (Exception e) {
            logger.error("定时查询保存课表信息异常：", e);
        } finally {
            try {
                CompletableFuture.allOf(pendingTasks.toArray(new CompletableFuture<?>[0])).join();
            } catch (Exception e) {
                logger.error("等待定时查询保存课表信息任务完成异常：", e);
            } finally {
                running.set(false);
            }
        }
    }

    /**
     * 异步获取教务系统课表信息
     *
     * @param semaphore
     * @param user
     */
    public CompletableFuture<ScheduleQueryVO> asyncQuerySchedule(Semaphore semaphore, User user) {
        if (user == null || !LegacyCampus.allowsLogin(user.getUsername())) return CompletableFuture.completedFuture(null);
        boolean acquired = false;
        try {
            semaphore.acquire();
            acquired = true;
            String sessionId = UUID.randomUUID().toString().replace("-", "");
            userLoginService.loginWithStoredPrincipal(sessionId, user.getUsername(), user.getPassword());
            ScheduleQueryResult result = scheduleService.querySchedule(sessionId, 0);
            ScheduleQueryVO vo = result != null ? new ScheduleQueryVO(result.getScheduleList(), result.getWeek() != null ? result.getWeek() : 0) : null;
            return CompletableFuture.completedFuture(vo);
        } catch (PasswordIncorrectException ignored) {

        } catch (Exception e) {
            logger.error("定时查询保存课表信息异常：", e);
        } finally {
            if (acquired) {
                semaphore.release();
            }
        }
        return CompletableFuture.completedFuture(null);
    }
}
