package com.nep.yozora.anime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.common.config.properties.AnimeVideoProperties;
import com.nep.yozora.file.api.client.FileInternalClient;

@SpringBootApplication
@EnableScheduling
@EnableFeignClients(basePackageClasses = FileInternalClient.class)
@EnableConfigurationProperties({
        AnimeCacheProperties.class,
        AnimeVideoProperties.class,
        AnimeSyncProperties.class
})
public class YozoraAnimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraAnimeApplication.class, args);
    }
}
