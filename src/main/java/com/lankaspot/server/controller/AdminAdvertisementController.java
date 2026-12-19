package com.lankaspot.server.controller;

import com.lankaspot.server.dto.admin.GetCustomerByEmailResponseData;
import com.lankaspot.server.dto.admin.SaveAdminPropertyInfoRequest;
import com.lankaspot.server.dto.admin.payment.CheckoutRequest;
import com.lankaspot.server.dto.admin.quote.GetAdminQuoteWithMediaResponseData;
import com.lankaspot.server.dto.admin.quote.GetAdminResumeQuoteResponseData;
import com.lankaspot.server.dto.advertiser.advertisement.GetAdvertisementDTOWithReviewerComment;
import com.lankaspot.server.dto.advertiser.advertisement.GetAllAdvertisementSummaryResponse;
import com.lankaspot.server.dto.advertiser.discount.ValidateDiscountCodeRequest;
import com.lankaspot.server.dto.advertiser.discount.ValidateDiscountCodeResponseData;
import com.lankaspot.server.dto.advertiser.payment.PayhereCheckoutRequest;
import com.lankaspot.server.dto.admin.payment.AdminBankTransferPaymentResponseData;
import com.lankaspot.server.dto.admin.payment.AdminPaymentReceiptUploadRequest;
import com.lankaspot.server.dto.advertiser.retrieve.GetCurrentAdvertiserContact;
import com.lankaspot.server.dto.advertiser.retrieve.GetQuoteWithMediaResponseData;
import com.lankaspot.server.dto.advertiser.retrieve.GetResumeQuoteResponseData;
import com.lankaspot.server.dto.advertiser.review.GetReviewQuoteByUserResponseData;
import com.lankaspot.server.dto.advertiser.review.ReviewQuoteByUserRequestDTO;
import com.lankaspot.server.dto.advertiser.savePropertyInfo.SaveAdvertPropertyInfoResponseData;
import com.lankaspot.server.dto.advertiser.savePropertyInfo.SavePropertyInfoRequest;
import com.lankaspot.server.dto.advertiser.subscription.*;
import com.lankaspot.server.dto.advertiser.uploads.RemoveAdvertMediaResponseData;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaRequest;
import com.lankaspot.server.dto.advertiser.uploads.SetPrimaryAdvertMediaResponseData;
import com.lankaspot.server.dto.advertiser.uploads.UploadAdvertMediaResponseData;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.admin.AdminAmendFlowService;
import com.lankaspot.server.service.admin.AdminCreateFlowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Slf4j
public class AdminAdvertisementController {
    private final AdminCreateFlowService adminCreateFlowService;
    private final AdminAmendFlowService adminAmendFlowService;

