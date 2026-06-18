package kz.receiptcheck.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import kz.receiptcheck.config.AppValidationProperties;
import kz.receiptcheck.config.SecurityConfig;
import kz.receiptcheck.security.ApiKeyAuthFilter;
import kz.receiptcheck.security.ApiKeyProperties;
import kz.receiptcheck.service.ReceiptVerificationService;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReceiptController.class)
@Import({SecurityConfig.class, ReceiptControllerTest.TestConfig.class})
class ReceiptControllerTest {

    private static final String KEY = "test-key";

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ReceiptVerificationService verificationService;
    @MockBean
    private ReceiptFileResolver fileResolver;
    @MockBean
    private AppValidationProperties validationProperties;

    @TestConfiguration
    static class TestConfig {
        @Bean
        ApiKeyProperties apiKeyProperties() {
            return new ApiKeyProperties(List.of(KEY));
        }
    }

    private MockMultipartFile pdfPart() {
        return new MockMultipartFile("file", "receipt.pdf", "application/pdf", "%PDF-1.4".getBytes());
    }

    @Test
    void rejectsRequestWithoutApiKey() throws Exception {
        mvc.perform(multipart("/api/v1/receipts/verify").file(pdfPart()).param("userId", "u1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsRequestWithWrongApiKey() throws Exception {
        mvc.perform(multipart("/api/v1/receipts/verify")
                        .file(pdfPart())
                        .param("userId", "u1")
                        .header(ApiKeyAuthFilter.API_KEY_HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsValidMultipartRequest() throws Exception {
        when(fileResolver.fromMultipart(any())).thenReturn("%PDF".getBytes());
        when(validationProperties.defaultPrice()).thenReturn(new BigDecimal("1000"));
        when(validationProperties.defaultMaxAgeDays()).thenReturn(14);
        when(verificationService.verify(any())).thenReturn(
                VerifyReceiptResponse.builder(VerificationStatus.VALID)
                        .checkNumber("KKM1").amount(new BigDecimal("1000")).build());

        mvc.perform(multipart("/api/v1/receipts/verify")
                        .file(pdfPart())
                        .param("userId", "u1")
                        .header(ApiKeyAuthFilter.API_KEY_HEADER, KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.checkNumber").value("KKM1"));
    }

    @Test
    void returnsBadRequestWhenUserIdMissing() throws Exception {
        mvc.perform(multipart("/api/v1/receipts/verify")
                        .file(pdfPart())
                        .header(ApiKeyAuthFilter.API_KEY_HEADER, KEY))
                .andExpect(status().isBadRequest());
    }
}
