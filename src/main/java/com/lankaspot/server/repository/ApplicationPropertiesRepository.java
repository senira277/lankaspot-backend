package com.lankaspot.server.repository;

import com.lankaspot.server.model.ApplicationProperties;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApplicationPropertiesRepository extends JpaRepository<ApplicationProperties, Long> {
    ApplicationProperties findByKey(String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select property from ApplicationProperties property where property.key = :key")
    ApplicationProperties findByKeyForUpdate(@Param("key") String key);

    List<ApplicationProperties> findByKeyStartingWith(String prefix);
}
