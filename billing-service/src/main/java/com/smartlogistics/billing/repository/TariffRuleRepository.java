package com.smartlogistics.billing.repository;
import com.smartlogistics.billing.entity.TariffRule; import java.util.Optional; import org.springframework.data.jpa.repository.JpaRepository;
public interface TariffRuleRepository extends JpaRepository<TariffRule,Long>{java.util.List<TariffRule> findByActiveTrue(); Optional<TariffRule> findFirstByActiveTrue();}
