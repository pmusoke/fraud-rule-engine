package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.FraudConfigurationDto;
import com.fraudengine.fraudruleengine.dto.FraudConfigurationVersionDto;
import com.fraudengine.fraudruleengine.models.FraudConfiguration;
import com.fraudengine.fraudruleengine.models.FraudConfigurationVersion;

public class FraudConfigurationMapper {

    public static FraudConfigurationDto mapToFraudConfigurationDto(FraudConfiguration fraudConfiguration) {

        FraudConfigurationDto dto = new FraudConfigurationDto();

        dto.setFraudThreshold(fraudConfiguration.getFraudThreshold());
        dto.setVersionNumber(fraudConfiguration.getVersionNumber());
        dto.setUpdatedAt(fraudConfiguration.getUpdatedAt());
        dto.setUpdatedBySubject(fraudConfiguration.getUpdatedBySubject());
        dto.setUpdatedByUsername(fraudConfiguration.getUpdatedByUsername());

        return dto;
    }

    public static FraudConfigurationVersionDto mapToFraudConfigurationVersionDto(FraudConfigurationVersion fraudConfigurationVersion) {

        FraudConfigurationVersionDto dto = new FraudConfigurationVersionDto();

        dto.setVersionNumber(fraudConfigurationVersion.getVersionNumber());
        dto.setFraudThreshold(fraudConfigurationVersion.getFraudThreshold());
        dto.setChangedAt(fraudConfigurationVersion.getChangedAt());
        dto.setChangedBySubject(fraudConfigurationVersion.getChangedBySubject());
        dto.setChangedByUsername(fraudConfigurationVersion.getChangedByUsername());
        dto.setChangeReason(fraudConfigurationVersion.getChangeReason());

        return dto;
    }
}
