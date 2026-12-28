package uk.ac.cf._5.group14.One_To_One.PlatformBilling;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PlatformSubscriptionRepository extends JpaRepository<PlatformSubscription, Long> {
    Optional<PlatformSubscription> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PlatformSubscription> findForActivationByUserId(Long userId);

    Optional<PlatformSubscription> findByProviderSubId(String providerSubId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PlatformSubscription> findForLifecycleByProviderSubId(String providerSubId);
}
