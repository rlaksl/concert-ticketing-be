package com.ticket.domain.concert.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(
    name = "concerts",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_concerts_source_external_id",
        columnNames = {"source", "external_id"}
    )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class Concert {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(length = 100)
  private String artist;

  @Column(length = 50)
  private String genre;

  @Column(length = 20)
  private String source;

  @Column(length = 20)
  private String externalId;

  @Column(length = 200)
  private String venue;

  private LocalDate startDate;

  private LocalDate endDate;

  @CreatedDate
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;

  @JsonIgnore
  @OneToMany(mappedBy = "concert", cascade = CascadeType.ALL)
  private List<ConcertSchedule> schedules = new ArrayList<>();

  @Builder
  public Concert(String title, String artist, String genre, String source,
                  String externalId, String venue, LocalDate startDate, LocalDate endDate) {
    this.title = title;
    this.artist = artist;
    this.genre = genre;
    this.source = source;
    this.externalId = externalId;
    this.venue = venue;
    this.startDate = startDate;
    this.endDate = endDate;
  }

  public void updateExternalInfo(String title, String genre, String venue,
                                  LocalDate startDate, LocalDate endDate) {
    this.title = title;
    this.genre = genre;
    this.venue = venue;
    this.startDate = startDate;
    this.endDate = endDate;
  }
}
