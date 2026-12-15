package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.DynamicListDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrat interne d'AssignmentService.dashboard et dashboardEntries côté Angular. Le tableau courant
 * inclut une première fenêtre de chaque file ; les pages suivantes passent par la collection entries.
 */
@RestController
@RequestMapping("/api/v1/dashboards")
class DashboardController {
    private final DashboardService service;

    DashboardController(DashboardService service) { this.service = service; }

    @GetMapping("/current")
    public DashboardDto read() { return service.read(); }

    @GetMapping("/current/entries")
    public DynamicListDto<DashboardEntryDto> list(@RequestParam String kind,
            @RequestParam(defaultValue = "0") int start, @RequestParam(defaultValue = "5") int limit) {
        return service.list(kind, start, limit);
    }
}
