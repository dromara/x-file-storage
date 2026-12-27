package org.dromara.x.file.storage.core.platform;

import cn.hutool.core.io.IoUtil;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.dromara.x.file.storage.core.InputStreamPlus;
import org.dromara.x.file.storage.core.ProgressListener;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.sync.RequestBody;

/**
 * Amazon S3 V2 普通上传重试时 RequestBody 必须可重放（#365）：
 * 一次性流被首次尝试消费后，SDK 重试再次取流会抛 IllegalStateException 并掩盖真实异常。
 */
public class AmazonS3V2FileStorageTest {

    @Test
    public void requestBodyWithoutListenerCanBeReadTwice() {
        byte[] bytes = "hello retry".getBytes(StandardCharsets.UTF_8);
        RequestBody body = AmazonS3V2FileStorage.retryableRequestBody(bytes, null);
        Assertions.assertArrayEquals(bytes, IoUtil.readBytes(body.contentStreamProvider().newStream()));
        Assertions.assertArrayEquals(bytes, IoUtil.readBytes(body.contentStreamProvider().newStream()));
        Assertions.assertEquals(bytes.length, body.contentLength().orElse(-1L));
    }

    @Test
    public void requestBodyWithListenerCanBeReadTwiceAndReportsProgressEachTime() {
        byte[] bytes = "hello retry".getBytes(StandardCharsets.UTF_8);
        List<Long> progress = new ArrayList<>();
        ProgressListener listener = new ProgressListener() {
            @Override
            public void start() {}

            @Override
            public void progress(long progressSize, Long allSize) {
                progress.add(progressSize);
            }

            @Override
            public void finish() {}
        };
        RequestBody body = AmazonS3V2FileStorage.retryableRequestBody(
                bytes, () -> new InputStreamPlus(new ByteArrayInputStream(bytes), listener, (long) bytes.length));
        Assertions.assertArrayEquals(bytes, IoUtil.readBytes(body.contentStreamProvider().newStream()));
        // 模拟 SDK 重试：第二次取流必须从头开始，而不是抛 IllegalStateException
        Assertions.assertArrayEquals(bytes, IoUtil.readBytes(body.contentStreamProvider().newStream()));
        Assertions.assertEquals(bytes.length, body.contentLength().orElse(-1L));
        Assertions.assertTrue(progress.contains((long) bytes.length));
    }
}
