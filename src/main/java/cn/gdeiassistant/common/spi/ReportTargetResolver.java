package cn.gdeiassistant.common.spi;

/**
 * Turns the id a client reports into the id under which the target is stored.
 *
 * <p>Only modules whose clients know a public id need one; everywhere else both ids are the same.</p>
 */
public interface ReportTargetResolver {

    /** The report {@code module} value this resolver owns. */
    String module();

    /** The stored target id, or {@code null} when the reported target does not exist. */
    String storedTargetId(String reportedId);
}
