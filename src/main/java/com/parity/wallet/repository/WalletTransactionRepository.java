package com.parity.wallet.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.parity.wallet.entity.WalletTransaction;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    Page<WalletTransaction> findByAccountIdOrderByCreatedAtDesc(UUID accountId, Pageable pageable);
    Optional<WalletTransaction> findByAccountIdAndIdempotencyKey(UUID accountId, UUID idempotencyKey);
}