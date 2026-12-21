package com.nep.yozora.anime.sync.provider;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;

/**
 * 外部番剧数据源注册中心
 */
@Component
public class AnimeSourceProviderRegistry {

    private final Map<ExternalSource, AnimeSourceProvider> providers = new EnumMap<>(ExternalSource.class);

    public AnimeSourceProviderRegistry(List<AnimeSourceProvider> providerList) {
        for (AnimeSourceProvider provider : providerList) {
            providers.put(provider.source(), provider);
        }
    }

    public AnimeSourceProvider getRequired(ExternalSource source) {
        AnimeSourceProvider provider = source != null ? providers.get(source) : null;
        if (provider == null) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "不支持的外部数据源: " + source);
        }
        return provider;
    }
}
