package io.matheusms.lastro.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;

import io.matheusms.lastro.domain.model.Asset;
import io.matheusms.lastro.domain.model.AssetClass;
import io.matheusms.lastro.domain.model.Currency;
import io.matheusms.lastro.domain.port.AssetRepository;
import io.matheusms.lastro.domain.port.EconomicIndicatorRepository;
import io.matheusms.lastro.domain.port.QuoteProvider;
import io.matheusms.lastro.domain.port.QuoteRepository;
import io.matheusms.lastro.domain.port.TradeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Repeated market data failures reach the owner through the {@link Notifier}. */
@ExtendWith(MockitoExtension.class)
class MarketDataServiceAlertTest {

    private static final Asset PETR4 = new Asset(5L, "PETR4", "Petrobras", AssetClass.STOCK, null, Currency.BRL, true);

    @Mock
    private AssetRepository assets;
    @Mock
    private TradeRepository trades;
    @Mock
    private QuoteRepository quotes;
    @Mock
    private EconomicIndicatorRepository indicators;
    @Mock
    private QuoteProvider brapi;
    @Mock
    private FixedIncomeService fixedIncome;

    private final RecordingNotifier notifier = new RecordingNotifier();
    private MarketDataService service;

    @BeforeEach
    void setUp() {
        service = new MarketDataService(assets, trades, quotes, indicators, List.of(brapi), List.of(), fixedIncome,
                notifier, Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC));
        given(assets.findAll()).willReturn(List.of(PETR4));
        given(brapi.supports(PETR4)).willReturn(true);
    }

    @Test
    void shouldNotifyOnceWhenAQuoteKeepsFailing() {
        brapiIsDown();

        service.refresh();
        assertThat(notifier.sent()).as("a single failure is not worth a message").isEmpty();
        service.refresh();
        service.refresh();

        assertThat(notifier.sent()).containsExactly(
                new Notification.MarketDataFailing(List.of("PETR4"), MarketDataService.FAILURE_ALERT_THRESHOLD));
    }

    @Test
    void shouldStartCountingAgainAfterASuccessfulRefresh() {
        brapiIsDown();
        service.refresh();
        willReturn(List.of()).given(brapi).dailyCloses(any(), any(), any());
        service.refresh();
        brapiIsDown();

        service.refresh();

        assertThat(notifier.sent()).isEmpty();
    }

    private void brapiIsDown() {
        willThrow(new IllegalStateException("brapi is down")).given(brapi).dailyCloses(any(), any(), any());
    }
}
