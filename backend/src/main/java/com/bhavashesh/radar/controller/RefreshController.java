package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.RefreshRunLog;
import com.bhavashesh.radar.service.DiscoveryService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/refresh")
public class RefreshController {

    private final DiscoveryService discoveryService;

    public RefreshController(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return discoveryService.getRefreshStatus();
    }

    @PostMapping
    public RefreshRunLog refreshNow() {
        return discoveryService.triggerManualRefresh(null);
    }
}
