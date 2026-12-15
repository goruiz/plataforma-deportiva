package com.platform.backend.modules.billing.infrastructure.providers;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.models.CheckoutRequest;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;
import com.platform.backend.modules.billing.domain.providers.PaymentProvider;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Payphone's redirect button (https://docs.payphone.app/boton-de-pago-por-redireccion).
 * <ol>
 *   <li>{@code Prepare} with the amount in cents answers where the buyer pays (a page of Payphone, never an iframe).</li>
 *   <li>Payphone sends the buyer back to the {@code responseUrl} with {@code id} and {@code clientTransactionId}.</li>
 *   <li>{@code V2/Confirm} with those two says if it was approved. It must be called within 5 minutes of the payment:
 *       after that Payphone reverses it by itself.</li>
 * </ol>
 * Answers are read as plain maps so an extra field on Payphone's side never breaks the payment.
 */
@Component
public class PayphonePaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(PayphonePaymentProvider.class);

    private static final String PREPARE_PATH = "/api/button/Prepare";
    private static final String CONFIRM_PATH = "/api/button/V2/Confirm";
    /** The statusCode Payphone answers for an approved transaction (2 is cancelled). */
    private static final int APPROVED_STATUS_CODE = 3;
    private static final String LANGUAGE = "es";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);
    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT = new ParameterizedTypeReference<>() {};

    private final BillingProperties.Payphone settings;
    private final RestClient restClient;

    public PayphonePaymentProvider(BillingProperties properties) {
        this.settings = properties.payphone();
        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder()
                .baseUrl(settings.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + settings.token())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public PaymentProviderType type() {
        return PaymentProviderType.PAYPHONE;
    }

    @Override
    public PaymentCheckout prepare(CheckoutRequest request) {
        Map<String, Object> answer = post(PREPARE_PATH, prepareBody(request));
        String checkoutUrl = textOf(answer.get("payWithCard"));
        if (checkoutUrl == null) {
            checkoutUrl = textOf(answer.get("payWithPayPhone"));
        }
        if (checkoutUrl == null) {
            log.error("Payphone answered Prepare without a payment address: {}", answer);
            throw providerUnavailable();
        }
        return new PaymentCheckout(textOf(answer.get("paymentId")), checkoutUrl);
    }

    @Override
    public PaymentConfirmation confirm(String providerTransactionId, String clientTransactionId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", parseTransactionId(providerTransactionId));
        body.put("clientTxId", clientTransactionId);
        Map<String, Object> answer = post(CONFIRM_PATH, body);
        boolean approved = intOf(answer.get("statusCode")) == APPROVED_STATUS_CODE;
        return new PaymentConfirmation(approved, intOf(answer.get("amount")),
                textOf(answer.get("transactionId")) != null ? textOf(answer.get("transactionId")) : providerTransactionId,
                textOf(answer.get("message")));
    }

    /** The whole amount has no taxes: Payphone wants it also as {@code amountWithoutTax} and the parts must add up. */
    private Map<String, Object> prepareBody(CheckoutRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", request.amountCents());
        body.put("amountWithoutTax", request.amountCents());
        body.put("currency", request.currency());
        body.put("clientTransactionId", request.clientTransactionId());
        body.put("reference", request.reference());
        body.put("storeId", settings.storeId());
        body.put("responseUrl", request.responseUrl());
        body.put("cancellationUrl", request.cancellationUrl());
        body.put("lang", LANGUAGE);
        return body;
    }

    private Map<String, Object> post(String path, Map<String, Object> body) {
        try {
            Map<String, Object> answer = restClient.post().uri(path).body(body).retrieve().body(JSON_OBJECT);
            if (answer == null) {
                throw providerUnavailable();
            }
            return answer;
        } catch (RestClientException exception) {
            // The detail (Payphone's error code and message) is for the log; the client only gets a stable code.
            log.error("Payphone {} failed: {}", path, exception.getMessage());
            throw providerUnavailable();
        }
    }

    private long parseTransactionId(String providerTransactionId) {
        try {
            return Long.parseLong(providerTransactionId);
        } catch (NumberFormatException exception) {
            throw providerUnavailable();
        }
    }

    private static String textOf(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static int intOf(Object value) {
        return value instanceof Number number ? number.intValue() : -1;
    }

    private static IllegalStateException providerUnavailable() {
        return new IllegalStateException(BillingError.PAYMENT_PROVIDER_UNAVAILABLE.name());
    }
}
