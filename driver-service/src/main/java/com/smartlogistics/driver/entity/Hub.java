package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "dispatch_hubs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class Hub {
    @Id @Column(length=50)
    private String code;
    @Column(nullable=false, length=100)
    private String label;
    private Double lat;
    private Double lng;
}
