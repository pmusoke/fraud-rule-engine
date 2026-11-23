package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.Rule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RuleRepository extends JpaRepository<Rule, Long> {

    List<Rule> findRulesByActive(boolean active);

}
