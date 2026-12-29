package com.smartlogistics.driver.service;

import com.smartlogistics.driver.entity.Hub;
import com.smartlogistics.driver.exception.BusinessRuleException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@RequiredArgsConstructor
public class HubDirectory {
    private final EntityManager em;
    // Existing depot codes remain valid before their coordinates are configured.
    private static final Map<String,String> DEFAULTS = Map.of(
            "CASA-01", "Casablanca", "RABAT-01", "Rabat", "TANGER-01", "Tanger",
            "MARRAKECH-01", "Marrakech", "AGADIR-01", "Agadir", "FES-01", "Fès", "OUJDA-01", "Oujda");

    @Transactional(readOnly=true)
    public Collection<Hub> list() {
        Map<String, Hub> hubs = new TreeMap<>();
        DEFAULTS.forEach((code, name) -> hubs.put(code, new Hub(code, name, null, null)));
        em.createQuery("from Hub", Hub.class).getResultList().forEach(h -> hubs.put(h.getCode(), h));
        return hubs.values();
    }

    public void requireKnown(String code) {
        if (!DEFAULTS.containsKey(code) && em.find(Hub.class, code) == null)
            throw new BusinessRuleException("Configurez d’abord le dépôt " + code);
    }

    @Transactional
    public Hub save(Hub hub) {
        return em.merge(hub);
    }
}
