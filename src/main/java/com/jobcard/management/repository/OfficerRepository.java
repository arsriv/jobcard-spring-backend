package com.jobcard.management.repository;

import com.jobcard.management.model.Officer;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OfficerRepository extends MongoRepository<Officer, String> {
    java.util.List<Officer> findTop2ByEmailIdIgnoreCase(String email);
    boolean existsByEmailIdIgnoreCase(String email);
    Optional<Officer> findByEmailId(String emailId);
    Optional<Officer> findByName(String name);
    boolean existsByEmailId(String emailId);
    default Optional<Officer> resolveEmail(String email) {
        return findByEmailId(email.trim()).or(() -> {
            var matches = findTop2ByEmailIdIgnoreCase(email.trim());
            return matches.size() == 1 ? matches.stream().findFirst() : Optional.empty();
        });
    }
}
