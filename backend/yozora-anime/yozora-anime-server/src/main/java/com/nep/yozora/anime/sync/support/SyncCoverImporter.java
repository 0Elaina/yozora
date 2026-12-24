package com.nep.yozora.anime.sync.support;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 外部番剧封面图安全转存与认领协作者
 * 遵循 yozora-file 独占 RustFS 边界，拉图失败时降级返回告警而不中断主导入流程
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncCoverImporter {

    private final FileAssetHelper fileAssetHelper;
    private final FileCleanupOutboxHelper fileCleanupOutboxHelper;

    public CoverImportResult importCoverSafely(String coverUrl, Long operatorId) {
        if (!StringUtils.hasText(coverUrl)) {
            return CoverImportResult.none();
        }
        FileObjectDTO imported;
        try {
            imported = fileAssetHelper.importPublicImageFromUrl(
                    coverUrl,
                    operatorId != null ? operatorId : 0L,
                    AccountType.ADMIN,
                    null);
        } catch (RuntimeException ex) {
            log.warn("外部番剧封面图拉取转存失败，已降级无封面落库: url={}, reason={}", coverUrl, ex.getMessage());
            return CoverImportResult.failed("封面图转存失败: " + ex.getMessage());
        }

        try {
            FileObjectDTO claimed = fileAssetHelper.claimPublicAsset(
                    imported.id(), FileCategory.IMAGE, AnimeApiCode.ANIME_FILE_INVALID);
            return new CoverImportResult(claimed.id(), claimed.objectKey(), true, null);
        } catch (RuntimeException ex) {
            fileCleanupOutboxHelper.compensateFileQuietly(imported.id());
            log.warn("外部番剧封面图认领失败，已写入补偿清理 Outbox: fileId={}, reason={}", imported.id(), ex.getMessage());
            return CoverImportResult.failed("封面图认领失败: " + ex.getMessage());
        }
    }

    public record CoverImportResult(
            Long fileId,
            String objectKey,
            boolean imported,
            String warning) {

        public static CoverImportResult none() {
            return new CoverImportResult(null, null, false, null);
        }

        public static CoverImportResult failed(String warning) {
            return new CoverImportResult(null, null, false, warning);
        }
    }
}
