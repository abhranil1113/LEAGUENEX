package com.leaguenex.expansion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.expansion.application.ExpansionService;
import com.leaguenex.expansion.application.RazorpayPaymentService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class ExpansionServiceTest {

    @Test
    void razorpayVerifySignatureAcceptsValidHmacAndRejectsInvalid() throws Exception {
        String secret = "test_razorpay_secret_key";
        RazorpayPaymentService service = new RazorpayPaymentService("rzp_test_123", secret);

        String orderId = "order_abc";
        String paymentId = "pay_xyz";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }

        assertDoesNotThrow(() -> service.verifySignature(orderId, paymentId, hex.toString()));
        assertThrows(BusinessRuleException.class, () -> service.verifySignature(orderId, paymentId, "bad_sig"));
    }

    @Test
    void bookTicketsRejectsNonPositiveQuantity() {
        ExpansionService service = new ExpansionService(
                mock(JdbcTemplate.class), mock(ScopedAccessService.class), new RazorpayPaymentService("", ""));
        assertThrows(BusinessRuleException.class, () -> service.bookTickets(
                mock(Authentication.class),
                UUID.randomUUID(),
                Map.of("categoryId", UUID.randomUUID().toString(), "quantity", 0)));
    }
}
