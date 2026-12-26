package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class GeofenceState {
    @Id
    private String id;
    private boolean inside;
    private int consecutive;

    public boolean observe(boolean observedInside) {
        if (observedInside == inside) {
            consecutive = 0;
            return false;
        }
        if (++consecutive < 2) return false;
        inside = observedInside;
        consecutive = 0;
        return true;
    }
}
