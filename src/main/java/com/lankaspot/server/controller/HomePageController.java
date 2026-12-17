package com.lankaspot.server.controller;

import com.lankaspot.server.dto.advertiser.subscription.GetAdvertisementTiersResponseData;
import com.lankaspot.server.dto.advertiser.subscription.GetSubscriptionPlansResponseData;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.AdvertiserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/homePage")
@RequiredArgsConstructor
@Slf4j
public class HomePageController {
    private final AdvertiserService advertiserService;

    @GetMapping("/get-subscription-plans")
    public ResponseEntity<LankaspotResponse<GetSubscriptionPlansResponseData>> getSubscriptionPlans() {
        log.info("Fetching subscription plans for home page");
        return ResponseEntity.ok(advertiserService.getSubscriptionPlans());
    }

    @GetMapping("/get-advertisement-tiers")
    public ResponseEntity<LankaspotResponse<GetAdvertisementTiersResponseData>> getAdvertisementTiers() {
        return ResponseEntity.ok(advertiserService.getAdvertisementTiers());
    }
}
