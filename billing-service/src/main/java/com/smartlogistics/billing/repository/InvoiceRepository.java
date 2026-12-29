package com.smartlogistics.billing.repository;
import com.smartlogistics.billing.entity.*; import jakarta.persistence.LockModeType; import java.util.*; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
public interface InvoiceRepository extends JpaRepository<Invoice,Long>{
    List<Invoice> findByPaidAtGreaterThanEqualAndPaidAtLessThan(java.time.LocalDateTime start, java.time.LocalDateTime end);
    List<Invoice> findByClientIdOrderByIssuedAtDesc(Long clientId);
    boolean existsByShipmentIdAndDocumentType(Long shipmentId, Invoice.DocumentType documentType);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findForUpdate(@Param("id") Long id);
    List<Invoice> findByDueDateLessThanEqualAndIsDisputedFalseAndStatusIn(LocalDate dueDate, Collection<Invoice.Status> statuses);
}
