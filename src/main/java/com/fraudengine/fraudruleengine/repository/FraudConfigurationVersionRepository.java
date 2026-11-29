package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.FraudConfigurationVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FraudConfigurationVersionRepository extends JpaRepository<FraudConfigurationVersion, Long> {

    List<FraudConfigurationVersion> findByFraudConfiguration_IdOrderByVersionNumberDesc(Long configurationId);

    boolean existsByFraudConfiguration_IdAndVersionNumberAndFraudThreshold(Long configurationId, Integer versionNumber, Long fraudThreshold
    );
}