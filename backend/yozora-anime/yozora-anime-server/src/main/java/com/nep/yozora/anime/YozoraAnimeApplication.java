package com.nep.yozora.anime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.nep.yozora.anime.config.properties.AnimeCacheProperties;

@SpringBootApplication
@EnableConfigurationProperties(AnimeCacheProperties.class)
public class YozoraAnimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraAnimeApplication.class, args);
    }
}
