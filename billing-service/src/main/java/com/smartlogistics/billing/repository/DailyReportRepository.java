package com.smartlogistics.billing.repository;
import com.smartlogistics.billing.entity.DailyReport; import java.time.LocalDate; import java.util.Optional; import org.springframework.data.jpa.repository.JpaRepository;
public interface DailyReportRepository extends JpaRepository<DailyReport,Long>{Optional<DailyReport> findByReportDate(LocalDate date); Optional<DailyReport> findByReportDateAndCurrency(LocalDate date,String currency);}
