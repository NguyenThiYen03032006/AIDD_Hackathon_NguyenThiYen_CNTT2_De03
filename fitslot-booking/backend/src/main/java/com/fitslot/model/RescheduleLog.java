package com.fitslot.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "reschedule_logs")
public class RescheduleLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "booking_id", nullable = false)
  private Long bookingId;

  @JsonFormat(pattern = "yyyy-MM-dd")
  @Column(name = "old_date", nullable = false)
  private LocalDate oldDate;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "old_start_time", nullable = false)
  private LocalTime oldStartTime;

  @JsonFormat(pattern = "yyyy-MM-dd")
  @Column(name = "new_date", nullable = false)
  private LocalDate newDate;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "new_start_time", nullable = false)
  private LocalTime newStartTime;

  @Column(nullable = false)
  private int fee;

  @JsonFormat(pattern = "yyyy-MM-dd")
  @Column(name = "executed_date", nullable = false)
  private LocalDate executedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getBookingId() { return bookingId; }
  public void setBookingId(Long bookingId) { this.bookingId = bookingId; }

  public LocalDate getOldDate() { return oldDate; }
  public void setOldDate(LocalDate oldDate) { this.oldDate = oldDate; }

  public LocalTime getOldStartTime() { return oldStartTime; }
  public void setOldStartTime(LocalTime oldStartTime) { this.oldStartTime = oldStartTime; }

  public LocalDate getNewDate() { return newDate; }
  public void setNewDate(LocalDate newDate) { this.newDate = newDate; }

  public LocalTime getNewStartTime() { return newStartTime; }
  public void setNewStartTime(LocalTime newStartTime) { this.newStartTime = newStartTime; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getExecutedDate() { return executedDate; }
  public void setExecutedDate(LocalDate executedDate) { this.executedDate = executedDate; }
}
