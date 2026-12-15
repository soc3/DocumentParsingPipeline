package com.ey.documentparsingpipeline.persistence;

import com.ey.documentparsingpipeline.domain.DocumentEnums.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<DocumentRecord, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select document from DocumentRecord document
            where document.status = :queued
               or (document.status = :processFailed and document.nextAttemptAt <= :now)
            order by document.createdAt asc
            """)
    List<DocumentRecord> findReadyForProcessing(
            @Param("queued") Status queued,
            @Param("processFailed") Status processFailed,
            @Param("now") Instant now,
            Pageable pageable);
}
