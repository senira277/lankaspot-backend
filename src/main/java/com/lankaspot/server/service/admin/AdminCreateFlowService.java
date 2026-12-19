package com.lankaspot.server.service.admin;


import com.fasterxml.jackson.core.type.TypeReference;
import com.lankaspot.server.config.KeycloakAdminProperties;
import com.lankaspot.server.constants.NotificationConstants;
import com.lankaspot.server.dto.admin.GetCustomerByEmailResponseData;
import com.lankaspot.server.dto.admin.SaveAdminPropertyInfoRequest;
import com.lankaspot.server.dto.admin.payment.CheckoutRequest;
import com.lankaspot.server.dto.admin.quote.GetAdminQuoteWithMediaResponseData;
import com.lankaspot.server.dto.admin.quote.GetAdminResumeQuoteResponseData;
import com.lankaspot.server.dto.advertiser.advertisement.*;
import com.lankaspot.server.dto.advertiser.discount.ValidateDiscountCodeRequest;
import com.lankaspot.server.dto.advertiser.discount.ValidateDiscountCodeResponseData;
import com.lankaspot.server.dto.advertiser.payment.PayhereCheckoutRequest;
import com.lankaspot.server.dto.admin.payment.AdminBankTransferPaymentResponseData;
import com.lankaspot.server.dto.advertiser.retrieve.*;
import com.lankaspot.server.dto.advertiser.review.GetReviewQuoteByUserResponseData;
import com.lankaspot.server.dto.advertiser.review.ReviewQuoteByUserRequestDTO;
import com.lankaspot.server.dto.advertiser.subscription.*;
import com.lankaspot.server.dto.advertiser.uploads.RemoveAdvertMediaResponseData;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaRequest;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaResponseData;
import com.lankaspot.server.dto.common.CustomerDetails;
import com.lankaspot.server.dto.common.FeatureDefDTO;
import com.lankaspot.server.dto.common.MediaDefDTO;
import com.lankaspot.server.dto.common.QuoteDTO;
import com.lankaspot.server.event.model.notification.NotificationEventBody;
import com.lankaspot.server.service.AdvertiserService;
import com.lankaspot.server.enums.*;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationBody;
import com.lankaspot.server.exception.*;
import com.lankaspot.server.factory.RestClientFactory;
import com.lankaspot.server.model.*;
import com.lankaspot.server.repository.*;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.*;
import com.lankaspot.server.service.kafka.CacheInvalidationProducer;
import com.lankaspot.server.service.kafka.NotificationProducer;
import com.lankaspot.server.service.keycloak.KeycloakAdminAuthService;
import com.lankaspot.server.service.reviewer.ReviewerQueueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import com.lankaspot.server.dto.advertiser.savePropertyInfo.SaveAdvertPropertyInfoResponseData;
import com.lankaspot.server.dto.advertiser.savePropertyInfo.SavePropertyInfoRequest;
import com.lankaspot.server.dto.advertiser.uploads.UploadAdvertMediaResponseData;
import com.lankaspot.server.dto.keycloak.CreateKeycloakUserRequest;
import com.lankaspot.server.dto.keycloak.KeycloakCredential;
import com.lankaspot.server.dto.keycloak.KeycloakUserResponse;
import com.lankaspot.server.dto.advertiser.uploads.UploadedAsset;
import com.lankaspot.server.dto.advertiser.uploads.UploadedAdvertMediaDTO;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminCreateFlowService {
    private static final Set<AdQuoteStatus> EDITABLE_STATUSES =
            EnumSet.of(AdQuoteStatus.IN_COMPLETE, AdQuoteStatus.COMPLETE);
    private static final Set<AdQuoteStatus> AMENDABLE_STATUSES =
            EnumSet.of(AdQuoteStatus.REQUESTED_CHANGES, AdQuoteStatus.REJECTED);

    private final AdQuoteRepository adQuoteRepository;
    private final AdQuoteUpdateRepository adQuoteUpdateRepository;
    private final CategoryRepository categoryRepository;
    private final CityRepository cityRepository;
    private final FeatureRepository featureRepository;
    private final AdQuoteMediaRepository adQuoteMediaRepository;
    private final AssetUploaderService assetUploaderService;
    private final ContactRepository contactRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final AdvertisementTierRepository advertisementTierRepository;
    private final AdQuoteSubscriptionPlanRepository adQuoteSubscriptionPlanRepository;
    private final AdQuoteTierRepository adQuoteTierRepository;
    private final DiscountCodeRepository discountCodeRepository;
    private final DiscountCodeUsageRepository discountCodeUsageRepository;
    private final PaymentRegistryRepository paymentRegistryRepository;
    private final AdvertisementRepository advertisementRepository;
    private final AdvertisementService advertisementService;
    private final UserRepository userRepository;
    private final AdvertisementApprovalRepository advertisementApprovalRepository;
    private final AuditLogService auditLogService;
    private final ReviewerQueueService reviewerQueueService;
    private final AdvertisementCacheService advertisementCacheService;
    private final CacheInvalidationProducer cacheInvalidationProducer;
    private final NotificationProducer notificationProducer;
    private final UtilService utilService;
    private final FunctionalGroupRepository functionalGroupRepository;
    private final LiveAdCardService liveAdCardService;
    private final PropertyLocationConsentService propertyLocationConsentService;
    private final KeycloakAdminAuthService keycloakAdminAuthService;
    private final RestClientFactory restClientFactory;
    private final KeycloakAdminProperties keycloakAdminProperties;
    private final AdvertiserService advertiserService;
    private final AdminBankTransferService adminBankTransferService;
    private final PropertyService propertyService;

    @Transactional(readOnly = true)
    public LankaspotResponse<GetCustomerByEmailResponseData> getCustomerByEmail(String email, Authentication authentication) {
        validateAdmin(authentication);

        List<User> users = userRepository.findByEmailStartingWith(email);

        if (users.isEmpty()) {
            return LankaspotResponse.success(null, "Customer not found");
        }

        // only send the ADVERTISER users to the admin


        Set<String> excludedRoles = Set.of(
                Role.ADMIN.name(),
                Role.REVIEWER.name(),
                Role.SUPER_ADMIN.name()
        );

        List<GetCustomerByEmailResponseData.CustomerInfo> customerInfoList = users.stream()
                .filter(user -> Collections.disjoint(
                        keycloakAdminAuthService.getUserRealmRoles(user.getKeycloakUserId()),
                        excludedRoles
                ))
                .map(user -> {
                    List<String> customerPhoneNumbers = contactRepository
                            .findByUser_Id(user.getId())
                            .stream()
                            .map(Contact::getPhoneNumber)
                            .toList();

                    return new GetCustomerByEmailResponseData.CustomerInfo(
                            user.getDisplayName(),
                            user.getEmail(),
                            customerPhoneNumbers
                    );
                })
                .toList();

        GetCustomerByEmailResponseData responseData =
                new GetCustomerByEmailResponseData(customerInfoList);

        return LankaspotResponse.success(
                responseData,
                "Customers retrieved successfully"
        );
    }

    @Transactional
    public LankaspotResponse<SaveAdvertPropertyInfoResponseData> savePropertyInfo(SaveAdminPropertyInfoRequest request, Authentication authentication) {
        try {
            validateAdmin(authentication);
            log.info("savePropertyInfo started with ADMIN CREATEFLOW : adminId={}, quoteRef={}, categoryId={}, cityId={}, featureCount={}, customerName={}, customerEmail={}, customerPhone={}",
                    authentication.getName(), request.getQuoteRef(), request.getCategoryId(), request.getCityId(),
                    request.getFeatures() == null ? 0 : request.getFeatures().size(), request.getCustomerName(), request.getCustomerEmail(), request.getCustomerPhoneNumber());

            // Create Keycloak advertiser account if not created
            UUID keycloakUserId = createKeycloakAdvertiserAccountIfNotCreated(request.getCustomerEmail(), request.getCustomerEmail());

            //Create contact if not exist
            createContactIfNotExist(keycloakUserId.toString(), request.getCustomerPhoneNumber());

            // Update: load the quote first, so ownership/state problems fail fast.
            AdQuote existing = request.getQuoteRef() == null
                    ? null
                    : loadEditableQuote(request.getQuoteRef(), keycloakUserId);

            Category category = categoryRepository.findById(request.getCategoryId())
                    .filter(Category::isActive)
                    .orElseThrow(() -> new CategoryNotAvailableException(request.getCategoryId()));

            log.info("Category resolved: id={}, name={}", category.getId(), category.getName());

            City city = cityRepository.findById(request.getCityId())
                    .filter(c -> c.isActive() && c.getDistrict().isActive())
                    .orElseThrow(() -> new CityNotAvailableException(request.getCityId()));

            log.info("City resolved: id={}", city.getId());

            List<ResolvedFeature> features = resolveFeatures(category, request.getFeatures());

            log.info("Features resolved: count={}", features.size());

            PropertyLocationConsentService.Consent locationConsent =
                    resolveLocationConsent(request.isPropertyLocationConsent());

            Long quoteId = existing == null
                    ? createQuote(request, keycloakUserId, category, city, features, locationConsent)
                    : updateQuote(existing, request, category, city, features, locationConsent);

            if (existing != null) {
                publishCacheInvalidationToKafka(new CacheInvalidationBody(
                        CacheInvalidationEventType.AD_QUOTE_UPDATED,
                        quoteId,
                        keycloakUserId,
                        existing.getCacheVersion()
                ));
            }

            return LankaspotResponse.success(
                    new SaveAdvertPropertyInfoResponseData(quoteId),
                    "Property info saved successfully");

        } catch (Exception e) {
            log.error("Failed to save property info: quoteRef={}", request.getQuoteRef(), e);
            throw e;
        }
    }

    @Transactional
    public LankaspotResponse<UploadAdvertMediaResponseData> uploadMedia(Long quoteRef, Integer primaryIndex, List<MultipartFile> photos, Authentication authentication) {
        validateAdmin(authentication);
        UUID advertiserId = getAdvertiserIdFromQuoteRef(quoteRef);



        if (photos == null || photos.isEmpty()) {
            throw new IllegalArgumentException("At least one photo is required");
        }

        if (primaryIndex == null || primaryIndex < 0 || primaryIndex >= photos.size()) {
            throw new IllegalArgumentException("Invalid primary photo index");
        }

        AdQuote quote = adQuoteRepository.findByIdForUpdate(quoteRef)
                .filter(q -> Objects.equals(q.getAdvertiserId(), advertiserId ))
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));

        if (!EDITABLE_STATUSES.contains(quote.getStatus())) {
            throw new QuoteNotEditableException(
                    quoteRef, String.valueOf(quote.getStatus())
            );
        }

        List<AdQuoteMedia> existingMedia =
                adQuoteMediaRepository.findByAdQuote_IdOrderBySortOrderAscIdAsc(
                        quoteRef
                );

        final int maxPhotos = getRequiredPositiveIntProperty("MEDIA_MAX_PHOTOS");

        if (existingMedia.size() + photos.size() > maxPhotos) {
            throw new IllegalArgumentException(
                    "A maximum of " + maxPhotos + " photos is allowed per quote"
            );
        }

        List<UploadedAsset> uploadedAssets;

        try {
            uploadedAssets = assetUploaderService.uploadAssets(
                    advertiserId,
                    quoteRef,
                    com.lankaspot.server.enums.MediaType.IMAGE,
                    photos
            );
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to upload photos. Please try again.", exception
            );
        }

        try {
            // The newly selected cover replaces the old cover.
            log.info("Saving media to the quote: quoteRef={}, existingMediaCount={}, newMediaCount={}, primaryIndex={}", quoteRef, existingMedia.size(), uploadedAssets.size(), primaryIndex);
            existingMedia.forEach(media -> media.setPrimary(false));

            int nextSortOrder = existingMedia.stream()
                    .map(AdQuoteMedia::getSortOrder)
                    .filter(Objects::nonNull)
                    .max(Integer::compareTo)
                    .orElse(-1) + 1;

            List<AdQuoteMedia> newMedia = new ArrayList<>();

            for (int i = 0; i < uploadedAssets.size(); i++) {
                UploadedAsset asset = uploadedAssets.get(i);

                AdQuoteMedia media = new AdQuoteMedia();
                media.setAdQuote(quote);
                media.setMediaType(asset.mediaType());
                media.setMediaStatus(MediaStatus.PENDING_REVIEW);
                media.setUrl(asset.secureUrl());
                media.setVersion(media.nextAvailableVersion());
                media.setPublicId(asset.publicId());
                media.setSortOrder(nextSortOrder + i);
                media.setPrimary(i == primaryIndex);

                newMedia.add(media);
            }
            adQuoteMediaRepository.saveAll(newMedia);
            log.info("Saved media to the quote successfully!");

            adQuoteMediaRepository.flush();
            adQuoteRepository.updateLastCompletedStep(quoteRef, 2);

            List<UploadedAdvertMediaDTO> responseMedia =
                    adQuoteMediaRepository
                            .findByAdQuote_IdOrderBySortOrderAscIdAsc(quoteRef)
                            .stream()
                            .map(UploadedAdvertMediaDTO::from)
                            .toList();


            return LankaspotResponse.success(
                    new UploadAdvertMediaResponseData(quoteRef, responseMedia),
                    "Photos uploaded successfully"
            );
        } catch (RuntimeException exception) {
            // Database persistence failed after Cloudinary succeeded.
            // Attempt to clean up this upload batch to avoid orphaned assets.
            for (UploadedAsset asset : uploadedAssets) {
                try {
                    assetUploaderService.deleteUploadedAsset(
                            advertiserId,
                            quoteRef,
                            asset.publicId(),
                            asset.resourceType()
                    );
                } catch (IOException cleanupException) {
                    exception.addSuppressed(cleanupException);
                    log.error(
                            "Failed to clean up uploaded asset after persistence failure. quoteRef={}",
                            quoteRef,
                            cleanupException
                    );
                }
            }

            throw exception;
        }
    }

    @Transactional
    public LankaspotResponse<RemoveAdvertMediaResponseData> removeMedia(Long quoteRef, Long mediaId, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.requestMediaRemoval(quoteRef, mediaId, advertiserAuthenticationForQuote(quoteRef));
    }

    @Transactional
    public LankaspotResponse<SetPrimaryAdvertMediaResponseData> setPrimaryMedia(SetPrimaryAdvertMediaRequest request, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.setPrimaryMedia(request, advertiserAuthenticationForQuote(request.quoteRef()));
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAdminQuoteWithMediaResponseData> getQuote(Long quoteRef, Authentication authentication) {
        validateAdmin(authentication);
        UUID advertiserId = getAdvertiserIdFromQuoteRef(quoteRef);

        // 2. Retrieve quote and verify ownership
        AdQuote quote = adQuoteRepository.findById(quoteRef)
                .filter(q -> Objects.equals(q.getAdvertiserId(), advertiserId))
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));

        // 3. Retrieve media
        List<MediaDefDTO> media = adQuoteMediaRepository
                .findByAdQuote_IdOrderBySortOrderAscIdAsc(quoteRef)
                .stream()
                .map(MediaDefDTO::from)
                .toList();

        // 4. Retrieve and map features
        List<FeatureDefDTO> features = quote.getFeatures().stream()
                .map(f -> new FeatureDefDTO(
                        f.getFeature().getId(),
                        f.getFeature().getName(),
                        f.getValue(),
                        f.getFeature().getUnit(),
                        f.getFeature().getIcon()
                ))
                .sorted(Comparator.comparing(FeatureDefDTO::id))
                .toList();

        // 5. Determine cover image
        String coverImage = media.stream()
                .filter(MediaDefDTO::primary)
                .findFirst()
                .map(MediaDefDTO::url)
                .orElse(null);

        // 6. Map quote DTO
        QuoteDTO quoteDto = new QuoteDTO(
                quote.getFunctionalGroup() != null ? new FunctionalGroupDTO(
                        quote.getFunctionalGroup().getId(),
                        quote.getFunctionalGroup().getName()
                ) : null,
                quote.getId(),
                quote.getId(), // quoteRef
                quote.getVersion(),
                quote.getSlug(),
                quote.getStatus(),
                quote.getSource(),
                quote.getCreatedAt(),
                quote.getUpdatedAt(),
                quote.getCategory().getId(),
                quote.getCategory().getName(),
                quote.getTitle(),
                quote.getDescription(),
                quote.getPrice(),
                quote.getCity().getId(),
                quote.getCity().getName(),
                quote.getCity().getDistrict().getName(),
                quote.getCity().getDistrict().getId(),
                quote.getTown(),
                quote.getNearestLandmark(),
                quote.getDistanceToNearestLandmarkInKm(),
                quote.getAddress(),
                quote.getLatitude(),
                quote.getLongitude(),
                quote.isPropertyLocationConsent(),
                quote.getPropertyLocationConsentText(),
                quote.getPropertyLocationConsentVersion(),
                coverImage,
                quote.getReviewerApprovalStatus()
        );

        GetAdminQuoteWithMediaResponseData data =
                new GetAdminQuoteWithMediaResponseData(quoteDto, media, features, getCustomerDetailsFromQuoteRef(quoteRef));

        return LankaspotResponse.success(
                data,
                "Quote retrieved successfully"
        );
    }


    @Transactional(readOnly = true)
    public LankaspotResponse<GetCurrentAdvertiserContact> getContacts(UUID advertiserId, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.getContacts(advertiserAuthentication(advertiserId));
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAdminResumeQuoteResponseData> getResumeQuote(Long quoteRef, Authentication authentication) {
        validateAdmin(authentication);
        Optional<AdQuote> draft = adQuoteRepository.findResumableDraft(quoteRef);

        if (draft.isEmpty()) {
            return LankaspotResponse.success(null, "Nothing to resume");
        }

        AdQuote quote = draft.get();

        //if lastCompletedStep is >=5 then the quote is already completed and cannot be resumed
        if(quote.getLastCompletedStep() >= 5) {
            throw new AdvertisementAlreadyPurchasedException(String.valueOf(quoteRef));
        }

        List<MediaDefDTO> media = adQuoteMediaRepository
                .findByAdQuote_IdOrderBySortOrderAscIdAsc(quote.getId())
                .stream()
                .map(MediaDefDTO::from)
                .toList();

        List<FeatureDefDTO> features = quote.getFeatures().stream()
                .map(f -> new FeatureDefDTO(
                        f.getFeature().getId(),
                        f.getFeature().getName(),
                        f.getValue(),
                        f.getFeature().getUnit(),
                        f.getFeature().getIcon()))
                .sorted(Comparator.comparing(FeatureDefDTO::id))
                .toList();

        String coverImage = media.stream()
                .filter(m -> m.mediaType() == com.lankaspot.server.enums.MediaType.IMAGE)
                .filter(m -> m.mediaStatus() != MediaStatus.REQUESTED_DELETION
                        && m.mediaStatus() != MediaStatus.REJECTED)
                .sorted(Comparator.comparing(MediaDefDTO::primary).reversed())
                .map(MediaDefDTO::url)
                .findFirst()
                .orElse(null);

        QuoteDTO quoteDto = new QuoteDTO(
                quote.getFunctionalGroup() != null ? new FunctionalGroupDTO(
                        quote.getFunctionalGroup().getId(),
                        quote.getFunctionalGroup().getName()
                ) : null,
                quote.getId(),
                quote.getId(),          // quoteRef
                quote.getVersion(),
                quote.getSlug(),
                quote.getStatus(),
                quote.getSource(),
                quote.getCreatedAt(),
                quote.getUpdatedAt(),
                quote.getCategory().getId(),
                quote.getCategory().getName(),
                quote.getTitle(),
                quote.getDescription(),
                quote.getPrice(),
                quote.getCity().getId(),
                quote.getCity().getName(),
                quote.getCity().getDistrict().getName(),
                quote.getCity().getDistrict().getId(),
                quote.getTown(),
                quote.getNearestLandmark(),
                quote.getDistanceToNearestLandmarkInKm(),
                quote.getAddress(),
                quote.getLatitude(),
                quote.getLongitude(),
                quote.isPropertyLocationConsent(),
                quote.getPropertyLocationConsentText(),
                quote.getPropertyLocationConsentVersion(),
                coverImage,
                quote.getReviewerApprovalStatus()
        );

        return LankaspotResponse.success(
                new GetAdminResumeQuoteResponseData(quoteDto, media, features, quote.getLastCompletedStep(), getCustomerDetailsFromQuoteRef(quoteRef)),
                "Resume quote retrieved successfully");
    }


    @Transactional
    public LankaspotResponse<GetReviewQuoteByUserResponseData> reviewQuote(ReviewQuoteByUserRequestDTO request, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.reviewQuoteByUser(request, advertiserAuthenticationForQuote(request.getQuoteRef()));
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetSubscriptionPlansResponseData> getSubscriptionPlans(Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.getSubscriptionPlans();
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAdvertisementTiersResponseData> getAdvertisementTiers(Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.getAdvertisementTiers();
    }

    @Transactional
    public LankaspotResponse<SelectAdvertPlanResponseData> selectPlan(SelectAdvertPlanRequest request, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.selectPlan(request, advertiserAuthenticationForQuote(request.quoteRef()));
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAdvertQuotePlanSelectionResponseData> getQuotePlanSelection(Long quoteRef, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.getQuotePlanSelection(quoteRef, advertiserAuthenticationForQuote(quoteRef));
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<ValidateDiscountCodeResponseData> validateDiscountCode(ValidateDiscountCodeRequest request, UUID advertiserId, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.validateDiscountCode(request, advertiserAuthentication(advertiserId));
    }

    @Transactional
    public LankaspotResponse<Boolean> checkPaymentStatus(String orderId, Authentication authentication) {
        try {
            validateAdmin(authentication);
            PaymentRegistry paymentRegistry = paymentRegistryRepository.findByOrderId(orderId)
                    .orElseThrow(() -> new PaymentRegistryEntryNotFoundException(orderId));
            if (paymentRegistry.getPaymentMethod() == PaymentMethod.BANK_TRANSFER) {
                boolean acceptable = adminBankTransferService.checkStatus(orderId, authentication).getData();
                if (paymentRegistry.getStatus() == PaymentRegistryStatus.SUCCESS) {
                    UUID advertiserId = adQuoteRepository.findById(paymentRegistry.getQuoteRef())
                            .map(AdQuote::getAdvertiserId)
                            .orElseThrow(() -> new QuoteNotFoundException(paymentRegistry.getQuoteRef()));
                    notificationProducer.publish(new NotificationEventBody(createNotificationFromOrder(orderId, authentication), advertiserId));
                }
                return LankaspotResponse.success(acceptable, "Payment status checked successfully");
            }
            UUID advertiserId = paymentRegistryRepository.findByOrderId(orderId)
                    .map(registry -> adQuoteRepository.findById(registry.getQuoteRef())
                            .map(AdQuote::getAdvertiserId)
                            .orElseThrow(() -> new QuoteNotFoundException(registry.getQuoteRef())))
                    .orElseThrow(() -> new PaymentRegistryEntryNotFoundException(orderId));

            boolean isSuccess =  paymentRegistryRepository.existsByOrderIdAndStatus(orderId, PaymentRegistryStatus.SUCCESS);

            if(isSuccess) {
                notificationProducer.publish(
                        new NotificationEventBody(createNotificationFromOrder(orderId,authentication), advertiserId)
                );
            }
            return LankaspotResponse.success(
                    isSuccess,
                    "Payment status checked successfully"
            );
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAllAdvertisementSummaryResponse> getAllAdvertisements(UUID advertiserId, int page, int size, Authentication authentication) {
        validateAdmin(authentication);
        return advertiserService.getAllAdvertisements(advertiserAuthentication(advertiserId), page, size);
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<GetAdvertisementDTOWithReviewerComment> getAdvertisement(String advertisementRef, Authentication authentication) {
        validateAdmin(authentication);
        UUID advertisementUuid = UUID.fromString(advertisementRef);
        UUID advertiserId = advertisementRepository.findByAdvertisementRef(advertisementUuid)
                .map(advertisement -> UUID.fromString(advertisement.getAdvertiser().getKeycloakUserId()))
                .orElseThrow(() -> new AdvertisementNotFoundException(advertisementRef));
        return advertiserService.getAdvertisementByRef(advertisementRef, advertiserAuthentication(advertiserId));
    }

    @Transactional
    public LankaspotResponse<AdminBankTransferPaymentResponseData> registerPayment(CheckoutRequest request, Authentication authentication) {
        validateAdmin(authentication);
        return adminBankTransferService.register(request, authentication);
    }

    @Transactional
    public LankaspotResponse<AdminBankTransferPaymentResponseData> uploadPaymentReceipt(String orderId, BigDecimal paidAmount, MultipartFile receipt, Authentication authentication) {
        validateAdmin(authentication);
        return adminBankTransferService.uploadReceipt(orderId, paidAmount, receipt, authentication);
    }

    public void publishCacheInvalidationToKafka(CacheInvalidationBody body){
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        cacheInvalidationProducer.publish(body);
                    }
                }
        );
    }

    /**
     * Private functions
     *
     */

    private boolean validateAdmin(Authentication authentication) {
        Optional<User> adminUser = userRepository.findByKeycloakUserId(authentication.getName());
        //check if the user exists and is active
        if(adminUser.isEmpty() || !adminUser.get().isActive()) {
            throw new IllegalStateException("Admin user not found or inactive keycloakUserId: " + authentication.getName());
        }
        return true;
    }

    private CustomerDetails getCustomerDetailsFromQuoteRef(Long quoteRef) {
        return adQuoteRepository.findById(quoteRef)
                .map(AdQuote::getAdvertiserId)
                .flatMap(advertiserId -> userRepository.findByKeycloakUserId(advertiserId.toString()))
                .map(user -> {
                    List<String> customerPhoneNumbers = contactRepository
                            .findByUser_Id(user.getId())
                            .stream()
                            .map(Contact::getPhoneNumber)
                            .toList();
                    return new CustomerDetails(
                            user.getDisplayName(),
                            user.getEmail(),
                            customerPhoneNumbers
                    );
                })
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));
    }

    private UUID getAdvertiserIdFromQuoteRef(Long quoteRef) {
        return adQuoteRepository.findById(quoteRef)
                .map(AdQuote::getAdvertiserId)
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));
    }


    private UUID createKeycloakAdvertiserAccountIfNotCreated(String username, String email) {
        //first check if the user already exists in Keycloak
        String accessToken = keycloakAdminAuthService.authenticate().accessToken();
        if(accessToken == null || accessToken.isEmpty()) {
            throw new IllegalStateException("Failed to obtain Keycloak access token.");
        }

        Optional<KeycloakUserResponse> existingKeycloakUser = keycloakAdminAuthService.findKeycloakUser(username, accessToken);

        if(existingKeycloakUser.isPresent()) {
            log.info("Keycloak user already exists in Keycloak: username={}, email={}", username, email);
            log.info("checking if the user exists in the database...");

            Optional<User> existingDbUser = userRepository.findByKeycloakUserId(existingKeycloakUser.get().id().toString());

            if (existingDbUser.isPresent()) {
                log.info("Keycloak user already exists in database: keycloakUserId={}, email={}", existingDbUser.get().getKeycloakUserId(), existingDbUser.get().getEmail());
                return UUID.fromString(existingDbUser.get().getKeycloakUserId());
            } else {
                log.info("Keycloak user does not exist in database, creating a new user record: keycloakUserId={}, email={}", existingKeycloakUser.get().id().toString(), email);
                User user = new User();
                user.setKeycloakUserId(existingKeycloakUser.get().id().toString());
                user.setEmail(email);
                userRepository.save(user);
                log.info("Keycloak user record created in database: keycloakUserId={}, email={}", user.getKeycloakUserId(), user.getEmail());
                return UUID.fromString(user.getKeycloakUserId());
            }

        }




        // Implementation for creating an advertiser in Keycloak
        CreateKeycloakUserRequest request = new CreateKeycloakUserRequest(
                email,
                email,
                true,
                true,
                List.of(
                        new KeycloakCredential(
                                "password",
                                "123",
                                true
                        )
                )
        );



        ResponseEntity<Void> response = restClientFactory
                .getClient(RestClientType.KEYCLOAK)
                .post()
                .uri("/admin/realms/{realm}/users", keycloakAdminProperties.getRealm())
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();

        if (response.getStatusCode() != HttpStatus.CREATED) {
            throw new IllegalStateException(
                    "Failed to create Keycloak user. Status: "
                            + response.getStatusCode()
            );
        }

        URI location = response.getHeaders().getLocation();

        if (location == null) {
            throw new IllegalStateException(
                    "Keycloak user was created but Location header was not returned."
            );
        }

        String path = location.getPath();
        String keycloakUserId = path.substring(path.lastIndexOf('/') + 1);

        // create the USER
        User user = new User();
        user.setKeycloakUserId(keycloakUserId);
        user.setEmail(email);
        userRepository.save(user);
        return UUID.fromString(user.getKeycloakUserId());
    }

    private void createContactIfNotExist(String advertiserId, List<String> phoneNumbers) {
        log.info("Creating new Customer Contacts for advertiserId={}, phoneNumbers={}", advertiserId, phoneNumbers);
        if (phoneNumbers == null || phoneNumbers.isEmpty()) {
            return;
        }

        User user = userRepository.findByKeycloakUserId(advertiserId)
                .orElseThrow(() -> new UserNotFoundException("Advertiser not found"));

        Set<String> existingPhoneNumbers = contactRepository
                .findByUser_KeycloakUserIdAndStatus(advertiserId, ContactStatus.VERIFIED)
                .stream()
                .map(Contact::getPhoneNumber)
                .collect(Collectors.toSet());

        List<Contact> newContacts = phoneNumbers.stream()
                .filter(Objects::nonNull)
                .distinct()
                .filter(phoneNumber -> !existingPhoneNumbers.contains(phoneNumber))
                .map(phoneNumber -> {
                    Contact contact = new Contact();
                    contact.setUser(user);
                    contact.setPhoneNumber(phoneNumber);
                    return contact;
                })
                .toList();

        if (!newContacts.isEmpty()) {
            contactRepository.saveAll(newContacts);
            log.info("Created new Customer Contacts for advertiserId={}, newPhoneNumbers={}", advertiserId, newContacts.stream().map(Contact::getPhoneNumber).toList());
        }else{
            log.info("No new Customer Contacts to create for advertiserId={}", advertiserId);
        }

    }

    private void completeAmendment(AdQuote quote, Authentication authentication){
        try{
            //update quote status to AMENDED
            quote.setStatus(AdQuoteStatus.AMENDED);
            adQuoteRepository.save(quote);

            User advertiser = userRepository.findByKeycloakUserId(authentication.getName())
                    .orElseThrow(() -> new UserNotFoundException("Advertiser not found"));

            // create an audit log
            auditLogService.record(advertiser, "AMENDMENT_COMPLETED", "AD_QUOTE", quote.getId(), null, quote);

            //get the advertisement associated with the quote
            Advertisement advertisement = advertisementRepository.findByAdvertisementRef(quote.getAdvertisementRef())
                    .orElseThrow(() -> new AdvertisementNotFoundException(quote.getAdvertisementRef().toString()));
            advertisement.setStatus(AdvertisementStatus.PENDING_REVIEW);
            advertisementRepository.save(advertisement);
            liveAdCardService.upsert(advertisement, quote);

            // enqueue the advertisement for the resubmit queue
            reviewerQueueService.enqueueAdvertisementFromResubmitQueue(advertisement);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }


    }

    private DiscountCode findApplicableDiscount(String code, String keycloakUserId) {
        DiscountCode discount = discountCodeRepository.findByCode(code)
                // Exact comparison on purpose: the database collation may be case-insensitive.
                .filter(d -> d.getCode().equals(code))
                .orElseThrow(() -> new DiscountCodeNotValidException(
                        getRequiredProperty("DISCOUNT_INVALID_MESSAGE")
                ));

        LocalDateTime now = LocalDateTime.now();

        boolean usable = discount.isActive()
                && !discount.getValidFrom().isAfter(now)
                && (discount.getValidUntil() == null || discount.getValidUntil().isAfter(now))
                && (discount.getMaxUses() == null || discount.getUsedCount() < discount.getMaxUses());

        if (!usable) {
            throw new DiscountCodeNotValidException(
                    getRequiredProperty("DISCOUNT_INVALID_MESSAGE")
            );
        }

        if (discountCodeUsageRepository.existsByDiscountCode_IdAndUser_KeycloakUserId(discount.getId(), keycloakUserId)) {
            throw new DiscountCodeNotValidException(
                    getRequiredProperty("DISCOUNT_ALREADY_USED_MESSAGE")
            );
        }

        return discount;
    }

    private String getRequiredProperty(String key) {
        String value = propertyService.getValue(key);

        if (value == null || value.isBlank()) {
            log.warn("Required application property returned null or blank: key={}", key);
            throw new InternalServerException("Required application property is missing: " + key);
        }

        return value.trim();
    }

    private int getRequiredPositiveIntProperty(String key) {
        String value = getRequiredProperty(key);

        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) {
                log.warn("Application property must be a positive integer: key={}, value={}", key, value);
                throw new InternalServerException("Invalid application property: " + key);
            }
            return parsed;
        } catch (NumberFormatException e) {
            log.warn("Application property is not an integer: key={}, value={}", key, value);
            throw new InternalServerException("Invalid application property: " + key);
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Create / update                                                        */
    /* ---------------------------------------------------------------------- */

    private List<AdvertisementTier> resolveTiers(List<Long> tierIds) {
        if (tierIds.isEmpty()) {
            return List.of();
        }

        Map<Long, AdvertisementTier> found = advertisementTierRepository
                .findByIdInAndActiveTrue(tierIds).stream()
                .collect(Collectors.toMap(AdvertisementTier::getId, t -> t));

        for (Long id : tierIds) {
            if (!found.containsKey(id)) {
                throw new TierNotAvailableException(id);
            }
        }

        return tierIds.stream().map(found::get).toList();
    }

    private Long createQuote(
            SaveAdminPropertyInfoRequest request,
            UUID advertiserId,
            Category category,
            City city,
            List<ResolvedFeature> features,
            PropertyLocationConsentService.Consent locationConsent
    ) {
        UUID advertisementRef = UUID.randomUUID();
        String title = request.getTitle().trim();

        AdQuote quote = new AdQuote();
        quote.setAdvertisementRef(advertisementRef);
        quote.setVersion(1);
        quote.setAdvertiserId(advertiserId);
        quote.setCategory(category);
        quote.setTitle(title);
        quote.setDistanceToNearestLandmarkInKm(request.getDistanceToNearestLandmarkInKm());
        quote.setFunctionalGroup(request.getFunctionalGroup() != null ? functionalGroupRepository.findById(request.getFunctionalGroup().id()).orElse(null) : null);
        quote.setSlug(createSlug(title, advertisementRef));
        quote.setDescription(blankToNull(request.getDescription()));
        quote.setPrice(request.getPrice());
        quote.setCity(city); // the district is derived from the city
        quote.setTown(request.getTown().trim());
        quote.completeStep(1);
        quote.setNearestLandmark(request.getNearestLandmark().trim());
        quote.setAddress(blankToNull(request.getAddress()));
        quote.setLatitude(request.getLatitude());
        quote.setLongitude(request.getLongitude());
        quote.setPropertyLocationConsent(request.isPropertyLocationConsent());
        quote.setPropertyLocationConsentText(locationConsent == null ? null : locationConsent.message());
        quote.setPropertyLocationConsentVersion(locationConsent == null ? null : locationConsent.version());
        quote.setStatus(AdQuoteStatus.IN_COMPLETE);
        quote.setSource(AdSource.ADMIN);
        features.forEach(f -> quote.getFeatures().add(new AdQuoteFeature(quote, f.feature(), f.value())));

        AdQuote saved = adQuoteRepository.save(quote); // cascades the AdQuoteFeature rows

        log.info("Created property info: quoteId={}, ref={}, version={}, advertiserId={}",
                saved.getId(), saved.getAdvertisementRef(), saved.getVersion(), advertiserId);
        return saved.getId();
    }

    /**
     * Updates the quote in place with explicit SQL (AdQuote's columns are not updatable through the
     * entity), increments the version, and replaces its selected features.
     */
    private Long updateQuote(
            AdQuote existing,
            SavePropertyInfoRequest request,
            Category category,
            City city,
            List<ResolvedFeature> features,
            PropertyLocationConsentService.Consent locationConsent
    ) {
        Long quoteId = existing.getId();
        int expectedVersion = existing.getVersion();
        String title = request.getTitle().trim();

        int updated = adQuoteUpdateRepository.updatePropertyInfo(
                quoteId,
                expectedVersion,
                EDITABLE_STATUSES.stream().map(Enum::name).toList(),
                category.getId(),
                title,
                createSlug(title, existing.getAdvertisementRef()),
                blankToNull(request.getDescription()),
                request.getPrice(),
                city.getId(),
                request.getTown().trim(),
                request.getNearestLandmark().trim(),
                request.getDistanceToNearestLandmarkInKm(),
                blankToNull(request.getAddress()),
                request.getLatitude(),
                request.getLongitude(),
                request.isPropertyLocationConsent(),
                locationConsent == null ? null : locationConsent.message(),
                locationConsent == null ? null : locationConsent.version());
        if (updated != 1) {
            // Edited elsewhere (version moved on) or purchased since we loaded it.
            throw new QuoteOutdatedException(quoteId);
        }

        adQuoteUpdateRepository.deleteFeatures(quoteId);
        features.forEach(f -> adQuoteUpdateRepository.insertFeature(quoteId, f.feature().getId(), f.value()));

        log.info("Updated property info: quoteId={}, ref={}, newVersion={}, featureCount={}",
                quoteId, existing.getAdvertisementRef(), expectedVersion + 1, features.size());
        return quoteId;
    }

    private Long amendUpdateQuote(
            AdQuote existing,
            SavePropertyInfoRequest request,
            Category category,
            City city,
            List<ResolvedFeature> features,
            PropertyLocationConsentService.Consent locationConsent
    ) {
        Long quoteId = existing.getId();
        int expectedVersion = existing.getVersion();
        String title = request.getTitle().trim();

        int updated = adQuoteUpdateRepository.updatePropertyInfo(
                quoteId,
                expectedVersion,
                AMENDABLE_STATUSES.stream().map(Enum::name).toList(),
                category.getId(),
                title,
                createSlug(title, existing.getAdvertisementRef()),
                blankToNull(request.getDescription()),
                request.getPrice(),
                city.getId(),
                request.getTown().trim(),
                request.getNearestLandmark().trim(),
                request.getDistanceToNearestLandmarkInKm(),
                blankToNull(request.getAddress()),
                request.getLatitude(),
                request.getLongitude(),
                request.isPropertyLocationConsent(),
                locationConsent == null ? null : locationConsent.message(),
                locationConsent == null ? null : locationConsent.version());
        if (updated != 1) {
            // Edited elsewhere (version moved on) or purchased since we loaded it.
            throw new QuoteOutdatedException(quoteId);
        }

        adQuoteUpdateRepository.deleteFeatures(quoteId);
        features.forEach(f -> adQuoteUpdateRepository.insertFeature(quoteId, f.feature().getId(), f.value()));

        log.info("Updated property info: quoteId={}, ref={}, newVersion={}, featureCount={}",
                quoteId, existing.getAdvertisementRef(), expectedVersion + 1, features.size());
        return quoteId;
    }

    private PropertyLocationConsentService.Consent resolveLocationConsent(boolean consentGiven) {
        return consentGiven ? propertyLocationConsentService.latestConsent() : null;
    }


    /** Loads the quote being updated and checks that it belongs to the caller and is not purchased yet. */
    private AdQuote loadEditableQuote(Long quoteRef, UUID advertiserId) {AdQuote quote = adQuoteRepository.findById(quoteRef)
            .filter(q -> Objects.equals(q.getAdvertiserId(), advertiserId))
            .orElseThrow(() -> new QuoteNotFoundException(quoteRef));

        if (!EDITABLE_STATUSES.contains(quote.getStatus())) {
            throw new QuoteNotEditableException(quoteRef, String.valueOf(quote.getStatus()));
        }

        log.info("Update accepted: quoteRef={}, status={}, currentVersion={}",
                quote.getId(), quote.getStatus(), quote.getVersion());
        return quote;
    }

    private AdQuote loadAmendableQuote(Long quoteRef, UUID advertiserId) {
        AdQuote quote = adQuoteRepository.findById(quoteRef)
                .filter(q -> Objects.equals(q.getAdvertiserId(), advertiserId))
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));

        if (!AMENDABLE_STATUSES.contains(quote.getStatus())) {
            throw new QuoteNotAmendableException(quoteRef, String.valueOf(quote.getStatus()));
        }
        else if(quote.getReviewerApprovalStatus() != ReviewerApprovalStatus.REJECTED) {
            throw new ReviewerAlreadyAcceptedThisAmendStepException(quoteRef, String.valueOf(quote.getReviewerApprovalStatus()));
        }

        log.info("Amendment accepted: quoteRef={}, status={}, currentVersion={}",
                quote.getId(), quote.getStatus(), quote.getVersion());
        return quote;
    }

    /* ---------------------------------------------------------------------- */
    /* Features                                                               */
    /* ---------------------------------------------------------------------- */

    private record ResolvedFeature(Feature feature, String value) {}

    private List<ResolvedFeature> resolveFeatures(Category category, List<SavePropertyInfoRequest.FeatureSelection> selections) {

        if (selections == null || selections.isEmpty()) {
            log.info("No features selected");
            return List.of();
        }

        Set<Long> ids = new HashSet<>();
        for (SavePropertyInfoRequest.FeatureSelection selection : selections) {
            if (!ids.add(selection.getFeatureId())) {
                throw new DuplicateFeatureException(selection.getFeatureId());
            }
        }

        Map<Long, Feature> found = featureRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Feature::getId, f -> f));
        Set<Long> allowed = category.getFeatures().stream()
                .map(Feature::getId)
                .collect(Collectors.toSet());
        log.info("Feature lookup: requested={}, found={}, allowedForCategory={} (categoryId={})",
                ids.size(), found.size(), allowed.size(), category.getId());

        List<ResolvedFeature> resolved = new ArrayList<>();
        for (SavePropertyInfoRequest.FeatureSelection selection : selections) {
            Feature feature = found.get(selection.getFeatureId());
            if (feature == null || !feature.isActive() || !allowed.contains(feature.getId())) {
                throw new FeatureNotAvailableException(selection.getFeatureId(), category.getId());
            }
            resolved.add(new ResolvedFeature(feature, normalizeValue(feature, selection.getValue())));
        }
        return resolved;
    }

    /** Applies the feature's valueType: NONE stores null, NUMBER a positive number, TEXT non-blank text. */
    private String normalizeValue(Feature feature, String raw) {
        String value = raw == null ? "" : raw.trim();
        FeatureValueType type = feature.getValueType() == null ? FeatureValueType.NONE : feature.getValueType();

        return switch (type) {
            case NONE -> {
                if (!value.isEmpty()) {
                    throw new InvalidFeatureValueException(feature.getName(), "does not take a value");
                }
                yield null;
            }
            case NUMBER -> {
                if (value.isEmpty()) {
                    throw new InvalidFeatureValueException(feature.getName(), "needs a value");
                }
                BigDecimal number;
                try {
                    number = new BigDecimal(value);
                } catch (NumberFormatException e) {
                    throw new InvalidFeatureValueException(feature.getName(), "must be a number");
                }
                if (number.signum() < 0) {
                    throw new InvalidFeatureValueException(feature.getName(), "must not be a negative number");
                }
                String plain = number.stripTrailingZeros().toPlainString();
                int maxLength = getRequiredPositiveIntProperty("FEATURE_VALUE_MAX_LENGTH");
                if (plain.length() > maxLength) {
                    throw new InvalidFeatureValueException(feature.getName(), "is too large");
                }
                yield plain;
            }
            case TEXT -> {
                if (value.isEmpty()) {
                    throw new InvalidFeatureValueException(feature.getName(), "needs a value");
                }
                yield value;
            }
        };
    }

    /* ---------------------------------------------------------------------- */
    /* Helpers                                                                */
    /* ---------------------------------------------------------------------- */

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String createSlug(String title, UUID advertisementRef) {
        String normalized = title.trim().toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return (normalized.isEmpty() ? "property" : normalized) + "-" + advertisementRef;
    }

    private Notification createNotificationFromOrder(String orderId, Authentication authentication) {
        Notification notification = new Notification();
        notification.setTitle(NotificationConstants.AD_PURCHASED_SUCCESSFULLY_TITLE);
        notification.setDescription(NotificationConstants.AD_PURCHASED_SUCCESSFULLY_DESCRIPTION);
        notification.setRecipientId(utilService.resolveUUID(authentication));
        notification.setRecipientRole(Role.ADVERTISER);
        notification.setRedirectTo(NotificationConstants.AD_PURCHASED_SUCCESSFULLY_REDIRECT_TO + orderId);
        notification.setType(NotificationType.CREATE_ADVERTISEMENT_PURCHASED_SUCCESSFULLY);

        //get quoteRef from order
        PaymentRegistry paymentRegistry = paymentRegistryRepository.findByOrderId(orderId).orElse(null);
        if(paymentRegistry == null) {
            throw new AdvertisementNotFoundException(orderId);
        }
        AdQuote quote = adQuoteRepository.findById(paymentRegistry.getQuoteRef()).orElse(null);
        if(quote == null) {
            throw new QuoteNotFoundException(paymentRegistry.getQuoteRef());
        }
        String coverUrl = adQuoteMediaRepository
                .findAllByQuoteId(paymentRegistry.getQuoteRef())
                .stream()
                .filter(AdQuoteMedia::isPrimary)
                .map(AdQuoteMedia::getUrl)
                .findFirst()
                .orElse(null);

        notification.setImageUrl(coverUrl);

        return notification;

    }

    private Authentication advertiserAuthenticationForQuote(Long quoteRef) {
        AdQuote quote = adQuoteRepository.findById(quoteRef)
                .orElseThrow(() -> new QuoteNotFoundException(quoteRef));
        return advertiserAuthentication(quote.getAdvertiserId());
    }

    private Authentication advertiserAuthentication(UUID advertiserId) {
        return new UsernamePasswordAuthenticationToken(
                advertiserId.toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))
        );
    }


}
