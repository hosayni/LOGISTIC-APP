package com.smartlogistics.shipment.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shipments", indexes = {
        @Index(name = "idx_shipment_tracking_code", columnList = "trackingCode", unique = true),
        @Index(name = "idx_shipment_client_id", columnList = "clientId"),
        @Index(name = "idx_shipment_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long routePlanId;
    private Long driverUserId;
    private String originHub;
    private String destinationHub;
    private String recipientEmail;
    private LocalDate retryOn;
    private String reviewReason;
    private Double deliveryLat;
    private Double deliveryLng;
    @Column(precision = 12, scale = 2)
    private BigDecimal shippingPrice;

    @Column(nullable = false, unique = true, length = 32)
    private String trackingCode;

    @Column(nullable = false)
    private Long clientId;

    @Column(nullable = false, length = 255)
    private String originAddress;

    @Column(nullable = false, length = 255)
    private String destinationAddress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShipmentStatus status;

    @Column(nullable = false)
    private LocalDate estimatedDelivery;

    @Column(precision = 10, scale = 2)
    private BigDecimal totalBillableWeightKg;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentMode paymentMode = PaymentMode.PREPAID;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "shipping_fee_status", length = 20)
    private PaymentStatus shippingFeeStatus = PaymentStatus.UNPAID;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "cod_status", length = 20)
    private PaymentStatus codStatus = PaymentStatus.NOT_APPLICABLE;

    @Builder.Default
    @Column(name = "fee_exempt", nullable = false)
    private boolean feeExempt = false;

    @Builder.Default
    @Column(name = "delayed", nullable = false)
    private boolean delayed = false;

    @Column(precision = 12, scale = 2)
    private BigDecimal codAmount;

    @Column(precision = 12, scale = 2)
    private BigDecimal codFeeAmount;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<Parcel> parcels = new ArrayList<>();

    public void setPaymentStatus(PaymentStatus paymentStatus) {
        this.paymentStatus = paymentStatus;
        if (this.paymentMode == PaymentMode.COD) {
            this.codStatus = paymentStatus;
        } else {
            this.shippingFeeStatus = paymentStatus;
        }
    }

    public PaymentStatus effectiveShippingFeeStatus() {
        if (this.shippingFeeStatus != null
                && this.shippingFeeStatus != PaymentStatus.UNPAID
                && this.shippingFeeStatus != PaymentStatus.NOT_APPLICABLE) {
            return this.shippingFeeStatus;
        }
        if (this.paymentMode != PaymentMode.COD
                && this.paymentStatus != null
                && this.paymentStatus != PaymentStatus.NOT_APPLICABLE) {
            return this.paymentStatus;
        }
        return this.shippingFeeStatus != null ? this.shippingFeeStatus : PaymentStatus.UNPAID;
    }

    public PaymentStatus effectiveCodStatus() {
        if (this.paymentMode != PaymentMode.COD) {
            return PaymentStatus.NOT_APPLICABLE;
        }
        if (this.codStatus != null && this.codStatus != PaymentStatus.NOT_APPLICABLE) {
            return this.codStatus;
        }
        if (this.paymentStatus != null && this.paymentStatus != PaymentStatus.NOT_APPLICABLE) {
            return this.paymentStatus;
        }
        return PaymentStatus.UNPAID;
    }

    public void applyShippingFeeStatus(PaymentStatus status) {
        this.shippingFeeStatus = status;
        if (this.paymentMode != PaymentMode.COD) {
            this.paymentStatus = status;
        }
    }

    public void applyCodStatus(PaymentStatus status) {
        if (this.paymentMode == PaymentMode.COD) {
            this.codStatus = status;
            this.paymentStatus = status;
        }
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = ShipmentStatus.CREATED;
        }
        if (this.paymentMode == null) {
            this.paymentMode = PaymentMode.PREPAID;
        }
        if (this.paymentMode == PaymentMode.COD) {
            if (this.shippingFeeStatus == null || this.shippingFeeStatus == PaymentStatus.NOT_APPLICABLE) {
                this.shippingFeeStatus = PaymentStatus.UNPAID;
            }
            if (this.codStatus == null || this.codStatus == PaymentStatus.NOT_APPLICABLE) {
                this.codStatus = (this.paymentStatus != null && this.paymentStatus != PaymentStatus.NOT_APPLICABLE)
                        ? this.paymentStatus : PaymentStatus.UNPAID;
            }
            this.paymentStatus = this.codStatus;
        } else {
            this.codStatus = PaymentStatus.NOT_APPLICABLE;
            if (this.shippingFeeStatus == null || this.shippingFeeStatus == PaymentStatus.NOT_APPLICABLE) {
                this.shippingFeeStatus = (this.paymentStatus != null && this.paymentStatus != PaymentStatus.NOT_APPLICABLE)
                        ? this.paymentStatus : PaymentStatus.UNPAID;
            } else if (this.shippingFeeStatus == PaymentStatus.UNPAID
                    && this.paymentStatus != null
                    && this.paymentStatus != PaymentStatus.UNPAID
                    && this.paymentStatus != PaymentStatus.NOT_APPLICABLE) {
                this.shippingFeeStatus = this.paymentStatus;
            }
            this.paymentStatus = this.shippingFeeStatus;
        }
    }

    public void addParcel(Parcel parcel) {
        parcels.add(parcel);
        parcel.setShipment(this);
    }
}
