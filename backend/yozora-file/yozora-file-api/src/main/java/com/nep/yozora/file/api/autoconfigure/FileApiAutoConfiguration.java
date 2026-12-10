package com.nep.yozora.file.api.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.context.annotation.Bean;

import com.nep.yozora.file.api.client.FileInternalClient;
import com.nep.yozora.file.api.helper.FileAssetHelper;

@AutoConfiguration(after = FeignAutoConfiguration.class)
public class FileApiAutoConfiguration {

    @Bean
    @ConditionalOnBean(FileInternalClient.class)
    @ConditionalOnMissingBean
    FileAssetHelper fileAssetHelper(FileInternalClient fileInternalClient) {
        return new FileAssetHelper(fileInternalClient);
    }
}
