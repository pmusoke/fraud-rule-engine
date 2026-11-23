package com.fraudengine.fraudruleengine.controller;

import com.fraudengine.fraudruleengine.service.DltReprocessingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dlt")
public class DltReprocessingController {

    private final DltReprocessingService dltReprocessingService;

    public DltReprocessingController(DltReprocessingService dltReprocessingService) {
        this.dltReprocessingService = dltReprocessingService;
    }

    @PostMapping("/reprocess")
    public ResponseEntity<String> reprocess(@RequestParam int partition, @RequestParam long offset) {

        dltReprocessingService.reprocess(partition, offset);

        return ResponseEntity.ok("DLT record inspected");
    }

}
