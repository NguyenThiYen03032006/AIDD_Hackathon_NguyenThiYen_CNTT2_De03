package com.fitslot.repository;

import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {
  List<Booking> findAllByOrderBySessionDateAscStartTimeAscIdAsc();

  List<Booking> findByTrainerIdAndSessionDateAndStatusIn(Long trainerId, LocalDate sessionDate, List<BookingStatus> statuses);

  List<Booking> findBySessionDateBetween(LocalDate startDate, LocalDate endDate);
}
