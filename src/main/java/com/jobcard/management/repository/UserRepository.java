package com.jobcard.management.repository;

import com.jobcard.management.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findTop2ByEmailIgnoreCase(String email);

    default Optional<User> resolveEmail(String email) {
        // Preserve distinct legacy accounts. Never choose an arbitrary case variant.
        return findByEmail(email).or(() -> {
            List<User> matches = findTop2ByEmailIgnoreCase(email);
            return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
        });
    }
}
