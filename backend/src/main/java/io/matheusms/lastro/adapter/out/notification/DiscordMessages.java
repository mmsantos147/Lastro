package io.matheusms.lastro.adapter.out.notification;

import io.matheusms.lastro.application.Notification;
import io.matheusms.lastro.application.Notification.AnalysisSaved;
import io.matheusms.lastro.application.Notification.ImportCompleted;
import io.matheusms.lastro.application.Notification.ImportFailed;
import io.matheusms.lastro.application.Notification.MarketDataFailing;
import io.matheusms.lastro.domain.model.EntrySource;
import io.matheusms.lastro.domain.model.ImportStatus;
import io.matheusms.lastro.domain.model.Money;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.Locale;

/**
 * Wording of each notification in Discord (Portuguese, the language of the user interface). File names, titles and
 * error messages come from outside (uploads, Claude), so they are cleaned of Discord formatting before going in.
 */
final class DiscordMessages {

    /** Discord rejects messages longer than this. */
    static final int MAX_LENGTH = 2000;
    private static final int MAX_REASON_LENGTH = 300;
    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final String publicUrl;

    DiscordMessages(String publicUrl) {
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    String format(Notification notification) {
        var text = switch (notification) {
            case ImportCompleted done -> importCompleted(done);
            case ImportFailed failed -> "❌ Falha na importação %s de `%s`: %s".formatted(source(failed.source()),
                    code(failed.fileName()), plain(truncate(oneLine(failed.reason()), MAX_REASON_LENGTH)));
            case MarketDataFailing failing -> "⚠️ Dados de mercado falharam em %d atualizações seguidas: %s"
                    .formatted(failing.consecutiveRefreshes(), plain(String.join(", ", failing.failing())));
            case AnalysisSaved analysis -> analysisSaved(analysis);
        };
        return truncate(text, MAX_LENGTH);
    }

    private static String importCompleted(ImportCompleted done) {
        var header = done.status() == ImportStatus.COMPLETED_WITH_ISSUES
                ? "⚠️ Importação %s concluída com pendências" : "✅ Importação %s concluída";
        return (header + ": `%s` — %d registros novos, %d já importados, %d com aviso (%s)").formatted(
                source(done.source()), code(done.fileName()), done.records(), done.duplicates(), done.issues(),
                seconds(done.elapsed()));
    }

    private String analysisSaved(AnalysisSaved analysis) {
        var amount = analysis.amount() == null ? "" : " para aporte de " + money(analysis.amount());
        var suggestion = analysis.linkedToSuggestion() ? " (com sugestão vinculada)" : "";
        return "📝 Nova análise do Claude%s%s: %s\n%s/analises/%d".formatted(amount, suggestion,
                plain(analysis.title()), publicUrl, analysis.analysisId());
    }

    private static String source(EntrySource source) {
        return switch (source) {
            case B3_IMPORT -> "da B3";
            case BINANCE_CSV, BINANCE_API -> "da Binance";
            default -> source.name();
        };
    }

    private static String seconds(Duration elapsed) {
        return String.format(PT_BR, "%.1f s", elapsed.toMillis() / 1000.0);
    }

    private static String money(Money money) {
        var format = NumberFormat.getCurrencyInstance(PT_BR);
        format.setCurrency(java.util.Currency.getInstance(money.currency().name()));
        // NumberFormat separates the symbol with a no-break space; a plain one reads the same in Discord
        return format.format(money.amount()).replace('\u00A0', ' ');
    }

    /** Untrusted text on one line, with Discord markdown escaped so it shows as typed. */
    private static String plain(String text) {
        return oneLine(text).replaceAll("([\\\\`*_~|>\\[\\]()#-])", "\\\\$1");
    }

    /** Untrusted text inside a code span: only a backtick could close it early. */
    private static String code(String text) {
        return oneLine(text).replace("`", "'");
    }

    private static String oneLine(String text) {
        if (text == null || text.isBlank()) {
            return "(sem detalhes)";
        }
        return text.replaceAll("\\s+", " ").strip();
    }

    private static String truncate(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }
}
