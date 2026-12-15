package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.NotificationEvent;
import com.bhavashesh.radar.repository.NotificationEventRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationEventRepository notificationRepo;

    public NotificationController(NotificationEventRepository notificationRepo) {
        this.notificationRepo = notificationRepo;
    }

    @GetMapping
    public Map<String, Object> list() {
        List<NotificationEvent> items = notificationRepo.findTop100ByOrderByCreatedAtDesc();
        long unread = notificationRepo.countByReadFlagFalse();
        return Map.of("items", items, "unreadCount", unread);
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationEvent> markRead(@PathVariable Long id) {
        return notificationRepo.findById(id).map(n -> {
            n.setReadFlag(true);
            return ResponseEntity.ok(notificationRepo.save(n));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/read-all")
    public Map<String, Object> markAllRead() {
        List<NotificationEvent> unread = notificationRepo.findByReadFlagFalse();
        unread.forEach(n -> n.setReadFlag(true));
        notificationRepo.saveAll(unread);
        return Map.of("markedRead", unread.size());
    }
}
