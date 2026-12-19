package cn.gdeiassistant.core.demo;

import cn.gdeiassistant.common.pojo.document.GradeDocument;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import org.springframework.stereotype.Component;

@Component
public class DemoAcademicProvider implements AcademicProvider {

    @Override
    public String schoolId() {
        return SchoolId.DEMO;
    }

    @Override
    public boolean usesCache() {
        return false;
    }

    @Override
    public GradeDocument fetchGrades(String sessionId, int year) {
        return DemoCampusData.grades();
    }

    @Override
    public ScheduleDocument fetchStudentSchedule(String sessionId) {
        return DemoCampusData.schedule();
    }
}
