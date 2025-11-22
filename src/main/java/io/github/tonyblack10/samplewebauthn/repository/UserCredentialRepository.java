package io.github.tonyblack10.samplewebauthn.repository;

import io.github.tonyblack10.samplewebauthn.entity.UserCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserCredentialRepository extends JpaRepository<UserCredential, Long> {

    Optional<UserCredential> findByCredentialId(String credentialId);

    List<UserCredential> findByUsername(String username);

    boolean existsByCredentialId(String credentialId);
}

