package com.fitslot.dto;

public class CreateBookingRequest {
  private Long trainerId;
  private String memberName;
  private String sessionDate;
  private String startTime;

  public Long getTrainerId() { return trainerId; }
  public void setTrainerId(Long trainerId) { this.trainerId = trainerId; }

  public String getMemberName() { return memberName; }
  public void setMemberName(String memberName) { this.memberName = memberName; }

  public String getSessionDate() { return sessionDate; }
  public void setSessionDate(String sessionDate) { this.sessionDate = sessionDate; }

  public String getStartTime() { return startTime; }
  public void setStartTime(String startTime) { this.startTime = startTime; }
}
