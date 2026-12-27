package cn.gdeiassistant.common.i18n;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Developer-facing entry point for user-visible messages.
 *
 * <p>Always pass a catalog key. {@code get} returns Simplified Chinese because
 * exceptions and legacy response builders carry text, not keys; {@link MessageCatalog} resolves
 * that text back to the key when the response is localized for the caller's language.
 */
public final class Messages {

    private Messages() {
    }

    public static String get(String key, Object... args) {
        return MessageCatalog.text(key, args);
    }

    /** For response projections without a request parameter. */
    public static String forRequest(String key) {
        String language = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                ? attrs.getRequest().getHeader("Accept-Language") : null;
        return forLanguage(key, language);
    }

    public static String forLanguage(String key, String language, Object... args) {
        return MessageCatalog.get(key, language, args);
    }
}
