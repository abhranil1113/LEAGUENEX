package com.leaguenex.expansion.application;

import com.leaguenex.common.exception.BusinessRuleException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Verifies Razorpay payment signatures using RAZORPAY_KEY and RAZORPAY_SECRET from environment.
 */
@Service
public class RazorpayPaymentService {

    private final String razorpayKey;
    private final String razorpaySecret;

    public RazorpayPaymentService(
            @Value("${leaguenex.payment.razorpay.key:}") String razorpayKey,
            @Value("${leaguenex.payment.razorpay.secret:}") String razorpaySecret
    ) {
        this.razorpayKey = razorpayKey;
        this.razorpaySecret = razorpaySecret;
    }

    public boolean isConfigured() {
        return razorpayKey != null && !razorpayKey.isBlank()
                && razorpaySecret != null && !razorpaySecret.isBlank();
    }

    public void verifySignature(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature) {
        if (!isConfigured()) {
            throw new BusinessRuleException("Razorpay payment gateway is not configured");
        }
        if (razorpayOrderId == null || razorpayPaymentId == null || razorpaySignature == null) {
            throw new BusinessRuleException("Missing Razorpay payment verification parameters");
        }
        try {
            String payload = razorpayOrderId + "|" + razorpayPaymentId;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(razorpaySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            if (!MessageDigest.isEqual(
                    hex.toString().getBytes(StandardCharsets.UTF_8),
                    razorpaySignature.getBytes(StandardCharsets.UTF_8))) {
                throw new BusinessRuleException("Invalid Razorpay payment signature");
            }
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Unable to verify Razorpay signature");
        }
    }
}
