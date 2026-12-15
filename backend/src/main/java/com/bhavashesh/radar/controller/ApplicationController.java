package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.ApplicationStatus;
import com.bhavashesh.radar.model.TrackedApplication;
import com.bhavashesh.radar.repository.TrackedApplicationRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final TrackedApplicationRepository appRepo;

    public ApplicationController(TrackedApplicationRepository appRepo) {
        this.appRepo = appRepo;
    }

    @GetMapping
    public List<TrackedApplication> list() {
        return appRepo.findAllByOrderByUpdatedAtDesc();
    }

    @PostMapping
    public TrackedApplication create(@RequestBody TrackedApplication app) {
        if (app.getAppliedAt() == null && app.getStatus() == ApplicationStatus.APPLIED) {
            app.setAppliedAt(Instant.now());
        }
        return appRepo.save(app);
    }

    public record AppUpdateRequest(ApplicationStatus status, String notes, String lastUpdateNote) {}

    @PatchMapping("/{id}")
    public ResponseEntity<TrackedApplication> update(@PathVariable Long id, @RequestBody AppUpdateRequest req) {
        return appRepo.findById(id).map(app -> {
            if (req.status() != null) app.setStatus(req.status());
            if (req.notes() != null) app.setNotes(req.notes());
            if (req.lastUpdateNote() != null) app.setLastUpdateNote(req.lastUpdateNote());
            return ResponseEntity.ok(appRepo.save(app));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!appRepo.existsById(id)) return ResponseEntity.notFound().build();
        appRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
