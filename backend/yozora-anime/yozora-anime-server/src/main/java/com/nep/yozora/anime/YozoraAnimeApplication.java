package com.nep.yozora.anime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

import com.nep.yozora.anime.config.properties.AnimeCacheProperties;
import com.nep.yozora.file.api.client.FileInternalClient;

@SpringBootApplication
@EnableFeignClients(basePackageClasses = FileInternalClient.class)
@EnableConfigurationProperties(AnimeCacheProperties.class)
public class YozoraAnimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraAnimeApplication.class, args);
    }
}
