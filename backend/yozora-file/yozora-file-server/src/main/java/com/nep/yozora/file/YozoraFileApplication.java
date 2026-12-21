package com.nep.yozora.file;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.config.properties.FileRemoteImportProperties;

@EnableScheduling
@SpringBootApplication
@EnableConfigurationProperties({ FileJobProperties.class, FileRemoteImportProperties.class })
public class YozoraFileApplication {

    public static void main(String[] args) {
        SpringApplication.run(YozoraFileApplication.class, args);
    }
}
