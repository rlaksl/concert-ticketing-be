package com.ticket.domain.concert.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "concert_booking_links")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConcertBookingLink {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "concert_id", nullable = false)
  private Concert concert;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false, length = 500)
  private String url;

  public ConcertBookingLink(Concert concert, String name, String url) {
    this.concert = concert;
    this.name = name;
    this.url = url;
  }
}
