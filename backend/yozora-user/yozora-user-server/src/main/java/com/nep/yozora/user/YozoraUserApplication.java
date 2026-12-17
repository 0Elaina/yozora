package com.nep.yozora.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.nep.yozora.file.api.client.FileInternalClient;

@EnableScheduling
@SpringBootApplication
@EnableFeignClients(basePackageClasses = FileInternalClient.class)
public class YozoraUserApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraUserApplication.class, args);
    }
}
