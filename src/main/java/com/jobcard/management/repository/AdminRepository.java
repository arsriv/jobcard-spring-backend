package com.jobcard.management.repository;

import com.jobcard.management.model.Admin;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AdminRepository extends MongoRepository<Admin, String> {
    java.util.List<Admin> findTop2ByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<Admin> findByEmail(String email);
    boolean existsByEmail(String email);
    default Optional<Admin> resolveEmail(String email) {
        return findByEmail(email.trim()).or(() -> {
            var matches = findTop2ByEmailIgnoreCase(email.trim());
            return matches.size() == 1 ? matches.stream().findFirst() : Optional.empty();
        });
    }
}
