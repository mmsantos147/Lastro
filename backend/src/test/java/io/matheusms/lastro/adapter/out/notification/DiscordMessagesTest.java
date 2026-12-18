package io.matheusms.lastro.adapter.out.notification;

import static org.assertj.core.api.Assertions.assertThat;

import io.matheusms.lastro.application.Notification;
import io.matheusms.lastro.domain.model.EntrySource;
import io.matheusms.lastro.domain.model.ImportStatus;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiscordMessagesTest {

    private final DiscordMessages messages = new DiscordMessages("https://lastro.test");

    @Test
    void shouldSummarizeAFinishedImport() {
        var text = messages.format(new Notification.ImportCompleted(EntrySource.B3_IMPORT, "movimentacao.xlsx",
                ImportStatus.COMPLETED_WITH_ISSUES, 42, 3, 1, Duration.ofMillis(2_350)));

        assertThat(text).isEqualTo("⚠️ Importação da B3 concluída com pendências: `movimentacao.xlsx` — "
                + "42 registros novos, 3 já importados, 1 com aviso (2,4 s)");
    }

    @Test
    void shouldKeepUntrustedTextFromBreakingTheFormatting() {
        var text = messages.format(new Notification.ImportFailed(EntrySource.BINANCE_CSV, "a`b.csv",
                "Unreadable **file**\nline 2"));

        assertThat(text).isEqualTo("❌ Falha na importação da Binance de `a'b.csv`: Unreadable \\*\\*file\\*\\* line 2");
    }

    @Test
    void shouldListMarketDataThatKeepsFailing() {
        var text = messages.format(new Notification.MarketDataFailing(List.of("PETR4", "CDI"), 2));

        assertThat(text).isEqualTo("⚠️ Dados de mercado falharam em 2 atualizações seguidas: PETR4, CDI");
    }

    @Test
    void shouldFitInADiscordMessage() {
        var text = messages.format(new Notification.AnalysisSaved(1L, "x".repeat(5_000), null, false));

        assertThat(text).hasSize(DiscordMessages.MAX_LENGTH).endsWith("…");
    }
}
