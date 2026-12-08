package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.pojo.VO.LinkPreviewVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 链接预览的安全边界（不发起真实网络请求的场景）
 */
class LinkPreviewServiceTest {

    private final ShareMapper shareMapper = org.mockito.Mockito.mock(ShareMapper.class);
    private final LinkPreviewService service = new LinkPreviewService(shareMapper);

    @Test
    void loopbackTargetsAreRejectedBeforeAnyRequest() {
        assertThrows(IllegalArgumentException.class, () -> service.fetchTitleAndSummary("http://127.0.0.1/"));
        assertThrows(IllegalArgumentException.class, () -> service.fetchTitleAndSummary("http://localhost:8080/admin"));
        assertThrows(IllegalArgumentException.class, () -> service.fetchTitleAndSummary("http://[::1]/x"));
        assertThrows(IllegalArgumentException.class, () -> service.fetchTitleAndSummary("http://169.254.169.254/latest/meta-data"));
    }

    @Test
    void unresolvableDomainYieldsEmptyPreviewInsteadOfError() {
        String[] meta = service.fetchTitleAndSummary("https://does-not-exist.invalid/page");
        assertArrayEquals(new String[]{null, null}, meta);
    }

    @Test
    void malformedUrlIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.preview("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> service.preview("ftp://example.com/a"));
    }

    @Test
    void previewReportsWhoSharedTheLinkBefore() {
        ShareRow existing = new ShareRow();
        existing.setAuthorUsername("bob");
        org.mockito.Mockito.when(shareMapper.selectLatestRowByUrl("https://does-not-exist.invalid/a")).thenReturn(existing);

        LinkPreviewVO vo = assertDoesNotThrow(() -> service.preview("https://does-not-exist.invalid/a"));

        assertNull(vo.title());
        assertEquals("bob", vo.existingUsername());
    }
}
