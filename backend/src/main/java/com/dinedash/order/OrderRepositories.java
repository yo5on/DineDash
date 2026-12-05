package com.dinedash.order;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {

    /** SELECT ... FOR UPDATE: concurrent pay/cancel calls on one order run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findForUpdate(Long id);

    List<CustomerOrder> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    List<CustomerOrder> findByStatusOrderByCreatedAt(OrderStatus status);
}

interface PaymentRepository extends JpaRepository<Payment, Long> {
}

interface CounterTicketRepository extends JpaRepository<CounterTicket, Long> {

    List<CounterTicket> findByOrderIdOrderByCounterId(Long orderId);

    List<CounterTicket> findByCounterIdAndStatusInOrderByCreatedAt(Long counterId, List<TicketStatus> statuses);
}
