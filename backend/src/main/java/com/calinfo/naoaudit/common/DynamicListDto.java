package com.calinfo.naoaudit.common;

import java.io.Serializable;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Le total porte sur les lignes autorisées avant application de la fenêtre. */
@Getter
@Setter
public class DynamicListDto<T extends Serializable> implements Dto {
    private List<T> data;
    private long count;

    public DynamicListDto(List<T> data, long count) {
        this.data = List.copyOf(data);
        this.count = count;
    }
}
