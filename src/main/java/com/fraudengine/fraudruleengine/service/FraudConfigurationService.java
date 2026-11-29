package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.dto.FraudConfigurationDto;
import com.fraudengine.fraudruleengine.dto.FraudConfigurationVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;

import java.util.List;

public interface FraudConfigurationService {

    void initializeConfiguration();

    long getCurrentThreshold();

    FraudConfigurationDto getConfiguration();

    FraudConfigurationDto updateConfiguration(
            UpdateFraudConfigurationDto updateDto
    );

    List<FraudConfigurationVersionDto> getConfigurationHistory();
}