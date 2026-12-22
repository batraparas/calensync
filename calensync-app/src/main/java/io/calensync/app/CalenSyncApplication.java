package io.calensync.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "io.calensync")
public class CalenSyncApplication {

    public static void main(String[] args) {
        SpringApplication.run(CalenSyncApplication.class, args);
    }
}
