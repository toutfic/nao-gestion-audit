package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import com.calinfo.naoaudit.common.DynamicListDto;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Vue du pilotage à l'instant de lecture. Le registre dénombre des missions par étape ;
 * les deux files dénombrent chacune leurs propres éléments, même si plusieurs relèvent de la même mission.
 */
@Getter @Setter @AllArgsConstructor
public class DashboardDto implements Dto {
    private Map<String, Long> stages;
    private DynamicListDto<DashboardEntryDto> openRequests, issuedReports;
}
