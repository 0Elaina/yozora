package com.nep.yozora.file.asset.support;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;

/**
 * 有界内存字节流响应订阅器
 * 配合 JDK HttpClient 使用，既防止大响应体 OOM，又确保 HttpRequest.timeout 完整覆盖响应体读取阶段（规避 JDK-8208693）
 */
final class BoundedBytesBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {

    private final long maxBytes;
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private final CompletableFuture<byte[]> completion = new CompletableFuture<>();
    private Flow.Subscription subscription;
    private boolean failed;

    BoundedBytesBodySubscriber(long maxBytes) {
        this.maxBytes = maxBytes;
    }

    @Override
    public CompletionStage<byte[]> getBody() {
        return completion;
    }

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        this.subscription = subscription;
        subscription.request(1);
    }

    @Override
    public void onNext(List<ByteBuffer> items) {
        if (failed) {
            return;
        }
        for (ByteBuffer bb : items) {
            int remaining = bb.remaining();
            if (remaining <= 0) {
                continue;
            }
            if ((long) buffer.size() + remaining > maxBytes) {
                failed = true;
                if (subscription != null) {
                    subscription.cancel();
                }
                completion.completeExceptionally(new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED));
                return;
            }
            byte[] chunk = new byte[remaining];
            bb.get(chunk);
            buffer.write(chunk, 0, remaining);
        }
        if (subscription != null) {
            subscription.request(1);
        }
    }

    @Override
    public void onError(Throwable throwable) {
        if (!failed) {
            failed = true;
            completion.completeExceptionally(throwable);
        }
    }

    @Override
    public void onComplete() {
        if (!failed) {
            completion.complete(buffer.toByteArray());
        }
    }
}
