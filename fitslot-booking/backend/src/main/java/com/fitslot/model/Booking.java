package com.fitslot.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "bookings")
public class Booking {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "trainer_id", nullable = false)
  private Trainer trainer;

  @Column(name = "member_name", nullable = false, length = 100)
  private String memberName;

  @JsonFormat(pattern = "yyyy-MM-dd")
  @Column(name = "session_date", nullable = false)
  private LocalDate sessionDate;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "start_time", nullable = false)
  private LocalTime startTime;

  @Column(nullable = false)
  private int price;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BookingStatus status = BookingStatus.BOOKED;

  @Column(name = "reschedule_count", nullable = false)
  private int rescheduleCount = 0;

  @Column(name = "reschedule_fee", nullable = false)
  private int rescheduleFee = 0;

  @Column(name = "cancel_fee", nullable = false)
  private int cancelFee = 0;

  @Column(name = "refund_amount", nullable = false)
  private int refundAmount = 0;

  @Enumerated(EnumType.STRING)
  @Column(name = "cancelled_by", length = 10)
  private CancelledBy cancelledBy;

  @JsonFormat(pattern = "yyyy-MM-dd")
  @Column(name = "cancelled_date")
  private LocalDate cancelledDate;

  /** End of the session = start time + the trainer's session length (not stored). */
  @JsonFormat(pattern = "HH:mm")
  public LocalTime getEndTime() {
    return startTime.plusMinutes(trainer.getSessionMinutes());
  }

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Trainer getTrainer() { return trainer; }
  public void setTrainer(Trainer trainer) { this.trainer = trainer; }

  public String getMemberName() { return memberName; }
  public void setMemberName(String memberName) { this.memberName = memberName; }

  public LocalDate getSessionDate() { return sessionDate; }
  public void setSessionDate(LocalDate sessionDate) { this.sessionDate = sessionDate; }

  public LocalTime getStartTime() { return startTime; }
  public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

  public int getPrice() { return price; }
  public void setPrice(int price) { this.price = price; }

  public BookingStatus getStatus() { return status; }
  public void setStatus(BookingStatus status) { this.status = status; }

  public int getRescheduleCount() { return rescheduleCount; }
  public void setRescheduleCount(int rescheduleCount) { this.rescheduleCount = rescheduleCount; }

  public int getRescheduleFee() { return rescheduleFee; }
  public void setRescheduleFee(int rescheduleFee) { this.rescheduleFee = rescheduleFee; }

  public int getCancelFee() { return cancelFee; }
  public void setCancelFee(int cancelFee) { this.cancelFee = cancelFee; }

  public int getRefundAmount() { return refundAmount; }
  public void setRefundAmount(int refundAmount) { this.refundAmount = refundAmount; }

  public CancelledBy getCancelledBy() { return cancelledBy; }
  public void setCancelledBy(CancelledBy cancelledBy) { this.cancelledBy = cancelledBy; }

  public LocalDate getCancelledDate() { return cancelledDate; }
  public void setCancelledDate(LocalDate cancelledDate) { this.cancelledDate = cancelledDate; }
}
