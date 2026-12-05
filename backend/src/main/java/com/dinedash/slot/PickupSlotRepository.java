package com.dinedash.slot;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickupSlotRepository extends JpaRepository<PickupSlot, Long> {

    List<PickupSlot> findByCounterIdAndStartsAtAfterOrderByStartsAt(Long counterId, OffsetDateTime after);

    Optional<PickupSlot> findByCounterIdAndStartsAt(Long counterId, OffsetDateTime startsAt);
}
