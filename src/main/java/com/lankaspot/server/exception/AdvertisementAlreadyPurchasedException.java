package com.lankaspot.server.exception;

import org.springframework.http.HttpStatus;

public class AdvertisementAlreadyPurchasedException extends LankaspotException {
    public static final String CODE = "ADVERTISEMENT_ALREADY_PURCHASED";

    public AdvertisementAlreadyPurchasedException(String quoteRef) {
        super(HttpStatus.NOT_FOUND, CODE, "Advertisement already purchased. (quoteRef=" + quoteRef + ")");
    }
}
