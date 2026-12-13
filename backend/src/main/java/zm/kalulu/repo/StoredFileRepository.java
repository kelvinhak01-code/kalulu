package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.StoredFile;
import zm.kalulu.domain.User;

import java.time.Instant;
import java.util.Optional;

public interface StoredFileRepository extends JpaRepository<StoredFile, Long> {
    Optional<StoredFile> findByFileKey(String fileKey);
    long countByOwnerAndCreatedAtAfter(User owner, Instant after);
}
