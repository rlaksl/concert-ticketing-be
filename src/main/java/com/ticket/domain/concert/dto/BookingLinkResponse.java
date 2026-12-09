package com.ticket.domain.concert.dto;

import com.ticket.domain.concert.entity.ConcertBookingLink;

public record BookingLinkResponse(String name, String url) {

  public static BookingLinkResponse from(ConcertBookingLink link) {
    return new BookingLinkResponse(link.getName(), link.getUrl());
  }
}
