package com.fraudengine.fraudruleengine.service;

import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.stereotype.Service;

@Service
public interface DltReprocessingService {

    void reprocess(int partition, long offset);



}
