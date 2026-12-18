package io.matheusms.lastro.application;

import io.matheusms.lastro.domain.model.EntrySource;
import io.matheusms.lastro.domain.model.ImportStatus;
import io.matheusms.lastro.domain.model.Money;
import java.time.Duration;
import java.util.List;

/**
 * Business events sent through the {@link Notifier}. They carry facts only (counts, names, ids), never text meant
 * for a reader: wording belongs to the adapter. No personal data (account numbers, keys, amounts of trades).
 */
public sealed interface Notification {

    /**
     * @param records trades, distributions and corporate actions created
     * @param issues rows left out or recorded with a caveat
     */
    record ImportCompleted(
            EntrySource source, String fileName, ImportStatus status, int records, int duplicates, int issues,
            Duration elapsed) implements Notification {
    }

    /** @param reason message of the error that stopped the import */
    record ImportFailed(EntrySource source, String fileName, String reason) implements Notification {
    }

    /**
     * Market data that failed on several refreshes in a row; sent once, when the threshold is reached.
     *
     * @param failing asset codes or indicator names
     * @param consecutiveRefreshes how many refreshes in a row they failed
     */
    record MarketDataFailing(List<String> failing, int consecutiveRefreshes) implements Notification {

        public MarketDataFailing {
            failing = List.copyOf(failing);
        }
    }

    /** @param amount contribution amount the analysis is about, if any */
    record AnalysisSaved(Long analysisId, String title, Money amount, boolean linkedToSuggestion)
            implements Notification {
    }
}
