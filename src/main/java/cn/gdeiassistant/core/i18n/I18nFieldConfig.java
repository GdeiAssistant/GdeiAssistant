package cn.gdeiassistant.core.i18n;

import org.springframework.util.AntPathMatcher;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The response fields that are translated, by request path; the first matching path applies.
 *
 * <p>Left out on purpose: names, nicknames, contact details, places and private messages; the
 * lists of a user's own posts; and card states, which clients compare with the Chinese wording.
 */
public class I18nFieldConfig {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final Map<String, List<String>> PATH_FIELD_MAP = new LinkedHashMap<>() {{
        // Official content
        put("/api/information/overview", List.of(
                "data.notice.title", "data.notice.content",
                "data.notices[].title", "data.notices[].content",
                "data.festival.name", "data.festival.description[]"
        ));
        put("/api/information/news/type/**", List.of("data[].title"));
        put("/api/information/news/*", List.of("data.title", "data.content"));
        put("/api/information/announcement/start/**", List.of("data[].title", "data[].content"));
        put("/api/information/announcement", List.of("data.title", "data.content"));
        put("/api/information/announcement/*", List.of("data.title", "data.content"));
        put("/api/data/yellowpage", List.of(
                "data.type[].typeName",
                "data.data[].typeName",
                "data.data[].section",
                "data.data[].campus",
                "data.data[].address"
        ));

        // Campus queries
        put("/api/schedule", List.of("data.scheduleList[].scheduleName"));
        put("/api/grade", List.of(
                "data.firstTermGradeList[].gradeName", "data.firstTermGradeList[].gradeType",
                "data.secondTermGradeList[].gradeName", "data.secondTermGradeList[].gradeType"
        ));
        put("/api/card/query", List.of("data.cardList[].merchantName", "data.cardList[].tradeName"));

        // Community posts and comments
        put("/api/marketplace/item/start/*", List.of("data[].name", "data[].description"));
        put("/api/marketplace/item/type/**", List.of("data[].name", "data[].description"));
        put("/api/marketplace/keyword/**", List.of("data[].name", "data[].description"));
        put("/api/marketplace/item/*", List.of("data.item.name", "data.item.description"));
        put("/api/lostandfound/lostitem/**", List.of("data[].name", "data[].description"));
        put("/api/lostandfound/founditem/**", List.of("data[].name", "data[].description"));
        put("/api/lostandfound/item/*", List.of("data.item.name", "data.item.description"));
        put("/api/express/start/**", List.of("data[].content"));
        put("/api/express/keyword/**", List.of("data[].content"));
        put("/api/express/*/comment", List.of("data[].comment"));
        put("/api/express/*", List.of("data.content"));
        put("/api/secret/info/start/**", List.of("data[].content"));
        put("/api/secret/*/comments", List.of("data[].comment"));
        put("/api/secret/*", List.of("data.content", "data.secretCommentList[].comment"));
        put("/api/topic/start/**", List.of("data[].topic", "data[].content"));
        put("/api/topic/keyword/**", List.of("data[].topic", "data[].content"));
        put("/api/topic/*", List.of("data.topic", "data.content"));
        put("/api/photograph/type/**", List.of("data[].title", "data[].content"));
        put("/api/photograph/*/comment", List.of("data[].comment"));
        put("/api/photograph/*", List.of("data.title", "data.content", "data.photographCommentList[].comment"));
        put("/api/delivery/order/start/**", List.of("data[].taskName", "data[].remarks"));
        put("/api/delivery/order/*", List.of("data.order.taskName", "data.order.remarks"));
        put("/api/dating/profile/area/**", List.of("data[].content"));
        put("/api/dating/profile/*", List.of("data.profile.content"));
    }};

    public static List<String> getFieldsForPath(String requestPath) {
        for (Map.Entry<String, List<String>> entry : PATH_FIELD_MAP.entrySet()) {
            if (MATCHER.match(entry.getKey(), requestPath)) {
                return entry.getValue();
            }
        }
        return List.of();
    }
}
