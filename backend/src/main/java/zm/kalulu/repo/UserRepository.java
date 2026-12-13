package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.Role;
import zm.kalulu.domain.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByPhone(String phone);
    boolean existsByPhone(String phone);
    long countByRole(Role role);
    java.util.List<User> findByRoleAndActiveTrue(Role role);
}
