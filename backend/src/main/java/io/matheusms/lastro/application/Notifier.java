package io.matheusms.lastro.application;

/**
 * Outbound port: tells the owner that something worth knowing happened (an import finished or failed, market data
 * keeps failing, Claude saved an analysis). Use cases describe <em>what</em> happened with a {@link Notification};
 * the adapter decides how it reads and where it goes.
 * <p>
 * Contract: notifying is best effort. Implementations must return quickly and never throw, so a notification channel
 * that is down cannot fail the use case that triggered it.
 */
public interface Notifier {

    void notify(Notification notification);
}
