package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.RuleVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RuleVersionRepository extends JpaRepository<RuleVersion, Long> {

    List<RuleVersion> findByRule_IdOrderByVersionNumberDesc(Long ruleId);
}
