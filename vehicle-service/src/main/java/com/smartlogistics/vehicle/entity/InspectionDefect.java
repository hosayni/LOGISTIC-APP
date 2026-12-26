package com.smartlogistics.vehicle.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "inspection_defects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InspectionDefect {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspection_report_id", nullable = false)
    private InspectionReport inspectionReport;

    @Column(nullable = false, length = 80)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DefectSeverity severity;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "photo_key", length = 500)
    private String photoKey;

    @Column(nullable = false)
    @Builder.Default
    private boolean resolved = false;
}
