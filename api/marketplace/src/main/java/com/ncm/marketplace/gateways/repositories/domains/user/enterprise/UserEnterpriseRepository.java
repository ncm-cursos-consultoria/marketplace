package com.ncm.marketplace.gateways.repositories.domains.user.enterprise;

import com.ncm.marketplace.domains.user.UserEnterprise;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserEnterpriseRepository extends JpaRepository<UserEnterprise, String> {
    Boolean existsByEnterprise_Id(String enterpriseId);
    Boolean existsByEmail(String email);
    List<UserEnterprise> findAllByReceiveEmail(Boolean receiveEmail, Pageable pageable);

    /** Busca com trava de escrita: usada para reservar a renovação do dia sem cobrar duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEnterprise u where u.id = :id")
    Optional<UserEnterprise> findByIdForUpdate(@Param("id") String id);

    java.util.Optional<com.ncm.marketplace.domains.user.UserEnterprise> findByAsaasCheckoutId(String asaasCheckoutId);
    java.util.Optional<com.ncm.marketplace.domains.user.UserEnterprise> findByAsaasSubscriptionId(String asaasSubscriptionId);
}