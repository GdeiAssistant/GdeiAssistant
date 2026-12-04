package cn.gdeiassistant.common.spi;

import java.util.Collection;
import java.util.Map;

/**
 * Supplies public summaries for the targets of one report module.
 *
 * <p>The implementation lives in the module that owns the target table, so visibility and
 * deletion rules stay with that module instead of being duplicated by the admin queue. The
 * report {@code module} value (for example {@code marketplace}) is the key used by the admin
 * queue to select a provider.</p>
 */
public interface ReportTargetSummaryProvider {

    /** The report {@code module} value this provider owns. */
    String module();

    /**
     * Batch-load summaries for the given report target ids.
     *
     * <p>The returned map is keyed by the supplied target id. An id that is invalid, missing,
     * deleted or not visible may be omitted; callers treat both an omitted id and a summary with
     * {@link ReportTargetSummary#visible()} equal to {@code false} as "target gone".</p>
     */
    Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds);
}
