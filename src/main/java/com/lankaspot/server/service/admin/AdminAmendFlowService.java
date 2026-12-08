package com.lankaspot.server.service.admin;

import com.lankaspot.server.dto.advertiser.savePropertyInfo.SaveAdvertPropertyInfoResponseData;
import com.lankaspot.server.dto.advertiser.savePropertyInfo.SavePropertyInfoRequest;
import com.lankaspot.server.dto.advertiser.review.GetReviewQuoteByUserResponseData;
import com.lankaspot.server.dto.advertiser.review.ReviewQuoteByUserRequestDTO;
import com.lankaspot.server.dto.advertiser.uploads.RemoveAdvertMediaResponseData;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaRequest;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaResponseData;
import com.lankaspot.server.dto.advertiser.uploads.UploadAdvertMediaResponseData;
import com.lankaspot.server.exception.QuoteNotFoundException;
import com.lankaspot.server.model.AdQuote;
import com.lankaspot.server.model.User;
import com.lankaspot.server.repository.AdQuoteRepository;
import com.lankaspot.server.repository.UserRepository;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.AdvertiserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminAmendFlowService {

    private final UserRepository userRepository;
    private final AdQuoteRepository adQuoteRepository;
    private final AdvertiserService advertiserService;

    @Transactional
    public LankaspotResponse<SaveAdvertPropertyInfoResponseData> amendPropertyInfo(
            SavePropertyInfoRequest request,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(request.getQuoteRef());
        return advertiserService.amendPropertyInfo(request, advertiserAuth);
    }

    @Transactional
    public LankaspotResponse<UploadAdvertMediaResponseData> amendUploadMedia(
            Long quoteRef,
            Integer primaryIndex,
            List<MultipartFile> photos,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(quoteRef);
        return advertiserService.amendUploadMedia(quoteRef, primaryIndex, photos, advertiserAuth);
    }

    @Transactional
    public LankaspotResponse<GetReviewQuoteByUserResponseData> amendReviewQuote(
            ReviewQuoteByUserRequestDTO request,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(request.getQuoteRef());
        return advertiserService.amendReviewQuoteByUser(request, advertiserAuth);
    }

    @Transactional
    public LankaspotResponse<RemoveAdvertMediaResponseData> amendRemoveMedia(
            Long quoteRef,
            Long mediaId,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(quoteRef);
        return advertiserService.amendRequestMediaRemoval(quoteRef, mediaId, advertiserAuth);
    }

    @Transactional
    public LankaspotResponse<SetPrimaryAdvertMediaResponseData> amendSetPrimaryMedia(
            SetPrimaryAdvertMediaRequest request,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(request.quoteRef());
        return advertiserService.amendSetPrimaryMedia(request, advertiserAuth);
    }

    @Transactional
    public LankaspotResponse<?> amendSetAllMediaPrimaryFalse(
            Long quoteRef,
            Authentication authentication
    ) {
        validateAdmin(authentication);
        Authentication advertiserAuth = advertiserAuthenticationForQuote(quoteRef);
        return advertiserService.amendSetAllMediaPrimaryFalse(quoteRef, advertiserAuth);
    }

    private void validateAdmin(Authentication authentication) {
        User admin = userRepository.findByKeycloakUserId(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Admin user not found or inactive."));
        if (!admin.isActive()) {
            throw new IllegalStateException("Admin user not found or inactive.");
        }
    }

    private Authentication advertiserAuthenticationForQuote(Long quoteRef) {
        AdQuote quote = adQuoteRepository.findById(quoteRef)
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));
        UUID advertiserId = quote.getAdvertiserId();
        return new UsernamePasswordAuthenticationToken(
                advertiserId.toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))
        );
    }
}

