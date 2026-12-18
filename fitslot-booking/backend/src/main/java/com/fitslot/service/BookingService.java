package com.fitslot.service;

import com.fitslot.dto.BookingDetailsResponse;
import com.fitslot.dto.CancelBookingRequest;
import com.fitslot.dto.CreateBookingRequest;
import com.fitslot.dto.MonthlyCategoryReport;
import com.fitslot.dto.MonthlyReportResponse;
import com.fitslot.dto.RescheduleBookingRequest;
import com.fitslot.dto.RescheduleBookingResponse;
import com.fitslot.exception.ApiException;
import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import com.fitslot.model.CancelledBy;
import com.fitslot.model.ClassCategory;
import com.fitslot.model.RescheduleLog;
import com.fitslot.model.Trainer;
import com.fitslot.repository.BookingRepository;
import com.fitslot.repository.RescheduleLogRepository;
import com.fitslot.repository.TrainerRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {
  public static final LocalTime OPENING_TIME = LocalTime.of(6, 0);
  public static final LocalTime CLOSING_TIME = LocalTime.of(22, 0);
  private static final int MAX_RESCHEDULES = 2;
  private static final int MAX_RESCHEDULE_DAYS_AHEAD = 7;
  private static final List<BookingStatus> ACTIVE_STATUSES = List.of(BookingStatus.BOOKED, BookingStatus.CHECKED_IN);

  private final BookingRepository bookingRepository;
  private final TrainerRepository trainerRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final String configuredToday;

  public BookingService(
      BookingRepository bookingRepository,
      TrainerRepository trainerRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${fitslot.today:2026-12-22}") String configuredToday) {
    this.bookingRepository = bookingRepository;
    this.trainerRepository = trainerRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** HH:mm, minutes 00 or 30, the session starts at 06:00 or later and ends at 22:00 or earlier. */
  public LocalTime parseStartTime(String rawTime, String fieldName, int sessionMinutes) {
    if (rawTime == null || !rawTime.matches("^\\d{2}:\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid HH:mm time");
    }
    LocalTime time;
    try {
      time = LocalTime.parse(rawTime);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid time");
    }
    if (time.getMinute() != 0 && time.getMinute() != 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must start on the hour or half hour");
    }
    if (time.isBefore(OPENING_TIME) || time.isAfter(CLOSING_TIME.minusMinutes(sessionMinutes))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "The session must start at 06:00 or later and end by 22:00");
    }
    return time;
  }

  /** Each session runs from its start (included) to its end (excluded): 08:00-09:00 and 09:00-10:00 do not overlap. */
  public static boolean timesOverlap(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
    return startA.isBefore(endB) && startB.isBefore(endA);
  }

  public List<Trainer> listTrainers() {
    return trainerRepository.findAllByOrderByIdAsc();
  }

  private static <E extends Enum<E>> E parseOptionalEnum(String rawValue, Class<E> enumType, String errorMessage) {
    if (rawValue == null || rawValue.isEmpty()) {
      return null;
    }
    try {
      return Enum.valueOf(enumType, rawValue);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, errorMessage);
    }
  }

  public List<Booking> listBookings(String statusFilter) {
    return listBookings(statusFilter, null);
  }

  /** Sessions are listed by session date, then start time (earliest first), then id. */
  public List<Booking> listBookings(String statusFilter, String classTypeFilter) {
    BookingStatus status = parseOptionalEnum(statusFilter, BookingStatus.class, "Invalid status filter");
    ClassCategory classCategory = parseOptionalEnum(classTypeFilter, ClassCategory.class, "Invalid classType filter");

    List<Booking> bookings = bookingRepository.findAllByOrderBySessionDateAscStartTimeAscIdAsc();
    if (status != null || classCategory != null) {
      final BookingStatus targetStatus = status;
      final ClassCategory targetCategory = classCategory;
      bookings = bookings.stream()
          .filter(b -> targetStatus == null || b.getStatus() == targetStatus)
          .filter(b -> targetCategory == null || b.getTrainer().getCategory() == targetCategory)
          .toList();
    }
    return bookings;
  }

  private boolean trainerIsBusy(Trainer trainer, LocalDate date, LocalTime start, Long excludeBookingId) {
    LocalTime end = start.plusMinutes(trainer.getSessionMinutes());
    return bookingRepository.findByTrainerIdAndSessionDateAndStatusIn(trainer.getId(), date, ACTIVE_STATUSES).stream()
        .filter(other -> excludeBookingId == null || !other.getId().equals(excludeBookingId))
        .anyMatch(other -> timesOverlap(start, end, other.getStartTime(), other.getEndTime()));
  }

  public Booking createBooking(CreateBookingRequest request) {
    if (request == null || request.getMemberName() == null || request.getMemberName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberName is required");
    }
    if (request.getTrainerId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "trainerId is required");
    }
    Trainer trainer = trainerRepository.findById(request.getTrainerId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Trainer not found"));
    LocalDate sessionDate = parseStrictDate(request.getSessionDate(), "sessionDate");
    if (sessionDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "sessionDate cannot be in the past");
    }
    LocalTime startTime = parseStartTime(request.getStartTime(), "startTime", trainer.getSessionMinutes());
    if (trainerIsBusy(trainer, sessionDate, startTime, null)) {
      throw new ApiException(HttpStatus.CONFLICT, "The trainer already has a session at this time");
    }

    Booking booking = new Booking();
    booking.setTrainer(trainer);
    booking.setMemberName(request.getMemberName().trim());
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(BookingStatus.BOOKED);
    return bookingRepository.save(booking);
  }

  public Booking checkInBooking(Long id) {
    Booking booking = bookingRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED bookings can be checked in");
    }
    if (!booking.getSessionDate().equals(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Can only check in on the session date");
    }
    booking.setStatus(BookingStatus.CHECKED_IN);
    return bookingRepository.save(booking);
  }

  public BookingDetailsResponse getBookingDetails(Long id) {
    Booking booking = bookingRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    List<RescheduleLog> history = rescheduleLogRepository.findByBookingIdOrderByIdAsc(id);
    return new BookingDetailsResponse(booking, history);
  }

  @Transactional
  public RescheduleBookingResponse rescheduleBooking(Long id, RescheduleBookingRequest request) {
    Booking booking = bookingRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    LocalDate today = getToday();
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED bookings can be rescheduled");
    }
    if (!booking.getSessionDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Booking can only be rescheduled before the session date");
    }
    if (booking.getRescheduleCount() >= MAX_RESCHEDULES) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum of 2 reschedules per booking reached");
    }
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Reschedule payload is required");
    }

    LocalDate newDate = parseStrictDate(request.getNewDate(), "newDate");
    if (!newDate.isAfter(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must be after today");
    }
    LocalDate oldDate = booking.getSessionDate();
    if (newDate.isAfter(oldDate.plusDays(MAX_RESCHEDULE_DAYS_AHEAD))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate cannot be more than 7 days after the original sessionDate");
    }

    Trainer trainer = booking.getTrainer();
    LocalTime newStartTime = parseStartTime(request.getNewStartTime(), "newStartTime", trainer.getSessionMinutes());
    LocalTime oldStartTime = booking.getStartTime();
    if (newDate.equals(oldDate) && newStartTime.equals(oldStartTime)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "New date and start time must differ from the current schedule");
    }

    if (trainerIsBusy(trainer, newDate, newStartTime, booking.getId())) {
      throw new ApiException(HttpStatus.CONFLICT, "The trainer already has a session at this time");
    }

    int fee = calculateRescheduleFee(booking.getPrice(), newStartTime);
    booking.setSessionDate(newDate);
    booking.setStartTime(newStartTime);
    booking.setRescheduleCount(booking.getRescheduleCount() + 1);
    booking.setRescheduleFee(booking.getRescheduleFee() + fee);
    Booking savedBooking = bookingRepository.save(booking);

    RescheduleLog log = new RescheduleLog();
    log.setBookingId(savedBooking.getId());
    log.setOldDate(oldDate);
    log.setOldStartTime(oldStartTime);
    log.setNewDate(newDate);
    log.setNewStartTime(newStartTime);
    log.setFee(fee);
    log.setExecutedDate(today);
    rescheduleLogRepository.save(log);

    List<RescheduleLog> history = rescheduleLogRepository.findByBookingIdOrderByIdAsc(savedBooking.getId());
    return new RescheduleBookingResponse(savedBooking, fee, history);
  }

  private static int calculateRescheduleFee(int originalPrice, LocalTime newStartTime) {
    int percent;
    if (newStartTime.isBefore(LocalTime.of(12, 0))) {
      percent = 10;
    } else if (newStartTime.isBefore(LocalTime.of(17, 0))) {
      percent = 20;
    } else {
      percent = 30;
    }
    return calculateFeeByPercent(originalPrice, percent);
  }

  private static int calculateFeeByPercent(int originalPrice, int percent) {
    if (percent == 0) {
      return 0;
    }
    return BigDecimal.valueOf(originalPrice)
        .multiply(BigDecimal.valueOf(percent))
        .divide(BigDecimal.valueOf(100_000), 0, RoundingMode.HALF_UP)
        .intValueExact() * 1000;
  }

  private static CancelledBy parseRequiredCancelledBy(CancelBookingRequest request) {
    if (request == null || request.getCancelledBy() == null || request.getCancelledBy().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "cancelledBy is required and must be MEMBER or GYM");
    }
    try {
      return CancelledBy.valueOf(request.getCancelledBy());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "cancelledBy must be MEMBER or GYM");
    }
  }

  private static YearMonth parseStrictYearMonth(String rawMonth) {
    if (rawMonth == null || !rawMonth.matches("^\\d{4}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "month must be a valid YYYY-MM month");
    }
    try {
      return YearMonth.parse(rawMonth);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "month is not a valid calendar month");
    }
  }

  @Transactional
  public Booking cancelBooking(Long id, CancelBookingRequest request) {
    Booking booking = bookingRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED bookings can be cancelled");
    }
    CancelledBy cancelledBy = parseRequiredCancelledBy(request);
    LocalDate today = getToday();

    int cancelFee;
    int refundAmount;
    if (cancelledBy == CancelledBy.GYM) {
      cancelFee = 0;
      refundAmount = booking.getPrice() + booking.getRescheduleFee();
    } else {
      long daysNotice = ChronoUnit.DAYS.between(today, booking.getSessionDate());
      int percent = daysNotice >= 3 ? 0 : (daysNotice >= 1 ? 30 : 50);
      cancelFee = calculateFeeByPercent(booking.getPrice(), percent);
      refundAmount = booking.getPrice() - cancelFee;
    }

    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelFee(cancelFee);
    booking.setRefundAmount(refundAmount);
    booking.setCancelledBy(cancelledBy);
    booking.setCancelledDate(today);
    return bookingRepository.save(booking);
  }

  @Transactional
  public Booking confirmNoShow(Long id) {
    Booking booking = bookingRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED bookings can be confirmed as no-show");
    }
    LocalDate today = getToday();
    if (!booking.getSessionDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Only past bookings can be confirmed as no-show");
    }

    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelFee(booking.getPrice());
    booking.setRefundAmount(0);
    booking.setCancelledBy(CancelledBy.MEMBER);
    booking.setCancelledDate(today);
    return bookingRepository.save(booking);
  }

  public MonthlyReportResponse getMonthlyReport(String rawMonth) {
    YearMonth yearMonth = parseStrictYearMonth(rawMonth);
    List<Booking> bookings = bookingRepository.findBySessionDateBetween(
        yearMonth.atDay(1), yearMonth.atEndOfMonth());

    Map<ClassCategory, int[]> counts = new EnumMap<>(ClassCategory.class);
    Map<ClassCategory, Long> revenues = new EnumMap<>(ClassCategory.class);
    for (ClassCategory category : ClassCategory.values()) {
      counts.put(category, new int[2]);
      revenues.put(category, 0L);
    }

    for (Booking booking : bookings) {
      BookingStatus status = booking.getStatus();
      if (status != BookingStatus.CHECKED_IN && status != BookingStatus.CANCELLED) {
        continue;
      }
      ClassCategory category = booking.getTrainer().getCategory();
      int[] catCounts = counts.get(category);
      if (status == BookingStatus.CHECKED_IN) {
        catCounts[0]++;
      } else {
        catCounts[1]++;
      }
      long bookingRevenue = (long) booking.getPrice() + booking.getRescheduleFee() - booking.getRefundAmount();
      revenues.put(category, revenues.get(category) + bookingRevenue);
    }

    List<MonthlyCategoryReport> categories = new ArrayList<>();
    int totalCheckedIn = 0;
    int totalCancelled = 0;
    long totalRevenue = 0L;
    for (ClassCategory category : ClassCategory.values()) {
      int[] catCounts = counts.get(category);
      long catRevenue = revenues.get(category);
      categories.add(new MonthlyCategoryReport(category, catCounts[0], catCounts[1], catRevenue));
      totalCheckedIn += catCounts[0];
      totalCancelled += catCounts[1];
      totalRevenue += catRevenue;
    }

    return new MonthlyReportResponse(
        yearMonth.toString(),
        categories,
        totalCheckedIn,
        totalCancelled,
        totalRevenue);
  }
}
