package com.kdei.hmsb.Controller;

import com.kdei.hmsb.model.AuditEvent;
import com.kdei.hmsb.repository.AuditEventRepository;
import com.kdei.hmsb.util.PageBounds;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/audit-events")
public class AuditController {
    private final AuditEventRepository events;
    public AuditController(AuditEventRepository events) { this.events = events; }
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditEvent> events(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return events.findAll(PageBounds.of(page, size).withSort(Sort.by("id").descending())).getContent();
    }
}
