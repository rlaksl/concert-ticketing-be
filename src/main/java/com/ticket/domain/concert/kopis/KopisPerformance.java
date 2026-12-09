package com.ticket.domain.concert.kopis;

import java.time.LocalDate;

public record KopisPerformance(
    String externalId,   // mt20id
    String title,        // prfnm
    String venue,        // fcltynm
    LocalDate startDate, // prfpdfrom
    LocalDate endDate,   // prfpdto
    String genre         // genrenm
) {
}
