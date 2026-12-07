package zm.kalulu.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.Role;
import zm.kalulu.domain.User;
import zm.kalulu.repo.UserRepository;
import zm.kalulu.security.JwtService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public Views.AuthResponse register(Requests.Register r) {
        if (r.role() == Role.ADMIN) {
            throw ApiException.forbidden("Admin accounts can only be created by Kalulu staff");
        }
        String phone = normalisePhone(r.phone());
        if (users.existsByPhone(phone)) {
            throw ApiException.conflict("An account with this phone number already exists");
        }
        User u = new User();
        u.setFullName(r.fullName().trim());
        u.setPhone(phone);
        u.setEmail(r.email());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(r.role());
        u.setCity(r.city());
        users.save(u);
        return new Views.AuthResponse(jwt.createToken(u), Views.UserView.of(u));
    }

    public Views.AuthResponse login(Requests.Login r) {
        User u = users.findByPhone(normalisePhone(r.phone()))
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,
                        "Wrong phone number or password"));
        if (!u.isActive()) throw ApiException.forbidden("This account has been suspended");
        return new Views.AuthResponse(jwt.createToken(u), Views.UserView.of(u));
    }

    /** 0971234567, 260971234567 and +260971234567 are all stored as 0971234567. */
    public static String normalisePhone(String phone) {
        String p = phone.replaceAll("[^0-9]", "");
        if (p.startsWith("260") && p.length() == 12) p = "0" + p.substring(3);
        if (p.length() == 9) p = "0" + p;
        return p;
    }
}
