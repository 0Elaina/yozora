package com.nep.yozora.user.oauth.provider;

import java.util.List;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.OAuthUserProfile;
import com.nep.yozora.user.utils.EmailUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * GitHub OAuth 2.0 客户端实现（仅采信 /user/emails 返回的 verified=true 邮箱）
 */
@Slf4j
@Component
public class GitHubOAuthClient implements OAuthProviderClient {
    private static final String AUTHORIZE_ENDPOINT = "https://github.com/login/oauth/authorize";
    private static final String TOKEN_ENDPOINT = "https://github.com/login/oauth/access_token";
    private static final String USER_ENDPOINT = "https://api.github.com/user";
    private static final String EMAILS_ENDPOINT = "https://api.github.com/user/emails";
    private static final String GITHUB_ACCEPT = "application/vnd.github+json";
    private static final String GITHUB_API_VERSION = "2022-11-28";

    private final RestClient restClient;

    public GitHubOAuthClient(OAuthRestClientHolder restClientHolder) {
        this.restClient = restClientHolder.restClient();
    }

    @Override
    public OAuthProvider provider() {
        return OAuthProvider.GITHUB;
    }

    @Override
    public String buildAuthorizeUrl(OAuthProperties.ProviderConfig config, String state, String codeChallenge) {
        return UriComponentsBuilder.fromUriString(AUTHORIZE_ENDPOINT)
                .queryParam("client_id", config.clientId().strip())
                .queryParam("redirect_uri", config.redirectUri().strip())
                .queryParam("scope", "read:user user:email")
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .encode()
                .toUriString();
    }

    @Override
    public OAuthUserProfile exchangeCodeForProfile(
            OAuthProperties.ProviderConfig config, String code, String codeVerifier) {
        String accessToken = exchangeAccessToken(config, code, codeVerifier);
        GitHubUserResponse user = fetchUser(accessToken);
        if (user == null || user.id() == null) {
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
        String verifiedEmail = fetchVerifiedEmail(accessToken);
        String login = StringUtils.hasText(user.login()) ? user.login().strip() : null;
        String nickname = StringUtils.hasText(user.name()) ? user.name().strip() : login;
        return new OAuthUserProfile(
                OAuthProvider.GITHUB,
                String.valueOf(user.id()),
                login,
                verifiedEmail,
                nickname);
    }

    private String exchangeAccessToken(OAuthProperties.ProviderConfig config, String code, String codeVerifier) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", config.clientId().strip());
        form.add("client_secret", config.clientSecret().strip());
        form.add("code", code);
        form.add("redirect_uri", config.redirectUri().strip());
        form.add("code_verifier", codeVerifier);

        try {
            GitHubTokenResponse response = restClient.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(GitHubTokenResponse.class);
            if (response == null || !StringUtils.hasText(response.accessToken())) {
                log.warn("GitHub OAuth 换取 access_token 未返回有效令牌: error={}",
                        response != null ? response.error() : "empty");
                throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
            }
            return response.accessToken().strip();
        } catch (RestClientException ex) {
            log.error("GitHub OAuth 换取 access_token 请求失败", ex);
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
    }

    private GitHubUserResponse fetchUser(String accessToken) {
        try {
            return restClient.get()
                    .uri(USER_ENDPOINT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_ACCEPT)
                    .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                    .retrieve()
                    .body(GitHubUserResponse.class);
        } catch (RestClientException ex) {
            log.error("GitHub OAuth 获取用户信息失败", ex);
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
    }

    private String fetchVerifiedEmail(String accessToken) {
        try {
            List<GitHubEmailItem> emails = restClient.get()
                    .uri(EMAILS_ENDPOINT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_ACCEPT)
                    .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return selectVerifiedPrimaryEmail(emails);
        } catch (RestClientException ex) {
            log.error("GitHub OAuth 获取已验证邮箱失败", ex);
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
    }

    static String selectVerifiedPrimaryEmail(List<GitHubEmailItem> emails) {
        if (emails == null || emails.isEmpty()) {
            return null;
        }
        String fallbackVerified = null;
        for (GitHubEmailItem item : emails) {
            if (item == null || !Boolean.TRUE.equals(item.verified()) || !StringUtils.hasText(item.email())) {
                continue;
            }
            String normalized = EmailUtils.normalize(item.email());
            if (Boolean.TRUE.equals(item.primary())) {
                return normalized;
            }
            if (fallbackVerified == null) {
                fallbackVerified = normalized;
            }
        }
        return fallbackVerified;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubTokenResponse(
            @JsonProperty("access_token") String accessToken,
            String error) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubUserResponse(
            Long id,
            String login,
            String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GitHubEmailItem(
            String email,
            Boolean primary,
            Boolean verified) {
    }
}
