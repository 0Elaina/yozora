package com.nep.yozora.anime.sync.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.category.model.enums.CategoryStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.provider.model.ExternalTagItem;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.dto.BatchCreateTagsRequest;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;
import com.nep.yozora.anime.tag.model.vo.BatchCreateTagsVO;
import com.nep.yozora.anime.tag.service.TagService;
import com.nep.yozora.common.core.exception.BusinessException;

@ExtendWith(MockitoExtension.class)
class SyncTaxonomyResolverTest {

    @Mock
    private CategoryMapper categoryMapper;

    @Mock
    private TagMapper tagMapper;

    @Mock
    private TagService tagService;

    private SyncTaxonomyResolver resolver;

    @BeforeAll
    static void initMybatisMeta() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Tag.class);
    }

    @BeforeEach
    void setUp() {
        AnimeSyncProperties props = new AnimeSyncProperties(
                null, null, 20, 200, 2, Duration.ofMillis(100), Duration.ofMinutes(10), "tv", Map.of());
        resolver = new SyncTaxonomyResolver(categoryMapper, tagMapper, tagService, props);
    }

    @Test
    void resolvesCategoryByPlatformOrThrowsWhenUnresolved() {
        Category movie = new Category();
        movie.setId(2L);
        movie.setCode("movie");
        movie.setStatus(CategoryStatus.ENABLED);
        when(categoryMapper.selectOne(any())).thenReturn(movie);

        assertThat(resolver.resolveCategoryId(null, "剧场版")).isEqualTo(2L);

        when(categoryMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> resolver.resolveCategoryId(null, "剧场版"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.SYNC_CATEGORY_UNRESOLVED);
    }

    @Test
    void matchesExistingTagsByDefaultAndDelegatesBatchCreationToTagService() {
        Tag existing = new Tag();
        existing.setId(10L);
        existing.setName("奇幻");
        existing.setStatus(TagStatus.ENABLED);

        Tag created1 = new Tag();
        created1.setId(101L);
        created1.setName("冒险");
        created1.setStatus(TagStatus.ENABLED);

        Tag created2 = new Tag();
        created2.setId(102L);
        created2.setName("治愈");
        created2.setStatus(TagStatus.ENABLED);

        List<ExternalTagItem> externalTags = List.of(
                new ExternalTagItem("奇幻", 3000),
                new ExternalTagItem("2023年10月", 2500),
                new ExternalTagItem("MADHOUSE", 2000),
                new ExternalTagItem("冒险", 1800),
                new ExternalTagItem("治愈", 1500),
                new ExternalTagItem("日常", 1200));

        // 默认不自动建标签，只命中本地已有启用标签
        when(tagMapper.selectList(any())).thenReturn(List.of(existing));
        List<Long> matchedOnly = resolver.resolveTagIdsForImport(externalTags, "MADHOUSE", "TV", false);
        assertThat(matchedOnly).containsExactly(10L);
        verify(tagService, never()).batchCreateTags(any());

        // 开启 autoCreateTags 后过滤年月与制作公司噪声，受 maxAutoCreateTags=2 约束并复用 TagService.batchCreateTags
        when(tagMapper.selectList(any())).thenReturn(List.of(existing), List.of(existing, created1, created2));
        when(tagService.batchCreateTags(any())).thenReturn(new BatchCreateTagsVO(2, List.of()));

        List<Long> withAutoCreate = resolver.resolveTagIdsForImport(externalTags, "MADHOUSE", "TV", true);
        assertThat(withAutoCreate).containsExactly(10L, 101L, 102L);

        ArgumentCaptor<BatchCreateTagsRequest> captor = ArgumentCaptor.forClass(BatchCreateTagsRequest.class);
        verify(tagService).batchCreateTags(captor.capture());
        assertThat(captor.getValue().names()).containsExactly("冒险", "治愈");
    }
}
