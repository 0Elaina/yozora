package com.nep.yozora.interaction;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.interaction.danmaku.config.InteractionDanmakuProperties;
import com.nep.yozora.interaction.watch.config.InteractionWatchProperties;
import com.nep.yozora.user.api.client.UserInternalClient;

@EnableScheduling
@SpringBootApplication
@EnableFeignClients(basePackageClasses = {AnimeInternalClient.class, UserInternalClient.class})
@EnableConfigurationProperties({InteractionWatchProperties.class, InteractionDanmakuProperties.class})
public class YozoraInteractionApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraInteractionApplication.class, args);
    }
}
