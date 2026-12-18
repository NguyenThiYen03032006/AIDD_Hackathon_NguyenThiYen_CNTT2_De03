package com.fitslot.repository;

import com.fitslot.model.RescheduleLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescheduleLogRepository extends JpaRepository<RescheduleLog, Long> {
  List<RescheduleLog> findByBookingIdOrderByIdAsc(Long bookingId);
}
