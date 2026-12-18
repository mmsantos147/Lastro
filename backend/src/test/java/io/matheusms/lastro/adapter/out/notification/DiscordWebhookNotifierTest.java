package io.matheusms.lastro.adapter.out.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.sun.net.httpserver.HttpServer;
import io.matheusms.lastro.application.Notification;
import io.matheusms.lastro.domain.model.Money;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class DiscordWebhookNotifierTest {

    /** Fake webhook: its path stands for the secret token, which must never reach the logs. */
    private static final URI WEBHOOK = URI.create("https://discord.test/api/webhooks/1/secret-token");
    private static final Notification ANALYSIS =
            new Notification.AnalysisSaved(10L, "Aporte de dezembro", Money.brl("1000"), true);
    private static final Executor SAME_THREAD = Runnable::run;

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void shouldPostTheMessageWithMentionsSwitchedOff() {
        server.expect(requestTo(WEBHOOK))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"content": "📝 Nova análise do Claude para aporte de R$ 1.000,00 (com sugestão vinculada): \
                        Aporte de dezembro\\nhttps://lastro.test/analises/10",
                         "allowed_mentions": {"parse": []}}
                        """, true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        notifier(SAME_THREAD).notify(ANALYSIS);

        server.verify();
    }

    @Test
    void shouldSendOffTheCallerThread() {
        var queued = new ArrayList<Runnable>();
        server.expect(requestTo(WEBHOOK)).andRespond(withSuccess());

        notifier(queued::add).notify(ANALYSIS);

        assertThat(queued).as("notify only hands the message over").hasSize(1);
        queued.forEach(Runnable::run);
        server.verify();
    }

    @Test
    void shouldSwallowErrorsFromDiscordWithoutLeakingTheWebhook(CapturedOutput output) {
        server.expect(requestTo(WEBHOOK)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatNoException().isThrownBy(() -> notifier(SAME_THREAD).notify(ANALYSIS));

        server.verify();
        assertThat(output).contains("HTTP 429").doesNotContain("secret-token");
    }

    @Test
    void shouldDropTheMessageWhenTheQueueIsFull() {
        Executor full = task -> {
            throw new RejectedExecutionException("queue full");
        };

        assertThatNoException().isThrownBy(() -> notifier(full).notify(ANALYSIS));
    }

    @Test
    void shouldGiveUpOnASlowWebhookWithoutThrowing(CapturedOutput output) throws Exception {
        var slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.createContext("/", exchange -> {
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        slow.start();
        try {
            var webhook = URI.create("http://127.0.0.1:%d/api/webhooks/1/secret-token"
                    .formatted(slow.getAddress().getPort()));
            var client = RestClient.builder()
                    .requestFactory(NotificationConfig.requestFactory(Duration.ofSeconds(1), Duration.ofMillis(200)))
                    .build();
            var notifier = new DiscordWebhookNotifier(client, webhook, SAME_THREAD,
                    new DiscordMessages("https://lastro.test"));

            long start = System.nanoTime();
            assertThatNoException().isThrownBy(() -> notifier.notify(ANALYSIS));

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
            assertThat(output).contains("Could not send a notification to Discord").doesNotContain("secret-token");
        } finally {
            slow.stop(0);
        }
    }

    @Test
    void shouldStopItsExecutorOnClose() {
        var executor = Executors.newSingleThreadExecutor();

        notifier(executor).close();

        assertThat(executor.isShutdown()).isTrue();
    }

    private DiscordWebhookNotifier notifier(Executor executor) {
        return new DiscordWebhookNotifier(builder.build(), WEBHOOK, executor, new DiscordMessages("https://lastro.test/"));
    }
}
