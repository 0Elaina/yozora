package com.nep.yozora.anime.catalog.service;

import java.util.List;

import com.nep.yozora.anime.api.model.dto.AnimeIndexDocumentDTO;
import com.nep.yozora.anime.api.model.dto.AnimeIndexScanRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;

public interface AnimeInternalQueryService {

    AnimeInternalSummaryDTO getInternalAnime(Long animeId);

    List<AnimeInternalSummaryDTO> batchGetInternalAnimes(List<Long> animeIds);

    List<AnimeIndexDocumentDTO> batchGetSearchDocuments(List<Long> animeIds);

    List<AnimeIndexDocumentDTO> scanPublishedSearchDocuments(AnimeIndexScanRequest request);
}
