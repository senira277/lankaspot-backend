package com.lankaspot.server.controller;

import com.lankaspot.server.dto.admin.MainTree;
import com.lankaspot.server.dto.admin.DeadLetterEventResponseData;
import com.lankaspot.server.dto.admin.DeadLetterRetryResponseData;
import com.lankaspot.server.dto.keycloak.KeycloakTokenResponse;
import com.lankaspot.server.dto.location.GeoapifyGeocodingResponse;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.TopAdService;
import com.lankaspot.server.service.admin.AdminListingService;
import com.lankaspot.server.service.geocoding.GeocodingService;
import com.lankaspot.server.service.keycloak.KeycloakAdminAuthService;
import com.lankaspot.server.service.kafka.DeadLetterAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AdminListingService adminListingService;
    private final GeocodingService geocodingService;
    private final KeycloakAdminAuthService authService;
    private final DeadLetterAdminService deadLetterAdminService;


    @GetMapping("/send-email")
    public ResponseEntity<LankaspotResponse<Void>> sendEmail() {
        return ResponseEntity.ok(adminListingService.sendTestEmail());
    }

    @PostMapping("/cache-invalidate-advertisement")
    public ResponseEntity<LankaspotResponse<UUID>> invalidateAdvertisementCaches(@RequestParam UUID advertisementRef, @RequestParam(defaultValue = "true") boolean refresh) {
        return ResponseEntity.ok(adminListingService.invalidateAdvertisementCaches(advertisementRef, refresh));
    }

    @PostMapping("/cache-invalidate-all-advertisements")
    public ResponseEntity<LankaspotResponse<Void>> invalidateAllAdvertisementCaches() {
        return ResponseEntity.ok(adminListingService.invalidateAllAdvertisementCaches());
    }

    @PostMapping("/analytics/aggregate-now")
    public ResponseEntity<LankaspotResponse<Integer>> aggregateAnalyticsNow() {
        return ResponseEntity.ok(adminListingService.aggregateAnalyticsMetadataNow());
    }

    @PostMapping("/cache-advertisement")
    public ResponseEntity<LankaspotResponse<UUID>> cacheAdvertisement(@RequestParam UUID advertisementRef){
        return ResponseEntity.ok(adminListingService.cacheAdvertisement(advertisementRef));
    }

    @PostMapping("/location/autocomplete")
    public ResponseEntity<LankaspotResponse<GeoapifyGeocodingResponse>> autocomplete(@RequestParam String text) {
        return ResponseEntity.ok(geocodingService.autocomplete(text));
    }

    @PostMapping("/advertisement/add-to-top-ad")
    public ResponseEntity<LankaspotResponse<Void>> addAdvertisementToTopAd(@RequestParam UUID advertisementRef) {
        return ResponseEntity.ok(adminListingService.createTopAdIfApplied(advertisementRef));
    }

    @GetMapping("/token")
    public KeycloakTokenResponse getToken() {
        return authService.authenticate();
    }

    @GetMapping("/get-main-tree")
    public ResponseEntity<LankaspotResponse<MainTree>> getMainTree(@RequestParam Long quoteRef, Authentication authentication) {
        return ResponseEntity.ok(adminListingService.getMainTree(quoteRef, authentication));
    }

    @GetMapping("/dead-letter")
    public ResponseEntity<LankaspotResponse<DeadLetterEventResponseData>> getDeadLetterEvent(@RequestParam UUID id) {
        return ResponseEntity.ok(deadLetterAdminService.get(id));
    }

    @PostMapping("/dead-letter/retry")
    public ResponseEntity<LankaspotResponse<DeadLetterRetryResponseData>> retryDeadLetterEvent(@RequestParam UUID id) {
        return ResponseEntity.ok(deadLetterAdminService.retry(id));
    }

}
