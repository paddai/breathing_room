package com.breathingroom.backend.service;

import com.breathingroom.backend.model.SecurityEvent;
import com.breathingroom.backend.repository.SecurityEventRepository;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Writes the security log. Each line is saved in its own transaction, so it is kept even when the request that caused it fails,
 * and a problem writing the log can never break sign-in. Callers must NEVER pass passwords, codes, tokens or keys.
 */
@Service
public class SecurityEventService {

    private static final Logger log = LoggerFactory.getLogger(SecurityEventService.class);

    private final SecurityEventRepository repo;
    private final TransactionTemplate tx;
    private final int retentionDays;

    public SecurityEventService(SecurityEventRepository repo, PlatformTransactionManager transactionManager,
                                @Value("${app.security.event-retention-days:90}") int retentionDays) {
        this.repo = repo;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.retentionDays = retentionDays;
    }

    public void record(String type, Long userId, String email, String ip, String detail) {
        try {
            SecurityEvent e = new SecurityEvent();
            e.setType(type);
            e.setUserId(userId);
            e.setEmail(clean(email, 254));
            e.setIp(clean(ip, 64));
            e.setDetail(clean(detail, 200));
            tx.executeWithoutResult(status -> repo.save(e));
        } catch (RuntimeException ex) {
            log.warn("Could not store a security event ({}): {}", type, ex.getClass().getSimpleName());
        }
    }

    /** One line only, no control characters (so nobody can forge extra log lines), and a length limit. */
    static String clean(String s, int max) {
        if (s == null) return null;
        String one = s.replaceAll("[\\r\\n\\t\\p{Cntrl}]", " ").trim();
        return one.length() <= max ? one : one.substring(0, max);
    }

    /** Old lines are deleted so the log (which holds addresses) does not grow forever. */
    @Scheduled(initialDelay = 60_000L, fixedDelay = 6 * 3_600_000L)
    public void purgeOld() {
        try {
            LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(7, retentionDays));
            Long removed = tx.execute(status -> repo.deleteByCreatedAtBefore(cutoff));
            if (removed != null && removed > 0) log.info("Removed {} security log lines older than {} days", removed, retentionDays);
        } catch (RuntimeException ex) {
            log.warn("Security log cleanup failed: {}", ex.getClass().getSimpleName());
        }
    }
}
