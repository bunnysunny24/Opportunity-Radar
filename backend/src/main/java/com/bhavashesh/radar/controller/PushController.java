package com.bhavashesh.radar.controller;

import com.bhavashesh.radar.model.PushSubscription;
import com.bhavashesh.radar.repository.PushSubscriptionRepository;
import com.bhavashesh.radar.service.WebPushService;
import jakarta.transaction.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/push")
public class PushController {

    private final WebPushService webPushService;
    private final PushSubscriptionRepository subRepo;

    public PushController(WebPushService webPushService, PushSubscriptionRepository subRepo) {
        this.webPushService = webPushService;
        this.subRepo = subRepo;
    }

    @GetMapping("/public-key")
    public Map<String, Object> publicKey() {
        return Map.of(
                "publicKey", webPushService.getPublicKey(),
                "subscriberCount", subRepo.count()
        );
    }

    public record SubscribeRequest(String endpoint, Keys keys) {
        public record Keys(String p256dh, String auth) {}
    }

    @PostMapping("/subscribe")
    public Map<String, Object> subscribe(
            @RequestBody SubscribeRequest req,
            @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        if (req.endpoint() == null || req.endpoint().isBlank() || req.keys() == null
                || req.keys().p256dh() == null || req.keys().auth() == null) {
            return Map.of("subscribed", false, "error", "Invalid push subscription payload");
        }
        PushSubscription sub = subRepo.findByEndpoint(req.endpoint()).orElseGet(PushSubscription::new);
        sub.setEndpoint(req.endpoint().trim());
        sub.setP256dh(req.keys().p256dh().trim());
        sub.setAuth(req.keys().auth().trim());
        sub.setUserAgent(userAgent != null && userAgent.length() > 280 ? userAgent.substring(0, 280) : userAgent);
        subRepo.save(sub);
        return Map.of("subscribed", true, "subscriberCount", subRepo.count());
    }

    public record UnsubscribeRequest(String endpoint) {}

    @PostMapping("/unsubscribe")
    @Transactional
    public Map<String, Object> unsubscribe(@RequestBody UnsubscribeRequest req) {
        if (req.endpoint() != null && !req.endpoint().isBlank()) {
            subRepo.deleteByEndpoint(req.endpoint().trim());
        }
        return Map.of("unsubscribed", true, "subscriberCount", subRepo.count());
    }

    @PostMapping("/test")
    public Map<String, Object> testPush() {
        int sent = webPushService.sendToAllSubscribers(
                "Opportunity Radar App Alerts Active",
                "Real-time India Internships & 2027 Passouts will pop up directly from this app.",
                "/"
        );
        return Map.of("sentCount", sent, "subscriberCount", subRepo.count());
    }
}
