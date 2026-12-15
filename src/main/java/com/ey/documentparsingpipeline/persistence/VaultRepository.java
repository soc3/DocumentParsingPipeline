package com.ey.documentparsingpipeline.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VaultRepository extends JpaRepository<VaultEntry, Long> {
    List<VaultEntry> findByDocumentId(UUID documentId);

    Optional<VaultEntry> findByDocumentIdAndToken(UUID documentId, String token);

    void deleteByDocumentId(UUID documentId);
}
