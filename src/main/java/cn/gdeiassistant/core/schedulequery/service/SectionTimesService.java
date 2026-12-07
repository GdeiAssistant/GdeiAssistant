package cn.gdeiassistant.core.schedulequery.service;

import cn.gdeiassistant.core.schedulequery.pojo.vo.SectionTimesVO;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Loads and validates section-times.xml at startup; invalid configuration fails fast. */
@Service
public class SectionTimesService {

    static final String RESOURCE = "section-times.xml";

    private final SectionTimesVO sectionTimes;

    public SectionTimesService() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            this.sectionTimes = parse(in);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(RESOURCE + " cannot be loaded: " + e.getMessage(), e);
        }
    }

    public SectionTimesVO getSectionTimes() {
        return sectionTimes;
    }

    static SectionTimesVO parse(InputStream in) throws Exception {
        Element root = new SAXReader().read(in).getRootElement();
        SectionTimesVO vo = new SectionTimesVO();
        vo.setVersion(required(root, "version", "SectionTimes"));
        String effectiveFrom = required(root, "effectiveFrom", "SectionTimes");
        try {
            LocalDate.parse(effectiveFrom);
        } catch (DateTimeParseException e) {
            throw invalid("SectionTimes effectiveFrom must be yyyy-MM-dd: " + effectiveFrom);
        }
        vo.setEffectiveFrom(effectiveFrom);
        String reference = required(root, "reference", "SectionTimes");
        if (!reference.equals("true") && !reference.equals("false")) {
            throw invalid("SectionTimes reference must be true or false: " + reference);
        }
        vo.setReference(Boolean.parseBoolean(reference));
        vo.setDefaultCampus(required(root, "defaultCampus", "SectionTimes"));

        List<SectionTimesVO.Campus> campuses = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Element campusElement : root.elements("Campus")) {
            SectionTimesVO.Campus campus = new SectionTimesVO.Campus();
            campus.setId(required(campusElement, "id", "Campus"));
            campus.setName(required(campusElement, "name", "Campus " + campus.getId()));
            if (!ids.add(campus.getId())) {
                throw invalid("Duplicate campus id: " + campus.getId());
            }
            campus.setPeriods(parsePeriods(campusElement, campus.getId()));
            campuses.add(campus);
        }
        if (campuses.isEmpty()) {
            throw invalid("At least one Campus is required");
        }
        if (!ids.contains(vo.getDefaultCampus())) {
            throw invalid("defaultCampus does not match any Campus id: " + vo.getDefaultCampus());
        }
        vo.setCampuses(campuses);
        return vo;
    }

    private static List<SectionTimesVO.Period> parsePeriods(Element campusElement, String campusId) {
        List<SectionTimesVO.Period> periods = new ArrayList<>();
        int previousNumber = 0;
        LocalTime previousEnd = null;
        for (Element periodElement : campusElement.elements("Period")) {
            String where = "Campus " + campusId + " Period";
            int number;
            try {
                number = Integer.parseInt(required(periodElement, "number", where));
            } catch (NumberFormatException e) {
                throw invalid(where + " number must be an integer: " + periodElement.attributeValue("number"));
            }
            where = "Campus " + campusId + " period " + number;
            LocalTime start = time(periodElement, "start", where);
            LocalTime end = time(periodElement, "end", where);
            if (number <= previousNumber) {
                throw invalid(where + " must come after period " + previousNumber + " (numbers strictly increasing)");
            }
            if (!start.isBefore(end)) {
                throw invalid(where + " start must be before end");
            }
            if (previousEnd != null && start.isBefore(previousEnd)) {
                throw invalid(where + " overlaps the previous period");
            }
            SectionTimesVO.Period period = new SectionTimesVO.Period();
            period.setNumber(number);
            period.setStart(start.toString());
            period.setEnd(end.toString());
            periods.add(period);
            previousNumber = number;
            previousEnd = end;
        }
        if (periods.isEmpty()) {
            throw invalid("Campus " + campusId + " has no Period");
        }
        return periods;
    }

    private static LocalTime time(Element element, String attribute, String where) {
        String value = required(element, attribute, where);
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid(where + " " + attribute + " must be HH:mm: " + value);
        }
    }

    private static String required(Element element, String attribute, String where) {
        String value = element.attributeValue(attribute);
        if (value == null || value.isBlank()) {
            throw invalid(where + " is missing attribute " + attribute);
        }
        return value.trim();
    }

    private static IllegalStateException invalid(String message) {
        return new IllegalStateException(RESOURCE + " is invalid: " + message);
    }
}
