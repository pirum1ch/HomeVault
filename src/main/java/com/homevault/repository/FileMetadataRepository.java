package com.homevault.repository;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface FileMetadataRepository extends JpaRepository<FileMetadataEntity, String> {

    List<FileMetadataEntity> findByStatusIn(List<FileStatus> statuses);

    List<FileMetadataEntity> findByStatus(FileStatus status);

    List<FileMetadataEntity> findByOwnerUsername(String ownerUsername);

    Page<FileMetadataEntity> findAll(Pageable pageable);

    Page<FileMetadataEntity> findByOwnerUsername(String ownerUsername, Pageable pageable);

    Optional<FileMetadataEntity> findByIdAndOwnerUsername(String id, String ownerUsername);

    boolean existsById(String id);

    // Stats queries
    long countByOwnerUsername(String ownerUsername);

    @Query("SELECT COALESCE(SUM(f.size), 0) FROM FileMetadataEntity f WHERE f.ownerUsername = :username")
    long sumSizeByOwnerUsername(@Param("username") String username);

    @Query("SELECT MAX(f.createdAt) FROM FileMetadataEntity f WHERE f.ownerUsername = :username")
    Optional<LocalDateTime> findLastActivityByOwnerUsername(@Param("username") String username);
}
