package com.crm_microservices.billing.repositories;

import com.crm_microservices.billing.entities.Bill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;


public interface BillRepository extends JpaRepository<Bill, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Bill b WHERE b.id = :id")
    Optional<Bill> findByIdForUpdate(@Param("id") UUID id);

    List<Bill> findByPaidFalse();

    List<Bill> findByCustomerId(String customerId);

}
