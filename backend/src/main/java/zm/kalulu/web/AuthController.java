package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.domain.User;
import zm.kalulu.service.AuthService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/register")
    public Views.AuthResponse register(@Valid @RequestBody Requests.Register r) {
        return auth.register(r);
    }

    @PostMapping("/auth/login")
    public Views.AuthResponse login(@Valid @RequestBody Requests.Login r) {
        return auth.login(r);
    }

    @GetMapping("/me")
    public Views.UserView me(@AuthenticationPrincipal User user) {
        return Views.UserView.of(user);
    }
}
