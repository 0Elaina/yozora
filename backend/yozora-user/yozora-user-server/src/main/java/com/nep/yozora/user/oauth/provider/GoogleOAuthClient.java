package com.nep.yozora.user.oauth.provider;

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
 * Google OAuth 2.0 / OIDC 客户端实现（仅采信 Gmail/Googlemail 或带 Workspace hd 声明的已验证邮箱）
 */
@Slf4j
@Component
public class GoogleOAuthClient implements OAuthProviderClient {
    private static final String AUTHORIZE_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_ENDPOINT = "https://openidconnect.googleapis.com/v1/userinfo";

    private final RestClient restClient;

    public GoogleOAuthClient(OAuthRestClientHolder restClientHolder) {
        this.restClient = restClientHolder.restClient();
    }

    @Override
    public OAuthProvider provider() {
        return OAuthProvider.GOOGLE;
    }

    @Override
    public String buildAuthorizeUrl(OAuthProperties.ProviderConfig config, String state, String codeChallenge) {
        return UriComponentsBuilder.fromUriString(AUTHORIZE_ENDPOINT)
                .queryParam("client_id", config.clientId().strip())
                .queryParam("redirect_uri", config.redirectUri().strip())
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .queryParam("prompt", "select_account")
                .encode()
                .toUriString();
    }

    @Override
    public OAuthUserProfile exchangeCodeForProfile(
            OAuthProperties.ProviderConfig config, String code, String codeVerifier) {
        String accessToken = exchangeAccessToken(config, code, codeVerifier);
        GoogleUserInfoResponse userInfo = fetchUserInfo(accessToken);
        if (userInfo == null || !StringUtils.hasText(userInfo.sub())) {
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }

        String verifiedEmail = resolveTrustedEmail(userInfo.email(), userInfo.emailVerified(), userInfo.hd());
        String displayName = StringUtils.hasText(userInfo.name()) ? userInfo.name().strip() : null;
        String username = verifiedEmail != null ? verifiedEmail : displayName;
        String nickname = displayName != null ? displayName : EmailUtils.deriveNicknameFromEmail(verifiedEmail);

        return new OAuthUserProfile(
                OAuthProvider.GOOGLE,
                userInfo.sub().strip(),
                username,
                verifiedEmail,
                nickname);
    }

    /**
     * 仅采信 Google 能保证当前归属的邮箱：email_verified=true 且属于 Gmail/Googlemail 或携带 Workspace hd 声明
     */
    static String resolveTrustedEmail(String email, Boolean emailVerified, String hostedDomain) {
        if (!Boolean.TRUE.equals(emailVerified) || !StringUtils.hasText(email)) {
            return null;
        }
        String normalized = EmailUtils.normalize(email);
        boolean isGoogleHosted = normalized.endsWith("@gmail.com")
                || normalized.endsWith("@googlemail.com")
                || StringUtils.hasText(hostedDomain);
        return isGoogleHosted ? normalized : null;
    }

    private String exchangeAccessToken(OAuthProperties.ProviderConfig config, String code, String codeVerifier) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", config.clientId().strip());
        form.add("client_secret", config.clientSecret().strip());
        form.add("code", code);
        form.add("redirect_uri", config.redirectUri().strip());
        form.add("grant_type", "authorization_code");
        form.add("code_verifier", codeVerifier);

        try {
            GoogleTokenResponse response = restClient.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(GoogleTokenResponse.class);
            if (response == null || !StringUtils.hasText(response.accessToken())) {
                log.warn("Google OAuth 换取 access_token 未返回有效令牌");
                throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
            }
            return response.accessToken().strip();
        } catch (RestClientException ex) {
            log.error("Google OAuth 换取 access_token 请求失败", ex);
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
    }

    private GoogleUserInfoResponse fetchUserInfo(String accessToken) {
        try {
            return restClient.get()
                    .uri(USERINFO_ENDPOINT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(GoogleUserInfoResponse.class);
        } catch (RestClientException ex) {
            log.error("Google OAuth 获取用户信息失败", ex);
            throw new BusinessException(UserApiCode.OAUTH_EXCHANGE_FAILED);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoogleTokenResponse(
            @JsonProperty("access_token") String accessToken) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GoogleUserInfoResponse(
            String sub,
            String email,
            @JsonProperty("email_verified") Boolean emailVerified,
            String hd,
            String name) {
    }
}
