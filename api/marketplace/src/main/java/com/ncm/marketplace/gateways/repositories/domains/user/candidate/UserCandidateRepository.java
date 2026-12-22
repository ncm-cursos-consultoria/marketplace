package com.ncm.marketplace.gateways.repositories.domains.user.candidate;

import com.ncm.marketplace.domains.enums.JobOpeningUserCandidateStatus;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface UserCandidateRepository extends JpaRepository<UserCandidate, String>, JpaSpecificationExecutor<UserCandidate> {
    Boolean existsByCpf(String cpf);
    Integer countByPartnerUserCandidate_Partner_Id(String id);
    Integer countByPartnerUserCandidate_Partner_IdAndUserCandidateJobOpenings_Status(String id, JobOpeningUserCandidateStatus status);
    List<UserCandidate> findAllByFinishedProfile(Boolean isFinished);
    Optional<UserCandidate> findByEmail(String email);
    List<UserCandidate> findAllByReceiveEmail(Boolean receiveEmail);
    List<UserCandidate> findAllByReceiveEmail(Boolean receiveEmail, Pageable pageable);

    /** Busca com trava de escrita: usada para reservar a renovação do dia sem cobrar duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserCandidate u where u.id = :id")
    Optional<UserCandidate> findByIdForUpdate(@Param("id") String id);

    java.util.Optional<UserCandidate> findByAsaasCheckoutId(String asaasCheckoutId);
    java.util.Optional<UserCandidate> findByAsaasSubscriptionId(String asaasSubscriptionId);
}
