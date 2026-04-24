package com.homevault.repository;

import com.homevault.entity.NasConnectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface NasConnectionRepository extends JpaRepository<NasConnectionEntity, String> {

    Optional<NasConnectionEntity> findByActiveTrue();

    boolean existsByName(String name);

    @Modifying
    @Query("UPDATE NasConnectionEntity c SET c.active = false WHERE c.id <> :id")
    void deactivateAllExcept(@Param("id") String id);
}
