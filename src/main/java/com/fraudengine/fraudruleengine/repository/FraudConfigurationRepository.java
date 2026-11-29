package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.FraudConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;

public interface FraudConfigurationRepository
        extends JpaRepository<FraudConfiguration, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO fraud_configuration (
                id,
                fraud_threshold,
                version_number,
                lock_version,
                updated_at,
                updated_by_subject,
                updated_by_username
            )
            VALUES (
                :configurationId,
                :fraudThreshold,
                1,
                0,
                :updatedAt,
                'SYSTEM',
                'SYSTEM'
            )
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int insertInitialConfiguration(@Param("configurationId") Long configurationId, @Param("fraudThreshold") Long fraudThreshold, @Param("updatedAt") OffsetDateTime updatedAt);
}
