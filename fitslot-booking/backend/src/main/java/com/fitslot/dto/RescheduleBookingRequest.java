package com.fitslot.dto;

public class RescheduleBookingRequest {
  private String newDate;
  private String newStartTime;

  public String getNewDate() { return newDate; }
  public void setNewDate(String newDate) { this.newDate = newDate; }

  public String getNewStartTime() { return newStartTime; }
  public void setNewStartTime(String newStartTime) { this.newStartTime = newStartTime; }
}
