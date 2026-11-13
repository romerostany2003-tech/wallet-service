package com.parity.wallet.repository;

import java.util.Optional;
import java.util.UUID;
import com.parity.wallet.entity.Account;
import com.parity.wallet.enums.AccountType;
import com.parity.wallet.enums.CurrencyCode;
import com.parity.wallet.enums.OwnerType;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository 
public interface AccountRepository extends JpaRepository<Account, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByOwnerIdAndOwnerTypeAndAccountTypeAndCurrency(
        UUID ownerId,
        OwnerType ownerType,
        AccountType accountType,
        CurrencyCode currency
    );
 }