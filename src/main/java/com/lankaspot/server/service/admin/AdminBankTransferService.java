package com.lankaspot.server.service.admin;

import com.lankaspot.server.dto.admin.payment.AdminBankTransferPaymentResponseData;
import com.lankaspot.server.dto.admin.payment.CheckoutRequest;
import com.lankaspot.server.dto.admin.payment.StoredPaymentReceipt;
import com.lankaspot.server.enums.EmailEventType;
import com.lankaspot.server.event.model.EmailSending.EmailEventBody;
import com.lankaspot.server.event.model.cacheInvalidation.CacheInvalidationBody;
import com.lankaspot.server.dto.advertiser.payment.PayhereCheckoutRequest;
import com.lankaspot.server.enums.*;
import com.lankaspot.server.exception.PaymentAlreadyCompletedException;
import com.lankaspot.server.exception.PaymentRegistryEntryNotFoundException;
import com.lankaspot.server.exception.QuoteNotFoundException;
import com.lankaspot.server.model.*;
import com.lankaspot.server.repository.*;
import com.lankaspot.server.response.LankaspotResponse;
import com.lankaspot.server.service.*;
import com.lankaspot.server.service.reviewer.ReviewerQueueService;
import com.lankaspot.server.service.kafka.EmailSendingProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminBankTransferService {
    public static final String LAUNCH_SWITCH = "ADMIN_BANK_TRANSFER_FULFILLMENT_BEFORE_RECEIPT";
    private static final String REF_PAYMENT_REGISTRY = "PAYMENT_REGISTRY";
    private static final String ACC_BANK = "BANK_TRANSFER_CLEARING";
    private static final String ACC_DISCOUNT = "DISCOUNT_GIVEN";
    private static final String ACC_UNEARNED = "UNEARNED_AD_REVENUE";
    private static final String DEMO_BANK_NAME = "LankaSpot Business Bank (sample)";
    private static final String DEMO_ACCOUNT_NAME = "LankaSpot (Pvt) Ltd (sample)";
    private static final String DEMO_ACCOUNT_NUMBER = "0000000000 (sample)";
    private static final String DEMO_BRANCH = "Colombo (sample)";
    private static final String DEMO_WHATSAPP_NUMBER = "+94 70 000 0000 (sample)";
    private static final Set<AdQuoteStatus> EDITABLE = EnumSet.of(AdQuoteStatus.IN_COMPLETE, AdQuoteStatus.COMPLETE);

    private final AdQuoteRepository quoteRepository;
    private final AdQuoteSubscriptionPlanRepository quotePlanRepository;
    private final AdQuoteTierRepository quoteTierRepository;
    private final PaymentRegistryRepository registryRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final InvoiceRepository invoiceRepository;
    private final AdvertisementRepository advertisementRepository;
    private final AdvertisementTierAssignmentRepository tierAssignmentRepository;
    private final AdPolicyRepository policyRepository;
    private final EntityMappingRepository entityMappingRepository;
    private final SubscriptionPlanRepository planRepository;
    private final AdvertisementTierRepository tierRepository;
    private final UserRepository userRepository;
    private final ContactRepository contactRepository;
    private final LedgerAccountRepository ledgerAccountRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final PropertyService propertyService;
    private final DiscountCodeService discountCodeService;
    private final DiscountCodeRepository discountCodeRepository;
    private final FeaturedAdService featuredAdService;
    private final TopAdService topAdService;
    private final ReviewerQueueService reviewerQueueService;
    private final AssetUploaderService assetUploaderService;
    private final AdvertiserService advertiserService;
    private final EmailSendingProducer emailSendingProducer;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    @Value("${lankaspot.frontend.base-url}")
    private String baseUrl;

    @Transactional
    public LankaspotResponse<AdminBankTransferPaymentResponseData> register(CheckoutRequest request, Authentication authentication) {
        requireAdmin(authentication);
        Long quoteRef = Objects.requireNonNull(request.quoteRef(), "quoteRef is required");
        AdQuote quote = quoteRepository.findByIdForUpdate(quoteRef).orElseThrow(() -> new QuoteNotFoundException(quoteRef));
        Optional<PaymentRegistry> previous = registryRepository.findFirstByQuoteRefAndPayerIdOrderByCreatedAtDesc(quoteRef, quote.getAdvertiserId());
        if (previous.isPresent()) {
            PaymentRegistry existing = previous.get();
            if (existing.getPaymentMethod() == PaymentMethod.BANK_TRANSFER) return LankaspotResponse.success(response(existing), "Bank transfer payment retrieved");
            throw new PaymentAlreadyCompletedException("A payment has already been registered for this quote");
        }
        if (!EDITABLE.contains(quote.getStatus()) || quote.getLastCompletedStep() < 4) {
            throw new IllegalArgumentException("Complete the quote and plan selection before registering payment");
        }

        SubscriptionPlan plan = quotePlanRepository.findByAdQuote_Id(quoteRef)
                .map(AdQuoteSubscriptionPlan::getSubscriptionPlan)
                .filter(p -> p.getStatus() == SubscriptionPlanStatus.ACTIVE)
                .orElseThrow(() -> new IllegalArgumentException("No active plan selected for this quote"));
        List<AdvertisementTier> tiers = quoteTierRepository.findByAdQuote_Id(quoteRef).stream()
                .map(AdQuoteTier::getAdvertisementTier).sorted(Comparator.comparing(AdvertisementTier::getId)).toList();
        if (tiers.stream().anyMatch(t -> !t.isActive())) throw new IllegalArgumentException("A selected advertisement tier is no longer active");
        featuredAdService.reserveForQuote(quote, FeaturedAdService.hasFeaturedTier(tiers));

        List<Map<String, Object>> lines = new ArrayList<>();
        lines.add(line("PLAN", plan.getId(), plan.getName(), plan.getPrice(), "Listing subscription"));
        tiers.forEach(t -> lines.add(line("ADD_ON", t.getId(), t.getName(), t.getPrice(), "Advertisement add-on")));
        BigDecimal subtotal = lines.stream().map(l -> (BigDecimal) l.get("amount")).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        Long discountId = null;
        String discountCode = null;
        BigDecimal discountPct = null;
        BigDecimal discountAmount = BigDecimal.ZERO.setScale(2);
        if (request.discountCode() != null && !request.discountCode().isBlank()) {
            DiscountCode discount = discountCodeService.findApplicableDiscount(request.discountCode().trim(), quote.getAdvertiserId().toString());
            discountId = discount.getId();
            discountCode = discount.getCode();
            discountPct = discount.getDiscountPercentage();
            discountAmount = subtotal.multiply(discountPct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        BigDecimal finalAmount = subtotal.subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);
        if (finalAmount.signum() <= 0) throw new IllegalArgumentException("This order has no payable amount");
        User payer = userRepository.findByKeycloakUserId(quote.getAdvertiserId().toString())
                .orElseThrow(() -> new IllegalStateException("Advertiser not found"));

        PaymentRegistry registry = new PaymentRegistry();
        registry.setOrderId("LS-BT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT));
        registry.setQuoteRef(quoteRef);
        registry.setPayerId(quote.getAdvertiserId());
        registry.setPlanId(plan.getId());
        registry.setLineItemsSnapshot(toJson(lines));
        registry.setSubtotal(subtotal);
        registry.setDiscountCodeId(discountId);
        registry.setDiscountCode(discountCode);
        registry.setDiscountPercentage(discountPct);
        registry.setDiscountAmount(discountAmount);
        registry.setFinalAmount(finalAmount);
        registry.setCurrency(plan.getCurrency());
        registry.setBillingName(Optional.ofNullable(payer.getDisplayName()).filter(s -> !s.isBlank()).orElse(payer.getEmail()));
        registry.setBillingEmail(payer.getEmail());
        registry.setListingTitle(quote.getTitle());
        registry.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        registry.setStatus(PaymentRegistryStatus.PENDING);
        registryRepository.save(registry);

        if (fulfillBeforeReceipt()) fulfill(registry, quote, payer, plan, tiers, LocalDateTime.now());
        return LankaspotResponse.success(response(registry), "Bank transfer payment registered");
    }

    @Transactional
    public LankaspotResponse<AdminBankTransferPaymentResponseData> uploadReceipt(String orderId, BigDecimal paidAmount, MultipartFile receipt, Authentication authentication) {
        User admin = requireAdmin(authentication);
        if (paidAmount == null || paidAmount.signum() <= 0) throw new IllegalArgumentException("paidAmount must be greater than zero");
        PaymentRegistry registry = registryRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new PaymentRegistryEntryNotFoundException(orderId));
        if (registry.getPaymentMethod() != PaymentMethod.BANK_TRANSFER) throw new IllegalArgumentException("Receipt upload is only supported for bank transfer orders");
        if (paidAmount.compareTo(registry.getFinalAmount()) != 0) throw new IllegalArgumentException("paidAmount must match the registered order total");
        if (registry.getStatus() == PaymentRegistryStatus.SUCCESS && registry.getPayment() != null && registry.getPayment().getReceiptPublicId() != null) {
            return LankaspotResponse.success(response(registry), "Receipt has already been uploaded");
        }

        StoredPaymentReceipt asset;
        try {
            asset = assetUploaderService.uploadPaymentReceipt(registry.getPayerId(), orderId, receipt);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store payment receipt", e);
        }

        User payer = userRepository.findByKeycloakUserId(registry.getPayerId().toString()).orElseThrow();
        AdQuote quote = quoteRepository.findByIdForUpdate(registry.getQuoteRef()).orElseThrow(() -> new QuoteNotFoundException(registry.getQuoteRef()));
        SubscriptionPlan plan = planRepository.findById(registry.getPlanId()).orElseThrow();
        List<AdvertisementTier> tiers = tiersFromSnapshot(registry.getLineItemsSnapshot());
        if (registry.getPayment() == null) fulfill(registry, quote, payer, plan, tiers, LocalDateTime.now());

        LocalDateTime now = LocalDateTime.now();
        Payment payment = registry.getPayment();
        payment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setFinalAmount(paidAmount);
        payment.setPaidAt(now);
        payment.setProviderReference(asset.publicId());
        payment.setReceiptPublicId(asset.publicId());
        payment.setReceiptResourceType(asset.resourceType());
        payment.setReceiptUploadedAt(now);
        payment.setReceiptUploadedBy(admin.getKeycloakUserId());
        payment.setReceiptPaidAmount(paidAmount);
        paymentRepository.save(payment);

        registry.setStatus(PaymentRegistryStatus.SUCCESS);
        registry.setPaidAt(now);
        registryRepository.save(registry);
        invoiceRepository.findByPaymentRegistry_Id(registry.getId()).ifPresent(invoice -> {
            invoice.setPayment(payment);
            invoice.setProviderReference(asset.publicId());
            invoice.setPaidAt(now);
            invoice.setTotalPaid(paidAmount);
        });

        PaymentTransaction ptx = new PaymentTransaction();
        ptx.setPayment(payment);
        ptx.setTransactionReference("BT-" + registry.getOrderId());
        ptx.setAmount(paidAmount);
        ptx.setTransactionStatus("SUCCESS");
        ptx.setResponseMessage("Bank transfer receipt uploaded by admin");
        ptx.setCreatedAt(now);
        paymentTransactionRepository.save(ptx);

        postLedger(registry, now);
        if (registry.getDiscountCodeId() != null) discountCodeService.consume(registry.getDiscountCodeId(), registry.getPayerId().toString(), payment);
        auditLogService.record(payer, "PAYMENT_SUCCESS", "PAYMENT", payment.getId(), null,
                Map.of("orderId", registry.getOrderId(), "paymentMethod", PaymentMethod.BANK_TRANSFER,
                        "paidAmount", paidAmount, "currency", registry.getCurrency()));
        auditLogService.record(payer, "PAYMENT_RECEIVED", REF_PAYMENT_REGISTRY, registry.getId(), null,
                Map.of("orderId", registry.getOrderId(), "subtotal", registry.getSubtotal(),
                        "discountAmount", registry.getDiscountAmount(), "finalAmount", paidAmount,
                        "currency", registry.getCurrency()));
        auditLogService.record(admin, "BANK_TRANSFER_RECEIPT_UPLOADED", "PAYMENT_REGISTRY", registry.getId(), null,
                Map.of("orderId", registry.getOrderId(), "paidAmount", paidAmount, "receiptPublicId", asset.publicId()));
        return LankaspotResponse.success(response(registry), "Payment receipt uploaded");
    }

    @Transactional(readOnly = true)
    public LankaspotResponse<Boolean> checkStatus(String orderId, Authentication authentication) {
        requireAdmin(authentication);
        PaymentRegistry registry = registryRepository.findByOrderId(orderId).orElseThrow(() -> new PaymentRegistryEntryNotFoundException(orderId));
        boolean acceptable = registry.getStatus() == PaymentRegistryStatus.SUCCESS || (fulfillBeforeReceipt() && registry.getStatus() == PaymentRegistryStatus.PENDING);
        return LankaspotResponse.success(acceptable, "Payment status checked successfully");
    }

    private void fulfill(PaymentRegistry registry, AdQuote quote, User payer, SubscriptionPlan plan, List<AdvertisementTier> tiers, LocalDateTime now) {
        if (registry.getPayment() != null) return;
        Advertisement ad = new Advertisement();
        ad.setAdvertiser(payer);
        ad.setAdvertisementRef(quote.getAdvertisementRef());
        ad.setCategory(quote.getCategory());
        ad.setTitle(quote.getTitle());
        ad.setSlug(buildSlug(quote.getTitle(), quote.getAdvertisementRef()));
        ad.setDescription(quote.getDescription());
        ad.setPrice(quote.getPrice());
        ad.setDistrict(quote.getCity().getDistrict().getName());
        ad.setCity(quote.getCity().getName());
        ad.setTown(quote.getTown());
        ad.setAddress(quote.getAddress());
        ad.setStatus(AdvertisementStatus.PENDING_REVIEW);
        ad.setExpiresAt(expiryFor(plan.getBillingPeriod(), now));
        ad = advertisementRepository.save(ad);
        for (AdvertisementTier tier : tiers) {
            AdvertisementTierAssignment assignment = new AdvertisementTierAssignment();
            assignment.setAdvertisement(ad);
            assignment.setTier(tier);
            assignment.setStartsAt(now);
            assignment.setExpiresAt(now.plusDays(tier.getDurationDays()));
            tierAssignmentRepository.save(assignment);
        }
        AdvertisementTier policyTier = tiers.stream().max(Comparator.comparing(AdvertisementTier::getPrice)).orElse(null);
        AdPolicy policy = new AdPolicy();
        policy.setPrice(registry.getSubtotal());
        policy.setCurrency(registry.getCurrency());
        policy.setDiscountAmount(registry.getDiscountAmount());
        policy.setTier(policyTier);
        policy.setSource(AdSource.USER);
        policy.setStatus(AdPolicyStatus.PENDING_REVIEW);
        policy.setAdvertisement(ad);
        policy.setExpiresAt(ad.getExpiresAt());
        policyRepository.save(policy);
        entityMappingRepository.save(new EntityMapping(quote, policy));
        quote.setStatus(AdQuoteStatus.PENDING_REVIEW);

        Payment payment = new Payment();
        payment.setAdvertisement(ad);
        payment.setPolicy(policy);
        payment.setPayer(payer);
        payment.setAmount(registry.getSubtotal());
        payment.setDiscountAmount(registry.getDiscountAmount());
        payment.setFinalAmount(registry.getFinalAmount());
        payment.setCurrency(registry.getCurrency());
        payment.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setExternalReference(registry.getOrderId());
        payment.setCreatedAt(now);
        payment = paymentRepository.save(payment);
        registry.setPayment(payment);
        registryRepository.save(registry);

        Invoice invoice = invoiceRepository.findByPaymentRegistry_Id(registry.getId()).orElse(null);
        if (invoice == null) invoice = issueInvoice(registry, quote, payer, ad, plan, tiers, now);
        publishPurchaseEmailAfterCommit(emailArguments(invoice, ad));
        for (AdvertisementTier tier : tiers) {
            if ("TOP_AD".equalsIgnoreCase(tier.getName())) topAdService.createLiveTopAd(ad);
            if (FeaturedAdService.isFeaturedTier(tier)) featuredAdService.activateForPurchase(ad, quote, tier);
        }
        quote.completeStep(5);
        reviewerQueueService.enqueueAdvertisementFromQueue(ad);
        advertiserService.publishCacheInvalidationToKafka(new CacheInvalidationBody(
                CacheInvalidationEventType.ADVERTISEMENT_CREATED,
                quote.getId(),
                registry.getPayerId(),
                quote.getCacheVersion()
        ));
        auditLogService.record(null, "POLICY_PENDING_REVIEW", "AD_POLICY", policy.getId(), null,
                Map.of("status", AdPolicyStatus.PENDING_REVIEW, "advertisementRef", ad.getAdvertisementRef().toString(), "quoteRef", registry.getQuoteRef()));
    }

    private Invoice issueInvoice(PaymentRegistry registry, AdQuote quote, User payer, Advertisement ad, SubscriptionPlan plan, List<AdvertisementTier> tiers, LocalDateTime now) {
        Invoice invoice = new Invoice();
        invoice.setPaymentRegistry(registry);
        invoice.setPayment(registry.getPayment());
        invoice.setAdvertisement(ad);
        invoice.setAdvertiserId(registry.getPayerId());
        invoice.setQuoteRef(registry.getQuoteRef());
        invoice.setOrderId(registry.getOrderId());
        invoice.setBillingName(Optional.ofNullable(payer.getDisplayName()).filter(s -> !s.isBlank()).orElse(payer.getEmail()));
        invoice.setBillingEmail(payer.getEmail());
        invoice.setBillingPhone(contactRepository.findByUser_Id(payer.getId()).stream().findFirst().map(Contact::getPhoneNumber).orElse(null));
        invoice.setListingTitle(quote.getTitle());
        invoice.setCurrency(registry.getCurrency());
        invoice.setSubtotal(registry.getSubtotal());
        invoice.setDiscountAmount(registry.getDiscountAmount());
        invoice.setTotalPaid(registry.getFinalAmount());
        invoice.setPaidAt(now);
        if (registry.getDiscountCodeId() != null) discountCodeRepository.findById(registry.getDiscountCodeId()).ifPresent(dc -> invoice.setDiscountCode(dc.getCode()));
        if (registry.getDiscountAmount().signum() > 0 && registry.getSubtotal().signum() > 0) {
            invoice.setDiscountPercentage(registry.getDiscountAmount().multiply(BigDecimal.valueOf(100)).divide(registry.getSubtotal(), 2, RoundingMode.HALF_UP));
        }
        InvoiceLine planLine = new InvoiceLine();
        planLine.setKind(InvoiceLineKind.PLAN);
        planLine.setReferenceId(plan.getId());
        planLine.setName(plan.getName());
        planLine.setDetail("Advertisement subscription");
        planLine.setAmount(plan.getPrice());
        invoice.addLine(planLine);
        for (AdvertisementTier tier : tiers) {
            InvoiceLine line = new InvoiceLine();
            line.setKind(InvoiceLineKind.ADD_ON);
            line.setReferenceId(tier.getId());
            line.setName(tier.getName());
            line.setDetail("Advertisement add-on");
            line.setAmount(tier.getPrice());
            invoice.addLine(line);
        }
        invoiceRepository.save(invoice);
        invoice.setInvoiceNumber(String.format("LS-INV-%d-%06d", now.getYear(), invoice.getId()));
        return invoice;
    }

    private void postLedger(PaymentRegistry registry, LocalDateTime now) {
        if (ledgerTransactionRepository.existsByReferenceTypeAndReferenceId(REF_PAYMENT_REGISTRY, registry.getId())) return;
        LedgerTransaction tx = new LedgerTransaction();
        tx.setTransactionType("AD_PURCHASE");
        tx.setReferenceType(REF_PAYMENT_REGISTRY);
        tx.setReferenceId(registry.getId());
        tx.setPolicy(registry.getPayment().getPolicy());
        tx.setDescription("Bank transfer order " + registry.getOrderId());
        tx.setCreatedAt(now);
        ledgerTransactionRepository.save(tx);
        ledgerEntry(tx, ACC_BANK, LedgerEntryType.DEBIT, registry.getFinalAmount());
        if (registry.getDiscountAmount().signum() > 0) ledgerEntry(tx, ACC_DISCOUNT, LedgerEntryType.DEBIT, registry.getDiscountAmount());
        ledgerEntry(tx, ACC_UNEARNED, LedgerEntryType.CREDIT, registry.getSubtotal());
    }

    private Map<String, Object> emailArguments(Invoice invoice, Advertisement advertisement) {
        Map<String, Object> invoiceData = new HashMap<>();
        invoiceData.put("billingName", invoice.getBillingName());
        invoiceData.put("listingTitle", invoice.getListingTitle());
        invoiceData.put("quoteRef", invoice.getQuoteRef());
        invoiceData.put("invoiceNumber", invoice.getInvoiceNumber());
        invoiceData.put("currency", invoice.getCurrency());
        invoiceData.put("amountToBePaid", invoice.getTotalPaid());
        invoiceData.put("advertisementRef", advertisement.getAdvertisementRef());
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("invoice", invoiceData);
        args.put("advertUrl", baseUrl + "/listings/" + advertisement.getAdvertisementRef());
        args.put("invoiceUrl", invoice.getDownloadUrl());
        args.put("bankDetails", Map.of(
                "bankName", DEMO_BANK_NAME,
                "accountName", DEMO_ACCOUNT_NAME,
                "accountNumber", DEMO_ACCOUNT_NUMBER,
                "branch", DEMO_BRANCH
        ));
        args.put("receiptWhatsappNumber", DEMO_WHATSAPP_NUMBER);
        return args;
    }

    private void publishPurchaseEmailAfterCommit(Map<String, Object> emailArgs) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                Object invoiceValue = emailArgs.get("invoice");
                UUID advertisementRef = null;
                if (invoiceValue instanceof Map<?, ?> invoiceData && invoiceData.get("advertisementRef") instanceof UUID ref) {
                    advertisementRef = ref;
                }
                emailSendingProducer.publish(new EmailEventBody(EmailEventType.ADVERTISEMENT_CREATED_BY_ADMIN, advertisementRef, emailArgs));
            }
        });
    }

    private void ledgerEntry(LedgerTransaction tx, String code, LedgerEntryType type, BigDecimal amount) {
        LedgerAccount account = ledgerAccountRepository.findByCodeAndActiveTrue(code).orElseThrow(() -> new IllegalStateException("Ledger account missing: " + code));
        LedgerEntry entry = new LedgerEntry();
        entry.setTransaction(tx);
        entry.setAccount(account);
        entry.setEntryType(type);
        entry.setAmount(amount);
        ledgerEntryRepository.save(entry);
    }

    private User requireAdmin(Authentication authentication) {
        User admin = userRepository.findByKeycloakUserId(authentication.getName()).filter(User::isActive)
                .orElseThrow(() -> new IllegalStateException("Admin user not found or inactive"));
        if (!authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_SUPER_ADMIN"))) {
            throw new IllegalStateException("Administrator role required");
        }
        return admin;
    }

    private boolean fulfillBeforeReceipt() {
        String configured = propertyService.getValue(LAUNCH_SWITCH);
        return configured == null || Set.of("ON", "TRUE", "1", "ENABLE", "ENABLED").contains(configured.trim().toUpperCase(Locale.ROOT));
    }

    private AdminBankTransferPaymentResponseData response(PaymentRegistry registry) {
        String invoiceNumber = invoiceRepository.findByPaymentRegistry_Id(registry.getId()).map(Invoice::getInvoiceNumber).orElse(null);
        return new AdminBankTransferPaymentResponseData(registry.getOrderId(), registry.getStatus().name(), invoiceNumber, registry.getFinalAmount());
    }

    private String toJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private List<AdvertisementTier> tiersFromSnapshot(String json) {
        try {
            List<Map<String, Object>> lines = objectMapper.readValue(json, new TypeReference<>() {});
            List<Long> ids = lines.stream().filter(l -> "ADD_ON".equals(l.get("kind"))).map(l -> ((Number) l.get("id")).longValue()).toList();
            return ids.isEmpty() ? List.of() : tierRepository.findAllById(ids);
        } catch (JacksonException e) {
            throw new IllegalStateException("Corrupt line item snapshot", e);
        }
    }

    private static Map<String, Object> line(String kind, Long id, String name, BigDecimal amount, String detail) {
        return Map.of("kind", kind, "id", id, "name", name, "amount", amount, "detail", detail);
    }

    private static LocalDateTime expiryFor(BillingPeriod period, LocalDateTime from) {
        return switch (period) { case MONTHLY -> from.plusMonths(1); case SIX_MONTHS -> from.plusMonths(6); case YEARLY -> from.plusYears(1); };
    }

    private static String buildSlug(String title, UUID ref) {
        String base = Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("[^\\p{ASCII}]", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return (base.isEmpty() ? "ad" : base) + "-" + ref.toString().substring(0, 8);
    }
}
