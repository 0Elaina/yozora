package com.nep.yozora.file;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class YozoraFileApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraFileApplication.class, args);
    }
}
