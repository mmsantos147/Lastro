package io.matheusms.lastro.adapter.out.notification;

import io.matheusms.lastro.application.Notification;
import io.matheusms.lastro.application.Notifier;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Posts notifications to a Discord channel through an incoming webhook ({@code POST <webhook> {"content": ...}}).
 * <p>
 * Best effort, as the {@link Notifier} contract asks: the message is sent on {@code executor}, so the use case
 * does not wait for Discord; the HTTP client has short timeouts; and every failure (Discord down, rate limited,
 * queue full) is logged and dropped. Logs never include the webhook URL: its path is the secret.
 */
final class DiscordWebhookNotifier implements Notifier, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DiscordWebhookNotifier.class);
    /** Mentions in the text (e.g. {@code @everyone} in a title written by Claude) never ping anyone. */
    private static final Map<String, List<String>> NO_MENTIONS = Map.of("parse", List.of());

    private final RestClient client;
    private final URI webhook;
    private final Executor executor;
    private final DiscordMessages messages;

    DiscordWebhookNotifier(RestClient client, URI webhook, Executor executor, DiscordMessages messages) {
        this.client = client;
        this.webhook = webhook;
        this.executor = executor;
        this.messages = messages;
    }

    @Override
    public void notify(Notification notification) {
        try {
            var content = messages.format(notification);
            executor.execute(() -> send(content));
        } catch (RuntimeException exception) {
            // e.g. RejectedExecutionException when the queue is full
            log.warn("Discord notification {} dropped: {}", notification.getClass().getSimpleName(),
                    exception.getClass().getSimpleName());
        }
    }

    private void send(String content) {
        try {
            client.post()
                    .uri(webhook)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("content", content, "allowed_mentions", NO_MENTIONS))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            log.warn("Discord rejected a notification: HTTP {}", exception.getStatusCode().value());
        } catch (RuntimeException exception) {
            // Not the exception message: RestClient puts the request URL (the secret) in it
            log.warn("Could not send a notification to Discord: {}", exception.getClass().getSimpleName());
        }
    }

    /** Lets the queued notifications go out on shutdown; Spring calls it when the context closes. */
    @Override
    public void close() {
        if (executor instanceof ExecutorService service) {
            service.shutdown();
        }
    }
}
