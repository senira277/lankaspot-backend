package com.lankaspot.server.dto.admin.quote;

import com.lankaspot.server.dto.common.CustomerDetails;
import com.lankaspot.server.dto.common.FeatureDefDTO;
import com.lankaspot.server.dto.common.MediaDefDTO;
import com.lankaspot.server.dto.common.QuoteDTO;

import java.util.List;

public record GetAdminResumeQuoteResponseData(
        QuoteDTO quote,
        List<MediaDefDTO> media,
        List<FeatureDefDTO> features,
        Integer lastCompletedStep,
        CustomerDetails customerDetails
) {
}
