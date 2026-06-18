package kz.receiptcheck;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ReceiptCheckApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReceiptCheckApplication.class, args);
    }
}
