package com.lankaspot.server.dto.admin;

import com.lankaspot.server.dto.common.CustomerDetails;
import com.lankaspot.server.dto.common.FeatureDefDTO;
import com.lankaspot.server.dto.common.MediaDefDTO;
import com.lankaspot.server.dto.common.QuoteDTO;

import java.util.List;

public record MainTree(
        QuoteDTO quote,
        List<MediaDefDTO> media,
        List<FeatureDefDTO> features,
        CustomerDetails customerDetails,
        String policyId,
        String AdvertisementRef
) {
}
