package com.nep.yozora.search.common.support;

import java.io.IOException;
import java.util.List;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.search.api.constants.SearchApiCode;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import co.elastic.clients.elasticsearch.core.bulk.OperationType;

/**
 * Elasticsearch 异常转换与批量响应校验公共工具
 */
public final class ElasticsearchErrorSupport {

    private static final String INDEX_NOT_FOUND_TYPE = "index_not_found_exception";
    private static final String DOCUMENT_MISSING_TYPE = "document_missing_exception";

    private ElasticsearchErrorSupport() {
    }

    @FunctionalInterface
    public interface EsSupplier<T> {
        T get() throws IOException;
    }

    @FunctionalInterface
    public interface EsRunnable {
        void run() throws IOException;
    }

    /**
     * 执行 ES 操作并统一将 IOException 与 ElasticsearchException 映射为 SEARCH_ENGINE_UNAVAILABLE (503)
     */
    public static <T> T execute(EsSupplier<T> supplier, String failureMessage) {
        try {
            return supplier.get();
        } catch (ElasticsearchException | IOException ex) {
            throw new BusinessException(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE, failureMessage, ex);
        }
    }

    /**
     * 执行无返回值 ES 操作并统一转换异常
     */
    public static void executeVoid(EsRunnable runnable, String failureMessage) {
        execute(() -> {
            runnable.run();
            return null;
        }, failureMessage);
    }

    /**
     * 判断 ES 异常是否为索引不存在（404 index_not_found_exception）
     */
    public static boolean isIndexNotFound(ElasticsearchException ex) {
        return ex != null
                && ex.status() == 404
                && ex.error() != null
                && INDEX_NOT_FOUND_TYPE.equals(ex.error().type());
    }

    /**
     * 校验 ES Bulk 响应失败项（严禁忽略 index_not_found_exception 等基础设施错误）
     *
     * @param response         ES Bulk 响应
     * @param ignoreDocMissing 是否允许忽略目标文档不存在导致的更新/删除 404
     */
    public static void validateBulkResponse(BulkResponse response, boolean ignoreDocMissing) {
        if (response == null || !response.errors()) {
            return;
        }
        List<String> failures = response.items().stream()
                .filter(item -> item.error() != null)
                .filter(item -> !(ignoreDocMissing && isIgnorableMissingDocFailure(item)))
                .map(ElasticsearchErrorSupport::formatBulkItemError)
                .toList();
        if (!failures.isEmpty()) {
            throw new BusinessException(
                    SearchApiCode.SEARCH_ENGINE_UNAVAILABLE,
                    "写入番剧搜索索引存在失败项: " + String.join("; ", failures));
        }
    }

    /**
     * 仅允许忽略 update 的 document_missing_exception 或 delete 的目标文档 not_found（显式排除 index_not_found）
     */
    public static boolean isIgnorableMissingDocFailure(BulkResponseItem item) {
        if (item == null || item.error() == null || item.status() != 404) {
            return false;
        }
        String errorType = item.error().type();
        if (INDEX_NOT_FOUND_TYPE.equals(errorType)) {
            return false;
        }
        if (item.operationType() == OperationType.Update) {
            return DOCUMENT_MISSING_TYPE.equals(errorType);
        }
        if (item.operationType() == OperationType.Delete) {
            return "not_found".equalsIgnoreCase(item.result());
        }
        return false;
    }

    private static String formatBulkItemError(BulkResponseItem item) {
        String type = item.error() != null ? item.error().type() : "unknown";
        String reason = item.error() != null ? item.error().reason() : "unknown";
        return "op=" + item.operationType()
                + ",id=" + item.id()
                + ",status=" + item.status()
                + ",type=" + type
                + ",reason=" + reason;
    }
}
