package com.bhavashesh.radar.service;

import com.bhavashesh.radar.model.PushSubscription;
import com.bhavashesh.radar.model.RadarSettings;
import com.bhavashesh.radar.repository.PushSubscriptionRepository;
import com.bhavashesh.radar.repository.RadarSettingsRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Utils;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class WebPushService {

    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);

    private final PushSubscriptionRepository subRepo;
    private final RadarSettingsRepository settingsRepo;
    private final ObjectMapper objectMapper;

    @Value("${radar.vapid.public-key:}")
    private String envPublicKey;

    @Value("${radar.vapid.private-key:}")
    private String envPrivateKey;

    private volatile PushService pushService;
    private volatile String activePublicKey = "";

    public WebPushService(
            PushSubscriptionRepository subRepo,
            RadarSettingsRepository settingsRepo,
            ObjectMapper objectMapper) {
        this.subRepo = subRepo;
        this.settingsRepo = settingsRepo;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void init() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        ensureVapidKeys();
    }

    public synchronized String getPublicKey() {
        if (activePublicKey.isBlank()) {
            ensureVapidKeys();
        }
        return activePublicKey;
    }

    private void ensureVapidKeys() {
        try {
            String pub = envPublicKey != null ? envPublicKey.trim() : "";
            String priv = envPrivateKey != null ? envPrivateKey.trim() : "";

            RadarSettings settings = settingsRepo.findById(1L).orElse(null);
            if ((pub.isBlank() || priv.isBlank()) && settings != null
                    && settings.getVapidPublicKey() != null && !settings.getVapidPublicKey().isBlank()
                    && settings.getVapidPrivateKey() != null && !settings.getVapidPrivateKey().isBlank()) {
                pub = settings.getVapidPublicKey();
                priv = settings.getVapidPrivateKey();
            }

            if (pub.isBlank() || priv.isBlank()) {
                ECNamedCurveParameterSpec spec = ECNamedCurveTable.getParameterSpec("prime256v1");
                KeyPairGenerator kpg = KeyPairGenerator.getInstance("ECDSA", BouncyCastleProvider.PROVIDER_NAME);
                kpg.initialize(spec);
                KeyPair kp = kpg.generateKeyPair();
                byte[] pubBytes = Utils.encode((ECPublicKey) kp.getPublic());
                byte[] privBytes = Utils.encode((ECPrivateKey) kp.getPrivate());
                pub = Base64.getUrlEncoder().withoutPadding().encodeToString(pubBytes);
                priv = Base64.getUrlEncoder().withoutPadding().encodeToString(privBytes);

                if (settings == null) {
                    settings = new RadarSettings();
                    settings.setId(1L);
                }
                settings.setVapidPublicKey(pub);
                settings.setVapidPrivateKey(priv);
                settingsRepo.save(settings);
            }

            this.activePublicKey = pub;
            this.pushService = new PushService(pub, priv, "mailto:alerts@opportunity-radar.local");
        } catch (Exception ex) {
            log.warn("Could not initialize VAPID Web Push keys: {}", ex.getMessage());
        }
    }

    public int sendToAllSubscribers(String title, String body, String applyUrl) {
        if (pushService == null) {
            ensureVapidKeys();
        }
        if (pushService == null) return 0;

        List<PushSubscription> subs = subRepo.findAll();
        if (subs.isEmpty()) return 0;

        int sentCount = 0;
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "title", title,
                    "body", body == null ? "" : body,
                    "url", applyUrl == null || applyUrl.isBlank() ? "/" : applyUrl
            ));

            for (PushSubscription sub : subs) {
                try {
                    Notification notif = new Notification(sub.getEndpoint(), sub.getP256dh(), sub.getAuth(), payload);
                    HttpResponse resp = pushService.send(notif);
                    int code = resp.getStatusLine().getStatusCode();
                    if (code == 404 || code == 410) {
                        subRepo.delete(sub);
                    } else if (code >= 200 && code < 300) {
                        sentCount++;
                    } else {
                        log.debug("Web Push status {} for endpoint {}", code, sub.getEndpoint());
                    }
                } catch (Exception ex) {
                    log.debug("Web Push send failed for {}: {}", sub.getEndpoint(), ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.warn("Web Push serialization failed: {}", ex.getMessage());
        }
        return sentCount;
    }
}
