package com.shopsphere.common.outbox;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/outbox")
@PreAuthorize("hasRole('ADMIN')")
public class OutboxAdminController {
    private final OutboxAdminService outboxAdminService;

    public OutboxAdminController(OutboxAdminService outboxAdminService) {
        this.outboxAdminService = outboxAdminService;
    }

    @GetMapping("/dead")
    public List<OutboxAdminService.DeadLetterSummary> deadLetters() {
        return outboxAdminService.deadLetters();
    }

    @PostMapping("/{id}/replay")
    public void replay(@PathVariable String id) {
        outboxAdminService.replay(id);
    }
}
