package com.nep.yozora.user.oauth.provider;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.oauth.model.OAuthProvider;

/**
 * OAuth 提供方注册表与启用态校验中心
 */
@Component
public class OAuthProviderRegistry {
    private final Map<OAuthProvider, OAuthProviderClient> clients;
    private final OAuthProperties properties;

    public OAuthProviderRegistry(List<OAuthProviderClient> providerClients, OAuthProperties properties) {
        Map<OAuthProvider, OAuthProviderClient> map = new EnumMap<>(OAuthProvider.class);
        for (OAuthProviderClient client : providerClients) {
            map.put(client.provider(), client);
        }
        this.clients = Map.copyOf(map);
        this.properties = properties;
    }

    /**
     * 获取已启用且配置完整的第三方平台列表
     */
    public List<OAuthProvider> listEnabledProviders() {
        return List.of(OAuthProvider.values()).stream()
                .filter(provider -> clients.containsKey(provider) && properties.provider(provider).isReady())
                .toList();
    }

    /**
     * 校验并获取已启用的 OAuth 提供方客户端与配置
     */
    public ResolvedProvider requireEnabled(OAuthProvider provider) {
        OAuthProviderClient client = clients.get(provider);
        if (client == null) {
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_NOT_SUPPORTED);
        }
        OAuthProperties.ProviderConfig config = properties.provider(provider);
        if (config == null || !config.isReady()) {
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_DISABLED);
        }
        return new ResolvedProvider(client, config);
    }

    public record ResolvedProvider(OAuthProviderClient client, OAuthProperties.ProviderConfig config) {
    }
}
