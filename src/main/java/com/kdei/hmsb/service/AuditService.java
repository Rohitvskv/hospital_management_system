package com.kdei.hmsb.service;

import com.kdei.hmsb.model.AuditEvent;
import com.kdei.hmsb.repository.AuditEventRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;

@Service
public class AuditService {
    private final AuditEventRepository events;
    private final Clock clock;
    public AuditService(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }
    @Transactional
    public void record(String action, String type, Long id) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String actor = authentication != null && authentication.isAuthenticated()
                ? authentication.getName() : "system";
        events.save(new AuditEvent(clock.instant(), actor, action, type, id));
    }
}
