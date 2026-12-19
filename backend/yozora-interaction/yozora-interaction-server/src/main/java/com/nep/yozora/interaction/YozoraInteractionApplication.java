package com.nep.yozora.interaction;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.interaction.watch.config.InteractionWatchProperties;

@SpringBootApplication
@EnableFeignClients(basePackageClasses = AnimeInternalClient.class)
@EnableConfigurationProperties(InteractionWatchProperties.class)
public class YozoraInteractionApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraInteractionApplication.class, args);
    }
}
