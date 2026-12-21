package com.nep.yozora.anime.sync.provider.bangumi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.anime.api.model.enums.AnimeRegion;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.constants.EpisodeConstants;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiEpisodePayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiSubjectPayload;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;

import tools.jackson.databind.json.JsonMapper;

class BangumiFieldMapperTest {

    // 使用 Jackson 3 默认严格模式验证真实 Bangumi JSON 载荷反序列化与字段提取
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void mapsSubjectPayloadUsingMainEpsOnlyInsteadOfTotalEpisodes() {
        String subjectJson = """
                {
                  "id": 400602,
                  "type": 2,
                  "name": "葬送のフリーレン",
                  "name_cn": "葬送的芙莉莲",
                  "summary": "精灵魔法使芙莉莲的旅程",
                  "date": "2023-09-29",
                  "platform": "TV",
                  "eps": 28,
                  "total_episodes": 40,
                  "images": {
                    "large": "https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg",
                    "common": "https://lain.bgm.tv/pic/cover/c/13/c5/400602_ZI8Y9.jpg"
                  },
                  "infobox": [
                    {"key": "别名", "value": [{"v": "Frieren: Beyond Journey's End"}, {"v": "葬送的芙莉莲"}]},
                    {"key": "动画制作", "value": "MADHOUSE"},
                    {"key": "放送星期", "value": "星期五"}
                  ],
                  "tags": [
                    {"name": "奇幻", "count": 3200},
                    {"name": "2023年10月", "count": 2100}
                  ]
                }
                """;

        BangumiSubjectPayload payload = jsonMapper.readValue(subjectJson, BangumiSubjectPayload.class);
        ExternalAnimeDetail detail = BangumiFieldMapper.toDetail(payload);

        assertThat(detail.externalId()).isEqualTo("400602");
        assertThat(detail.title()).isEqualTo("葬送的芙莉莲");
        assertThat(detail.originalTitle()).isEqualTo("葬送のフリーレン");
        assertThat(detail.aliases()).containsExactly("Frieren: Beyond Journey's End");
        assertThat(detail.studio()).isEqualTo("MADHOUSE");
        assertThat(detail.region()).isEqualTo(AnimeRegion.JAPAN);
        assertThat(detail.releaseDate()).isEqualTo(LocalDate.of(2023, 9, 29));
        assertThat(detail.releaseYear()).isEqualTo(2023);
        assertThat(detail.releaseSeason()).isEqualTo(AnimeSeason.SUMMER);
        assertThat(detail.broadcastWeekday()).isEqualTo(DayOfWeek.FRIDAY);
        // 仅采信正片 eps=28，不把含 SP/OP/ED 的 total_episodes=40 当正片总集数
        assertThat(detail.totalEpisodes()).isEqualTo(28);
        assertThat(detail.coverUrl()).isEqualTo("https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg");
    }

    @Test
    void mapsEpisodesWithinExistingBusinessConstraintsAndSortOrderBounds() {
        String longTitle = "超长标题".repeat(50);
        String longSummary = "超长简介".repeat(400);
        BangumiEpisodePayload main = new BangumiEpisodePayload(101L, 0, longTitle, longTitle, 1.0, 1.0, "2023-09-29", longSummary);
        BangumiEpisodePayload sp = new BangumiEpisodePayload(102L, 1, "SP1", "特别篇", 1.0, 0.0, "2023-10-06", null);
        BangumiEpisodePayload op = new BangumiEpisodePayload(103L, 2, "OP", "OP", 1.0, 0.0, "", null);
        BangumiEpisodePayload pv = new BangumiEpisodePayload(104L, 4, "PV1", "", 1.0, 0.0, "", null);

        ExternalEpisodeDetail mappedMain = BangumiFieldMapper.toEpisode(main);
        ExternalEpisodeDetail mappedSp = BangumiFieldMapper.toEpisode(sp);
        ExternalEpisodeDetail mappedOp = BangumiFieldMapper.toEpisode(op);
        ExternalEpisodeDetail mappedPv = BangumiFieldMapper.toEpisode(pv);

        assertThat(mappedOp).isNull();
        assertThat(mappedMain.episodeType()).isEqualTo(EpisodeType.MAIN);
        assertThat(mappedMain.title()).hasSize(EpisodeConstants.MAX_TITLE_LENGTH);
        assertThat(mappedMain.originalTitle()).hasSize(EpisodeConstants.MAX_ORIGINAL_TITLE_LENGTH);
        assertThat(mappedMain.summary()).hasSize(EpisodeConstants.MAX_SUMMARY_LENGTH);
        assertThat(mappedMain.sortOrder()).isBetween(EpisodeConstants.MIN_SORT_ORDER, EpisodeConstants.MAX_SORT_ORDER);
        assertThat(mappedSp.sortOrder()).isBetween(EpisodeConstants.SP_SORT_BASE, EpisodeConstants.MAX_SORT_ORDER);
        assertThat(mappedPv.sortOrder()).isBetween(EpisodeConstants.PV_SORT_BASE, EpisodeConstants.MAX_SORT_ORDER);
    }

    @Test
    void preservesAiringStatusWhenEpisodeSnapshotIsIncompleteAndFinishesWhenComplete() {
        LocalDate oldRelease = LocalDate.now().minusYears(2);

        // 分集未同步或超过单番上限未拉完时，保留既有 AIRING，绝不误判 FINISHED 终止追更
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(oldRelease, null, null, BroadcastStatus.AIRING))
                .isEqualTo(BroadcastStatus.AIRING);
        ExternalEpisodePage partialPage = new ExternalEpisodePage(List.of(), 2500, false);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(oldRelease, 2500, partialPage, BroadcastStatus.AIRING))
                .isEqualTo(BroadcastStatus.AIRING);

        // 未定档番剧（无首播日且空分集完整列表）首次导入判 UPCOMING，增量同步保留既有状态，不误判 AIRING
        ExternalEpisodePage emptyComplete = new ExternalEpisodePage(List.of(), 0, true);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(null, null, emptyComplete, null))
                .isEqualTo(BroadcastStatus.UPCOMING);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(null, null, emptyComplete, BroadcastStatus.UPCOMING))
                .isEqualTo(BroadcastStatus.UPCOMING);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(null, null, emptyComplete, BroadcastStatus.FINISHED))
                .isEqualTo(BroadcastStatus.FINISHED);

        // 拿到完整分页快照且全部正片已播时判定 FINISHED
        ExternalEpisodeDetail ep1 = ExternalEpisodeDetail.builder()
                .externalEpisodeId("3").episodeType(EpisodeType.MAIN).episodeNumber("1")
                .title("ep1").airDate(LocalDate.now().minusDays(20)).sortOrder(10).build();
        ExternalEpisodePage fullPage = new ExternalEpisodePage(List.of(ep1), 1, true);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(oldRelease, 1, fullPage, BroadcastStatus.AIRING))
                .isEqualTo(BroadcastStatus.FINISHED);
    }
}
