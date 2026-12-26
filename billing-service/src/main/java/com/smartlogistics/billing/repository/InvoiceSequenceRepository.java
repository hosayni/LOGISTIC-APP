package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.InvoiceSequence;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

public interface InvoiceSequenceRepository extends JpaRepository<InvoiceSequence, Long> {
    @Modifying
    @Transactional
    @Query(value = "insert into invoice_sequences (fiscal_year, series_prefix, last_number) values (:year, :prefix, 0) on conflict (fiscal_year, series_prefix) do nothing", nativeQuery = true)
    int createIfMissing(@Param("year") int fiscalYear, @Param("prefix") String seriesPrefix);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InvoiceSequence s where s.fiscalYear = :year and s.seriesPrefix = :prefix")
    Optional<InvoiceSequence> findForUpdate(@Param("year") int fiscalYear, @Param("prefix") String seriesPrefix);
}