    @GetMapping("/get-customer-by-email")
    public ResponseEntity<LankaspotResponse<GetCustomerByEmailResponseData>> getCustomerByEmail(@RequestParam String email, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getCustomerByEmail(email, authentication));
    }

    @PostMapping("/save-property-info")
    public ResponseEntity<LankaspotResponse<SaveAdvertPropertyInfoResponseData>> savePropertyInfo(@Valid @RequestBody SaveAdminPropertyInfoRequest request, Authentication authentication) {
        log.info("Saving property info for advertiser: {}", authentication.getName());
        return ResponseEntity.ok(adminCreateFlowService.savePropertyInfo(request, authentication));
    }

    @PostMapping(value = "/upload-media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LankaspotResponse<UploadAdvertMediaResponseData>> uploadMedia(@RequestParam("quoteRef") Long quoteRef, @RequestParam("primaryIndex") Integer primaryIndex, @RequestPart("photos") List<MultipartFile> photos, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.uploadMedia(quoteRef, primaryIndex, photos, authentication));
    }

    @DeleteMapping("/remove-media")
    public ResponseEntity<LankaspotResponse<RemoveAdvertMediaResponseData>> removeMedia(@RequestParam Long quoteRef, @RequestParam Long mediaId, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.removeMedia(quoteRef, mediaId, authentication));
    }

    @PatchMapping("/media/change-primary")
    public ResponseEntity<LankaspotResponse<SetPrimaryAdvertMediaResponseData>> setPrimaryMedia(@Valid @RequestBody SetPrimaryAdvertMediaRequest request, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.setPrimaryMedia(request, authentication));
    }

    @GetMapping("/get-quote-with-media")
    public ResponseEntity<LankaspotResponse<GetAdminQuoteWithMediaResponseData>> getQuote(@RequestParam Long quoteRef, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getQuote(quoteRef, authentication));
    }

    @GetMapping("/get-current-advertiser-contacts")
    public LankaspotResponse<GetCurrentAdvertiserContact> getContacts(@RequestParam UUID advertiserId, Authentication authentication) {
        return adminCreateFlowService.getContacts(advertiserId, authentication);
    }

    @GetMapping("/get-resume-quote")
    public LankaspotResponse<GetAdminResumeQuoteResponseData> getResumeQuote(@RequestParam Long quoteRef, Authentication authentication) {
        return adminCreateFlowService.getResumeQuote(quoteRef, authentication);
    }

    @PostMapping("/review-quote")
    public ResponseEntity<LankaspotResponse<GetReviewQuoteByUserResponseData>> reviewQuote(@RequestBody ReviewQuoteByUserRequestDTO request, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.reviewQuote(request, authentication));
    }

    @GetMapping("/get-subscription-plans")
    public ResponseEntity<LankaspotResponse<GetSubscriptionPlansResponseData>> getSubscriptionPlans(Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getSubscriptionPlans(authentication));
    }

    @GetMapping("/get-advertisement-tiers")
    public ResponseEntity<LankaspotResponse<GetAdvertisementTiersResponseData>> getAdvertisementTiers(Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getAdvertisementTiers(authentication));
    }

    @GetMapping("/get-quote-plan-selection")
    public ResponseEntity<LankaspotResponse<GetAdvertQuotePlanSelectionResponseData>> getQuotePlanSelection(@RequestParam Long quoteRef, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getQuotePlanSelection(quoteRef, authentication));
    }

    @PostMapping("/plan")
    public ResponseEntity<LankaspotResponse<SelectAdvertPlanResponseData>> selectPlan(@Valid @RequestBody SelectAdvertPlanRequest request, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.selectPlan(request, authentication));
    }

    @PostMapping("/validate-discount-code")
    public ResponseEntity<LankaspotResponse<ValidateDiscountCodeResponseData>> validateDiscountCode(@Valid @RequestBody ValidateDiscountCodeRequest request, @RequestParam UUID advertiserId, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.validateDiscountCode(request, advertiserId, authentication));
    }

    @PostMapping("/register-payment")
    public ResponseEntity<LankaspotResponse<AdminBankTransferPaymentResponseData>> registerPayment(@Valid @RequestBody CheckoutRequest request, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.registerPayment(request, authentication));
    }

    @GetMapping("/check-payment-status/{orderId}")
    public ResponseEntity<LankaspotResponse<Boolean>> checkPaymentStatus(@PathVariable String orderId, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.checkPaymentStatus(orderId, authentication));
    }

    @PostMapping(value = "/payment/{orderId}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LankaspotResponse<AdminBankTransferPaymentResponseData>> uploadPaymentReceipt(
            @PathVariable String orderId,
            @Valid @ModelAttribute AdminPaymentReceiptUploadRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(adminCreateFlowService.uploadPaymentReceipt(orderId, request.getPaidAmount(), request.getReceipt(), authentication));
    }

    @GetMapping("/get-all-advertisements")
    public ResponseEntity<LankaspotResponse<GetAllAdvertisementSummaryResponse>> getAllAdvertisements(@RequestParam UUID advertiserId, @RequestParam int page, @RequestParam int size, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getAllAdvertisements(advertiserId, page, size, authentication));
    }

    @GetMapping("/get-advertisement")
    public ResponseEntity<LankaspotResponse<GetAdvertisementDTOWithReviewerComment>> getAdvertisement(@RequestParam String advertisementRef, Authentication authentication) {
        return ResponseEntity.ok(adminCreateFlowService.getAdvertisement(advertisementRef, authentication));
    }

    @PostMapping("/amend-property-info")
    public ResponseEntity<LankaspotResponse<SaveAdvertPropertyInfoResponseData>> amendPropertyInfo(@Valid @RequestBody SavePropertyInfoRequest request, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendPropertyInfo(request, authentication));
    }

    @PostMapping(value = "/amend-upload-media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LankaspotResponse<UploadAdvertMediaResponseData>> amendUploadMedia(@RequestParam Long quoteRef, @RequestParam Integer primaryIndex, @RequestPart List<MultipartFile> photos, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendUploadMedia(quoteRef, primaryIndex, photos, authentication));
    }

    @PostMapping("/amend-review-quote")
    public ResponseEntity<LankaspotResponse<GetReviewQuoteByUserResponseData>> amendReviewQuote(@RequestBody ReviewQuoteByUserRequestDTO request, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendReviewQuote(request, authentication));
    }

    @DeleteMapping("/amend-remove-media")
    public ResponseEntity<LankaspotResponse<RemoveAdvertMediaResponseData>> amendRemoveMedia(@RequestParam Long quoteRef, @RequestParam Long mediaId, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendRemoveMedia(quoteRef, mediaId, authentication));
    }

    @PatchMapping("/media/amend-change-primary")
    public ResponseEntity<LankaspotResponse<SetPrimaryAdvertMediaResponseData>> amendSetPrimaryMedia(@Valid @RequestBody SetPrimaryAdvertMediaRequest request, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendSetPrimaryMedia(request, authentication));
    }

    @PatchMapping("/media/amend-set-all-media-primary-false")
    public ResponseEntity<LankaspotResponse<?>> amendSetAllMediaPrimaryFalse(@RequestParam Long quoteRef, Authentication authentication) {
        return ResponseEntity.ok(adminAmendFlowService.amendSetAllMediaPrimaryFalse(quoteRef, authentication));
    }
}
