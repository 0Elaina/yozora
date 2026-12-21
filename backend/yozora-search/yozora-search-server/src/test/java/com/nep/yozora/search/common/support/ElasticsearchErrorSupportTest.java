package com.nep.yozora.search.common.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.search.api.constants.SearchApiCode;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.ErrorCause;
import co.elastic.clients.elasticsearch._types.ErrorResponse;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import co.elastic.clients.elasticsearch.core.bulk.OperationType;

class ElasticsearchErrorSupportTest {

    @Test
    void executeMapsIoAndElasticsearchExceptionsToServiceUnavailable() {
        assertThatThrownBy(() -> ElasticsearchErrorSupport.execute(() -> {
            throw new IOException("connection reset");
        }, "读取失败"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);

        ErrorResponse error = ErrorResponse.of(e -> e
                .status(503)
                .error(ErrorCause.of(c -> c.type("cluster_block_exception").reason("blocked"))));
        assertThatThrownBy(() -> ElasticsearchErrorSupport.execute(() -> {
            throw new ElasticsearchException("bulk", error);
        }, "写入失败"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);
    }

    @Test
    void validateBulkResponseDistinguishesMissingDocumentFromMissingIndex() {
        BulkResponseItem docMissing = BulkResponseItem.of(i -> i
                .operationType(OperationType.Update)
                .index("yozora_animes")
                .id("1")
                .status(404)
                .error(ErrorCause.of(e -> e.type("document_missing_exception").reason("missing"))));
        BulkResponseItem indexMissing = BulkResponseItem.of(i -> i
                .operationType(OperationType.Delete)
                .index("yozora_animes")
                .id("1")
                .status(404)
                .error(ErrorCause.of(e -> e.type("index_not_found_exception").reason("no such index"))));

        assertThat(ElasticsearchErrorSupport.isIgnorableMissingDocFailure(docMissing)).isTrue();
        assertThat(ElasticsearchErrorSupport.isIgnorableMissingDocFailure(indexMissing)).isFalse();

        BulkResponse response = BulkResponse.of(b -> b.took(1L).errors(true).items(List.of(indexMissing)));
        assertThatThrownBy(() -> ElasticsearchErrorSupport.validateBulkResponse(response, true))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);
    }
}
