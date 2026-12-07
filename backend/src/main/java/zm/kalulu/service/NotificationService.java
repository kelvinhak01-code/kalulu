package zm.kalulu.service;

import org.springframework.stereotype.Service;
import zm.kalulu.domain.Notification;
import zm.kalulu.domain.User;
import zm.kalulu.repo.NotificationRepository;

/**
 * In-app notifications (the app checks for new ones every few seconds).
 * Next step: also send phone push notifications with Firebase Cloud Messaging.
 */
@Service
public class NotificationService {
    private final NotificationRepository repo;

    public NotificationService(NotificationRepository repo) {
        this.repo = repo;
    }

    public void send(User user, String title, String body, Long orderId) {
        if (user == null) return;
        Notification n = new Notification();
        n.setUser(user);
        n.setTitle(title);
        n.setBody(body);
        n.setOrderId(orderId);
        repo.save(n);
    }
}
