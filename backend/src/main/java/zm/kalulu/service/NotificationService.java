package zm.kalulu.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import zm.kalulu.domain.Notification;
import zm.kalulu.domain.User;
import zm.kalulu.repo.NotificationRepository;

/**
 * Notifications: saved for the in-app list, and sent to the user's phones as a push
 * (Firebase Cloud Messaging, see PushService) once the change is saved.
 */
@Service
public class NotificationService {
    private final NotificationRepository repo;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    public void send(User user, String title, String body, Long orderId) {
        if (user == null) return;
        Notification n = new Notification();
        n.setUser(user);
        n.setTitle(title);
        n.setBody(body);
        n.setOrderId(orderId);
        repo.save(n);
        events.publishEvent(new PushService.PushRequested(user.getId(), title, body, orderId));
    }
}
