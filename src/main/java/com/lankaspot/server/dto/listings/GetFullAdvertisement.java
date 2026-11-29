package com.lankaspot.server.dto.listings;

import com.lankaspot.server.dto.common.FeatureDefDTO;
import com.lankaspot.server.dto.common.MediaDefDTO;

import java.util.List;

public record GetFullAdvertisement(
        FullAdvertisementQuoteDTO quote,
        List<FeatureDefDTO> features,
        List<MediaDefDTO> media
) {
}
