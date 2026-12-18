package io.matheusms.lastro.adapter.out.notification;

import io.matheusms.lastro.application.Notification;
import io.matheusms.lastro.application.Notifier;

/** Used when no notification channel is configured (local development, tests): notifications are dropped. */
final class NoOpNotifier implements Notifier {

    @Override
    public void notify(Notification notification) {
        // Nothing to do: notifications are switched off
    }
}
