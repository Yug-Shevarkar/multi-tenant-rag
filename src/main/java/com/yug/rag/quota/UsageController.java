package com.yug.rag.quota;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UsageController {

    private final QuotaService quota;

    public UsageController(QuotaService quota) {
        this.quota = quota;
    }

    @GetMapping("/api/usage")
    public QuotaService.Usage usage() {
        return quota.today();
    }
}