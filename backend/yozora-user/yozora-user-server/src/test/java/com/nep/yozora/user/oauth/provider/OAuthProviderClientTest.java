package com.nep.yozora.user.oauth.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.oauth.support.OAuthPkceUtils;

class OAuthProviderClientTest {

    @Test
    void githubEmailSelectionPrefersVerifiedPrimaryAndIgnoresUnverified() {
        List<GitHubOAuthClient.GitHubEmailItem> emails = List.of(
                new GitHubOAuthClient.GitHubEmailItem("unverified@example.com", true, false),
                new GitHubOAuthClient.GitHubEmailItem("Secondary@Example.com", false, true),
                new GitHubOAuthClient.GitHubEmailItem("Primary@Example.com", true, true));

        assertThat(GitHubOAuthClient.selectVerifiedPrimaryEmail(emails)).isEqualTo("primary@example.com");

        List<GitHubOAuthClient.GitHubEmailItem> onlyUnverified = List.of(
                new GitHubOAuthClient.GitHubEmailItem("fake@example.com", true, false));
        assertThat(GitHubOAuthClient.selectVerifiedPrimaryEmail(onlyUnverified)).isNull();
    }

    @Test
    void googleEmailSelectionOnlyTrustsGmailGooglemailOrWorkspaceHostedDomain() {
        assertThat(GoogleOAuthClient.resolveTrustedEmail("Alice@Gmail.com", true, null))
                .isEqualTo("alice@gmail.com");
        assertThat(GoogleOAuthClient.resolveTrustedEmail("bob@googlemail.com", true, null))
                .isEqualTo("bob@googlemail.com");
        assertThat(GoogleOAuthClient.resolveTrustedEmail("ops@yozora.dev", true, "yozora.dev"))
                .isEqualTo("ops@yozora.dev");
        assertThat(GoogleOAuthClient.resolveTrustedEmail("external@qq.com", true, null))
                .isNull();
        assertThat(GoogleOAuthClient.resolveTrustedEmail("external@qq.com", true, "   "))
                .isNull();
        assertThat(GoogleOAuthClient.resolveTrustedEmail("alice@gmail.com", false, null))
                .isNull();
    }

    @Test
    void pkceAndAuthorizeUrlsContainExpectedParameters() {
        String verifier = OAuthPkceUtils.generateOpaqueToken();
        String challenge = OAuthPkceUtils.computeS256Challenge(verifier);
        assertThat(verifier).hasSize(43);
        assertThat(challenge).hasSize(43).isNotEqualTo(verifier);

        OAuthProperties props = new OAuthProperties(
                "http://web.localhost:5173/auth/oauth/callback",
                java.time.Duration.ofMinutes(5),
                java.time.Duration.ofSeconds(60),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(10),
                null,
                null,
                new OAuthProperties.ProviderConfig(true, "gh-id", "gh-sec", "http://localhost:8080/api/v1/auth/oauth/github/callback"),
                new OAuthProperties.ProviderConfig(true, "gg-id", "gg-sec", "http://localhost:8080/api/v1/auth/oauth/google/callback"));
        OAuthRestClientHolder holder = new OAuthRestClientHolder(props);
        try {
            GitHubOAuthClient github = new GitHubOAuthClient(holder);
            GoogleOAuthClient google = new GoogleOAuthClient(holder);

            String ghUrl = github.buildAuthorizeUrl(props.github(), "st-1", challenge);
            assertThat(ghUrl)
                    .startsWith("https://github.com/login/oauth/authorize?")
                    .contains("client_id=gh-id", "state=st-1", "code_challenge=" + challenge, "code_challenge_method=S256");

            String ggUrl = google.buildAuthorizeUrl(props.google(), "st-2", challenge);
            assertThat(ggUrl)
                    .startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                    .contains("client_id=gg-id", "state=st-2", "code_challenge=" + challenge, "response_type=code");
        } finally {
            holder.destroy();
        }
    }
}
