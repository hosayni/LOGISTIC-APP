package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.service.DunningScheduler;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing/dunning")
public class DunningController {
    private final DunningScheduler dunning;
    public DunningController(DunningScheduler dunning) { this.dunning=dunning; }
    @GetMapping("/overdue") public Map<String, List<DunningScheduler.OverdueInvoice>> overdue() { return dunning.overdueByAging(); }
}
