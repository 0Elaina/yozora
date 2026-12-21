package com.nep.yozora.search;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.interaction.api.client.InteractionInternalClient;
import com.nep.yozora.search.config.properties.SearchIndexProperties;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.config.properties.SearchScoringProperties;

@SpringBootApplication
@EnableFeignClients(basePackageClasses = { AnimeInternalClient.class, InteractionInternalClient.class })
@EnableConfigurationProperties({
        SearchIndexProperties.class,
        SearchScoringProperties.class,
        SearchRankingProperties.class
})
public class YozoraSearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraSearchApplication.class, args);
    }
}
