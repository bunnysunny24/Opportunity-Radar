package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.MonitoredSource;
import com.bhavashesh.radar.model.SourceType;
import com.bhavashesh.radar.repository.MonitoredSourceRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sources")
public class SourceController {

    private final MonitoredSourceRepository sourceRepo;

    public SourceController(MonitoredSourceRepository sourceRepo) {
        this.sourceRepo = sourceRepo;
    }

    @GetMapping
    public List<MonitoredSource> list() {
        return sourceRepo.findAllByOrderByCompanyNameAsc();
    }

    @PostMapping
    public MonitoredSource create(@RequestBody MonitoredSource source) {
        if (source.getConnectorType() == SourceType.GREENHOUSE
                && (source.getEndpointUrl() == null || source.getEndpointUrl().isBlank())
                && source.getBoardToken() != null) {
            source.setEndpointUrl("https://boards-api.greenhouse.io/v1/boards/" + source.getBoardToken().trim() + "/jobs?content=true");
        } else if (source.getConnectorType() == SourceType.LEVER
                && (source.getEndpointUrl() == null || source.getEndpointUrl().isBlank())
                && source.getBoardToken() != null) {
            source.setEndpointUrl("https://api.lever.co/v0/postings/" + source.getBoardToken().trim() + "?mode=json");
        }
        return sourceRepo.save(source);
    }

    public record ToggleRequest(boolean enabled) {}

    @PatchMapping("/{id}")
    public ResponseEntity<MonitoredSource> toggle(@PathVariable Long id, @RequestBody ToggleRequest req) {
        return sourceRepo.findById(id).map(s -> {
            s.setEnabled(req.enabled());
            return ResponseEntity.ok(sourceRepo.save(s));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!sourceRepo.existsById(id)) return ResponseEntity.notFound().build();
        sourceRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
