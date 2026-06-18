package kz.receiptcheck.config;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the Anthropic SDK client. The API key is resolved from
 * {@code claude.api-key} (which itself defaults to the {@code ANTHROPIC_API_KEY}
 * environment variable). When no key is configured the bean is still created so the
 * application boots and the fiscal (QR) path keeps working; transfer-receipt
 * extraction then fails at call time with a clear authentication error.
 */
@Configuration
public class AnthropicClientConfig {

    private static final Logger log = LoggerFactory.getLogger(AnthropicClientConfig.class);

    @Bean
    public AnthropicClient anthropicClient(ClaudeProperties properties) {
        String apiKey = resolveApiKey(properties);
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("No Claude API key configured (claude.api-key / ANTHROPIC_API_KEY). "
                    + "Transfer-receipt extraction will fail until one is provided.");
            apiKey = "missing-api-key";
        }
        return AnthropicOkHttpClient.builder().apiKey(apiKey).build();
    }

    private String resolveApiKey(ClaudeProperties properties) {
        if (properties.hasExplicitApiKey()) {
            return properties.apiKey();
        }
        return System.getenv("ANTHROPIC_API_KEY");
    }
}
