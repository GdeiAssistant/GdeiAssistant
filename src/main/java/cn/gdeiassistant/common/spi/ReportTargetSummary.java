package cn.gdeiassistant.common.spi;

/**
 * A report target's public summary, as exposed to the moderation queue.
 *
 * <p>Only the title/body/nickname that the owning module already publishes may be carried here.
 * {@code visible} is {@code false} when the target was deleted, taken down, hidden or no longer
 * exists, so the caller must not show {@code title}/{@code text} in that case.</p>
 */
public record ReportTargetSummary(String title, String text, boolean visible) {

    public static ReportTargetSummary of(String title, String text) {
        return new ReportTargetSummary(title, text, true);
    }

    public static ReportTargetSummary hidden(String title, String text) {
        return new ReportTargetSummary(title, text, false);
    }
}
