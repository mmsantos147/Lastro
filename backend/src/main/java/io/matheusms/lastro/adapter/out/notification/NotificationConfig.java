package io.matheusms.lastro.adapter.out.notification;

import io.matheusms.lastro.application.Notifier;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/** Chooses the notifier: Discord when the webhook URL is set, nothing otherwise (the app boots either way). */
@Configuration(proxyBeanMethods = false)
class NotificationConfig {

    private static final Logger log = LoggerFactory.getLogger(NotificationConfig.class);
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(5);
    /** Notifications waiting to be sent; more than this means Discord is stuck, and new ones are dropped. */
    private static final int QUEUE_CAPACITY = 100;

    @Bean
    Notifier notifier(@Value("${lastro.notifications.discord-webhook-url:}") String webhookUrl,
            @Value("${lastro.public-url}") String publicUrl, RestClient.Builder builder) {
        if (!StringUtils.hasText(webhookUrl)) {
            log.info("Discord webhook not configured: notifications are off");
            return new NoOpNotifier();
        }
        var client = builder.requestFactory(requestFactory(CONNECT_TIMEOUT, READ_TIMEOUT)).build();
        log.info("Notifications go to Discord");
        return new DiscordWebhookNotifier(client, URI.create(webhookUrl.strip()), singleSenderExecutor(),
                new DiscordMessages(publicUrl));
    }

    /** Short timeouts: a slow Discord only delays the notification thread, but it should not hold it for long. */
    static ClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return factory;
    }

    /**
     * One thread, so messages arrive in order and never burst past Discord's rate limit; a bounded queue, so a
     * stuck Discord cannot pile up memory. Daemon, so it never keeps the JVM alive.
     */
    private static ExecutorService singleSenderExecutor() {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                Thread.ofPlatform().name("discord-notifier").daemon().factory(),
                new ThreadPoolExecutor.AbortPolicy());
    }
}
