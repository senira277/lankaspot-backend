package com.lankaspot.server.repository;

import com.lankaspot.server.model.AdvertisementMetadata;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AdvertisementMetadataRepository extends JpaRepository<AdvertisementMetadata, Long> {
    List<AdvertisementMetadata> findByAdvertisementRefIn(Collection<UUID> advertisementRefs);
}

