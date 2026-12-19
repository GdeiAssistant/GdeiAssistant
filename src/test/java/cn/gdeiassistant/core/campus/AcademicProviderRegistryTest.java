package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.CacheAllowUserProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.demo.DemoAcademicProvider;
import cn.gdeiassistant.core.grade.repository.GradeDao;
import cn.gdeiassistant.core.gradequery.service.GradeCronService;
import cn.gdeiassistant.core.gradequery.service.GradeService;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.core.schedulequery.service.ScheduleCronService;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AcademicProviderRegistryTest {

    private final UserCertificateService certificates = mock(UserCertificateService.class);

    private AnnotationConfigApplicationContext context(MockEnvironment environment) {
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(environment);
        context.getBeanFactory().registerSingleton("userCertificateService", certificates);
        context.getBeanFactory().registerSingleton("eduSystemClient", mock(EduSystemClient.class));
        context.register(DefaultSchoolResolver.class, AcademicProviderRegistry.class,
                GdeiAcademicProvider.class, DemoAcademicProvider.class);
        context.refresh();
        return context;
    }

    @Test
    void demoAccountOverridesDefaultSchool() {
        when(certificates.isDemoAccount("demo-user")).thenReturn(true);
        try (var context = context(new MockEnvironment())) {
            var providers = context.getBean(AcademicProviderRegistry.class);
            assertThat(providers.forUser("demo-user")).isSameAs(context.getBean(DemoAcademicProvider.class));
            assertThat(providers.forUser("student")).isSameAs(context.getBean(GdeiAcademicProvider.class));
        }
    }

    @Test
    void unknownSchoolDoesNotFallBackToAnotherProvider() {
        var environment = new MockEnvironment().withProperty("campus.default-school", "unknown-school");
        try (var context = context(environment)) {
            var providers = context.getBean(AcademicProviderRegistry.class);
            assertThatThrownBy(() -> providers.forUser("student"))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("unknown-school");
        }
    }

    @Test
    void duplicateSchoolIsRejected() {
        assertThatThrownBy(() -> new AcademicProviderRegistry(username -> SchoolId.DEMO,
                List.of(new DemoAcademicProvider(), new DemoAcademicProvider())))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(SchoolId.DEMO);
    }

    @Test
    void demoDefaultDisablesRefreshAndScheduledWritesForOrdinaryUsers() throws Exception {
        var environment = new MockEnvironment().withProperty("campus.default-school", SchoolId.DEMO);
        try (var context = context(environment)) {
            var providers = context.getBean(AcademicProviderRegistry.class);
            var client = context.getBean(EduSystemClient.class);
            var grades = mock(GradeDao.class);
            var schedules = mock(ScheduleDao.class);
            var login = mock(UserLoginService.class);
            var consent = mock(CacheAllowUserProvider.class);
            var credentials = mock(CampusCredentialService.class);
            var users = List.of(new User("student"));
            when(certificates.getUserLoginCertificate("session")).thenReturn(users.get(0));
            when(consent.listCacheAllowUsers()).thenReturn(users);
            when(credentials.filterUsersWithEffectiveQuickAuth(users)).thenReturn(users);

            var gradeService = new GradeService(certificates, grades, providers);
            var scheduleService = new ScheduleService(null, certificates, schedules, client, providers);
            gradeService.updateGradeCache("session");
            scheduleService.updateScheduleCache("session");
            new GradeCronService(Runnable::run, login, gradeService, consent, grades, credentials, providers)
                    .synchronizeGradeData();
            new ScheduleCronService(Runnable::run, login, scheduleService, consent, schedules, credentials, providers)
                    .synchronizeScheduleData();

            assertThat(providers.forUser("student")).isInstanceOf(DemoAcademicProvider.class);
            verifyNoInteractions(grades, schedules, login, client);
        }
    }
}
