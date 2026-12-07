package cn.gdeiassistant.core.schedulequery.pojo.vo;

import java.util.List;

/** Class period timetable per campus. Times are HH:mm in {@link #getTimeZone()}. */
public class SectionTimesVO {

    private String version;
    private String effectiveFrom;
    private boolean reference;
    private String timeZone = "Asia/Shanghai";
    private String defaultCampus;
    private List<Campus> campuses;

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(String effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public boolean isReference() { return reference; }
    public void setReference(boolean reference) { this.reference = reference; }
    public String getTimeZone() { return timeZone; }
    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }
    public String getDefaultCampus() { return defaultCampus; }
    public void setDefaultCampus(String defaultCampus) { this.defaultCampus = defaultCampus; }
    public List<Campus> getCampuses() { return campuses; }
    public void setCampuses(List<Campus> campuses) { this.campuses = campuses; }

    public static class Campus {
        private String id;
        private String name;
        private List<Period> periods;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public List<Period> getPeriods() { return periods; }
        public void setPeriods(List<Period> periods) { this.periods = periods; }
    }

    public static class Period {
        private int number;
        private String start;
        private String end;

        public int getNumber() { return number; }
        public void setNumber(int number) { this.number = number; }
        public String getStart() { return start; }
        public void setStart(String start) { this.start = start; }
        public String getEnd() { return end; }
        public void setEnd(String end) { this.end = end; }
    }
}
