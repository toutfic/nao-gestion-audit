package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.DynamicListDto;

/** Le périmètre de chaque lecture est recalculé depuis l'identité authentifiée, comme pour le registre. */
public interface DashboardService {
    DashboardDto read();
    DynamicListDto<DashboardEntryDto> list(String kind, int start, int limit);
}
