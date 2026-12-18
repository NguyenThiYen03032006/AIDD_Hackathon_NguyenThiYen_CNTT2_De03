package com.fitslot.model;

import jakarta.persistence.*;

@Entity
@Table(name = "trainers")
public class Trainer {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private ClassCategory category;

  @Column(name = "session_price", nullable = false)
  private int sessionPrice;

  @Column(name = "session_minutes", nullable = false)
  private int sessionMinutes;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public String getName() { return name; }
  public void setName(String name) { this.name = name; }

  public ClassCategory getCategory() { return category; }
  public void setCategory(ClassCategory category) { this.category = category; }

  public int getSessionPrice() { return sessionPrice; }
  public void setSessionPrice(int sessionPrice) { this.sessionPrice = sessionPrice; }

  public int getSessionMinutes() { return sessionMinutes; }
  public void setSessionMinutes(int sessionMinutes) { this.sessionMinutes = sessionMinutes; }
}
