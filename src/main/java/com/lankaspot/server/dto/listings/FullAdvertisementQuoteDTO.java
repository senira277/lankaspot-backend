package com.lankaspot.server.dto.listings;

import com.lankaspot.server.dto.advertiser.advertisement.FunctionalGroupDTO;
import com.lankaspot.server.dto.common.QuoteDTO;
import com.lankaspot.server.enums.AdQuoteStatus;
import com.lankaspot.server.enums.AdSource;
import com.lankaspot.server.enums.ReviewerApprovalStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FullAdvertisementQuoteDTO(
        FunctionalGroupDTO functionalGroup,
        Long id,
        Long quoteRef,
        Integer version,
        String slug,
        AdQuoteStatus status,
        AdSource source,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long categoryId,
        String categoryName,
        String title,
        String description,
        BigDecimal price,
        Long cityId,
        String city,
        String district,
        Long districtId,
        String town,
        String nearestLandmark,
        BigDecimal distanceToNearestLandmarkInKm,
        String address,
        String coverImage,
        ReviewerApprovalStatus reviewerApprovalStatus
) {
    public static FullAdvertisementQuoteDTO from(QuoteDTO quote) {
        return new FullAdvertisementQuoteDTO(
                quote.functionalGroup(),
                quote.id(),
                quote.quoteRef(),
                quote.version(),
                quote.slug(),
                quote.status(),
                quote.source(),
                quote.createdAt(),
                quote.updatedAt(),
                quote.categoryId(),
                quote.categoryName(),
                quote.title(),
                quote.description(),
                quote.price(),
                quote.cityId(),
                quote.city(),
                quote.district(),
                quote.districtId(),
                quote.town(),
                quote.nearestLandmark(),
                quote.distanceToNearestLandmarkInKm(),
                quote.address(),
                quote.coverImage(),
                quote.reviewerApprovalStatus()
        );
    }
}
