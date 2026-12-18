package io.matheusms.lastro.application;

import java.util.ArrayList;
import java.util.List;

/** Fake {@link Notifier} for use case tests: keeps what was sent, in order. */
class RecordingNotifier implements Notifier {

    private final List<Notification> sent = new ArrayList<>();

    @Override
    public void notify(Notification notification) {
        sent.add(notification);
    }

    List<Notification> sent() {
        return List.copyOf(sent);
    }
}
