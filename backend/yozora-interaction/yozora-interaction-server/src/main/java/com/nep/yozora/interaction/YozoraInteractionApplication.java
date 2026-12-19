package com.nep.yozora.interaction;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

import com.nep.yozora.anime.api.client.AnimeInternalClient;

@SpringBootApplication
@EnableFeignClients(basePackageClasses = AnimeInternalClient.class)
public class YozoraInteractionApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraInteractionApplication.class, args);
    }
}
