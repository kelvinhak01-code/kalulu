package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.domain.User;
import zm.kalulu.service.PushService;
import zm.kalulu.web.dto.Requests;

import java.util.Map;

/** The app sends its push token after login, and removes it on logout. */
@RestController
@RequestMapping("/api/devices")
public class DeviceController {
    private final PushService push;

    public DeviceController(PushService push) {
        this.push = push;
    }

    @PostMapping
    public Map<String, Object> register(@AuthenticationPrincipal User user, @Valid @RequestBody Requests.Device d) {
        push.register(user, d.token(), d.platform());
        return Map.of("ok", true, "pushEnabled", push.enabled());
    }

    @PostMapping("/remove")
    public Map<String, Boolean> remove(@Valid @RequestBody Requests.Device d) {
        push.unregister(d.token());
        return Map.of("ok", true);
    }
}
