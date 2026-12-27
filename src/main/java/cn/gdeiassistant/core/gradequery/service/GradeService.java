package cn.gdeiassistant.core.gradequery.service;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.document.GradeDocument;
import cn.gdeiassistant.common.pojo.entity.Grade;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.core.grade.repository.GradeDao;
import cn.gdeiassistant.core.gradequery.pojo.GradeQueryResult;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class GradeService {

    private final UserCertificateService userCertificateService;
    private final GradeDao gradeDao;
    private final AcademicProviderRegistry providers;

    public GradeService(UserCertificateService userCertificateService, GradeDao gradeDao, AcademicProviderRegistry providers) {
        this.userCertificateService = userCertificateService;
        this.gradeDao = gradeDao;
        this.providers = providers;
    }

    /**
     * 清空用户缓存的成绩信息
     *
     * @param sessionId
     */
    public void clearGrade(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        gradeDao.removeGrade(user.getUsername());
    }

    /**
     * 强制更新当前用户的成绩缓存（清空 MongoDB 缓存并实时从教务系统拉取一次）
     * 清空 MongoDB 缓存并实时从教务系统拉取一次。
     *
     * @param sessionId
     */
    public void updateGradeCache(String sessionId) throws Exception {
        String username = LegacyCampus.academicUser(userCertificateService, sessionId,
                userCertificateService::academicEnabled).getUsername();
        if (!providers.forEligibleUser(username).usesCache()) return;
        // 清空缓存的成绩信息，下次查询时从教务系统实时获取
        gradeDao.removeGrade(username);
        // 主动触发一次实时查询，保证本次操作后前端能看到最新成绩（结果通过前端后续 fetchGrade 再拉取）
        // year 传 null，按最新学年处理
        queryGrade(sessionId, null);
    }

    /**
     * 查询成绩
     *
     * @param sessionId
     * @param year
     * @return
     * @throws Exception
     */
    public GradeQueryResult queryGrade(String sessionId, Integer year) throws Exception {
        // Missing year means the latest academic year for both cache and remote paths.
        if (year == null) year = -1;
        if (year < -1) throw new NotAvailableConditionException(Messages.get("grade.currentYearUnavailable"));
        //优先从缓存中获取
        String username = LegacyCampus.academicUser(userCertificateService, sessionId,
                userCertificateService::academicEnabled).getUsername();
        AcademicProvider provider = providers.forEligibleUser(username);
        GradeDocument gradeDocument = provider.usesCache() ? gradeDao.queryGrade(username) : null;
        if (gradeDocument == null) {
            gradeDocument = provider.fetchGrades(sessionId, year);
        }
        // 防御性空指针处理：任何一个 List 为空都降级为安全的空 List，避免 size()/get() NPE
        List<List<Grade>> gradeLists = gradeDocument.getGradeList();
        if (gradeLists == null) {
            gradeLists = new ArrayList<>();
            gradeDocument.setGradeList(gradeLists);
        }
        //若未指定查询学年，则默认查询最后学年的成绩信息
        if (year == -1) {
            year = gradeLists.size() - 1;
        }
        if (gradeLists.size() == 0) {
            return null;
        }
        if (year >= gradeLists.size()) {
            // 学年越界时返回空状态，由前端自然渲染空页面，不抛错
            GradeQueryResult emptyResult = new GradeQueryResult();
            emptyResult.setYear(year);
            emptyResult.setFirstTermGradeList(new ArrayList<>());
            emptyResult.setSecondTermGradeList(new ArrayList<>());
            emptyResult.setFirstTermGPA(0.0);
            emptyResult.setSecondTermGPA(0.0);
            emptyResult.setFirstTermIGP(0.0);
            emptyResult.setSecondTermIGP(0.0);
            return emptyResult;
        }
        List<Grade> gradeList = gradeLists.get(year);
        List<Grade> firstTermGradeList = new ArrayList<>();
        List<Grade> secondTermGradeList = new ArrayList<>();
        for (Grade grade : gradeList) {
            if (grade.getGradeTerm().equals("1")) {
                firstTermGradeList.add(grade);
            } else {
                secondTermGradeList.add(grade);
            }
        }
        List<Double> firstTermGPAList = gradeDocument.getFirstTermGPAList();
        List<Double> secondTermGPAList = gradeDocument.getSecondTermGPAList();
        List<Double> firstTermIGPList = gradeDocument.getFirstTermIGPList();
        List<Double> secondTermIGPList = gradeDocument.getSecondTermIGPList();
        if (firstTermGPAList == null) {
            firstTermGPAList = new ArrayList<>();
            gradeDocument.setFirstTermGPAList(firstTermGPAList);
        }
        if (secondTermGPAList == null) {
            secondTermGPAList = new ArrayList<>();
            gradeDocument.setSecondTermGPAList(secondTermGPAList);
        }
        if (firstTermIGPList == null) {
            firstTermIGPList = new ArrayList<>();
            gradeDocument.setFirstTermIGPList(firstTermIGPList);
        }
        if (secondTermIGPList == null) {
            secondTermIGPList = new ArrayList<>();
            gradeDocument.setSecondTermIGPList(secondTermIGPList);
        }
        if (firstTermGPAList.size() <= year || secondTermGPAList.size() <= year
                || firstTermIGPList.size() <= year || secondTermIGPList.size() <= year) {
            throw new NotAvailableConditionException(Messages.get("grade.cacheIncomplete"));
        }
        Double firstTermGPA = firstTermGPAList.get(year);
        Double secondTermGPA = secondTermGPAList.get(year);
        Double firstTermIGP = firstTermIGPList.get(year);
        Double secondTermIGP = secondTermIGPList.get(year);
        GradeQueryResult GradeQueryResult = new GradeQueryResult();
        GradeQueryResult.setFirstTermGPA(firstTermGPA);
        GradeQueryResult.setFirstTermIGP(firstTermIGP);
        GradeQueryResult.setSecondTermGPA(secondTermGPA);
        GradeQueryResult.setSecondTermIGP(secondTermIGP);
        GradeQueryResult.setFirstTermGradeList(firstTermGradeList);
        GradeQueryResult.setSecondTermGradeList(secondTermGradeList);
        GradeQueryResult.setYear(year);
        return GradeQueryResult;
    }
}
