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
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiEpisodePayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiSubjectPayload;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;

import tools.jackson.databind.json.JsonMapper;

class BangumiFieldMapperTest {

    // 使用 Jackson 3 默认严格模式验证真实 Bangumi JSON 载荷反序列化与字段提取
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void mapsSubjectPayloadWithInfoboxAndTags() {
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
                  "total_episodes": 28,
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
        assertThat(detail.totalEpisodes()).isEqualTo(28);
        assertThat(detail.coverUrl()).isEqualTo("https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg");
    }

    @Test
    void mapsSupportedEpisodeTypesAndFiltersOpEd() {
        String episodesJson = """
                {
                  "total": 4,
                  "limit": 100,
                  "offset": 0,
                  "data": [
                    {"id": 101, "type": 0, "name": "冒険の終わり", "name_cn": "冒险的终点", "sort": 1.0, "ep": 1.0, "airdate": "2023-09-29"},
                    {"id": 102, "type": 1, "name": "SP1", "name_cn": "特别篇", "sort": 1.0, "ep": 0.0, "airdate": "2023-10-06"},
                    {"id": 103, "type": 2, "name": "勇者", "name_cn": "OP", "sort": 1.0, "ep": 0.0, "airdate": ""},
                    {"id": 104, "type": 4, "name": "PV1", "name_cn": "", "sort": 1.0, "ep": 0.0, "airdate": ""}
                  ]
                }
                """;

        BangumiEpisodePayload.BangumiEpisodePageResponse page = jsonMapper.readValue(
                episodesJson, BangumiEpisodePayload.BangumiEpisodePageResponse.class);
        List<ExternalEpisodeDetail> mapped = page.data().stream()
                .map(BangumiFieldMapper::toEpisode)
                .filter(item -> item != null)
                .toList();

        assertThat(mapped).hasSize(3);
        assertThat(mapped.get(0).episodeType()).isEqualTo(EpisodeType.MAIN);
        assertThat(mapped.get(0).episodeNumber()).isEqualTo("1");
        assertThat(mapped.get(0).title()).isEqualTo("冒险的终点");
        assertThat(mapped.get(1).episodeType()).isEqualTo(EpisodeType.SP);
        assertThat(mapped.get(2).episodeType()).isEqualTo(EpisodeType.PV);
        assertThat(mapped.get(2).title()).isEqualTo("PV1");
    }

    @Test
    void derivesUpcomingAiringAndFinishedBroadcastStatus() {
        LocalDate future = LocalDate.now().plusMonths(2);
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(future, 12, List.of()))
                .isEqualTo(BroadcastStatus.UPCOMING);

        LocalDate past = LocalDate.now().minusMonths(2);
        ExternalEpisodeDetail ep1 = ExternalEpisodeDetail.builder()
                .externalEpisodeId("1").episodeType(EpisodeType.MAIN).episodeNumber("1")
                .title("ep1").airDate(past).sortOrder(10).build();
        ExternalEpisodeDetail ep2 = ExternalEpisodeDetail.builder()
                .externalEpisodeId("2").episodeType(EpisodeType.MAIN).episodeNumber("2")
                .title("ep2").airDate(LocalDate.now().plusDays(7)).sortOrder(20).build();
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(past, 12, List.of(ep1, ep2)))
                .isEqualTo(BroadcastStatus.AIRING);

        ExternalEpisodeDetail finishedEp = ExternalEpisodeDetail.builder()
                .externalEpisodeId("3").episodeType(EpisodeType.MAIN).episodeNumber("1")
                .title("ep1").airDate(LocalDate.now().minusDays(20)).sortOrder(10).build();
        assertThat(BangumiFieldMapper.deriveBroadcastStatus(past, 1, List.of(finishedEp)))
                .isEqualTo(BroadcastStatus.FINISHED);
    }
}
