package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.pojo.VO.LinkPreviewVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Duration;

/**
 * 链接预览：抓取网页的标题和简介，供发布时预填（用户可修改）
 * <p>
 * 规则（已与产品确认）：仅 http/https、禁止访问内网地址、总耗时 3 秒，超时或抓取失败时返回空结果，
 * 由用户手动填写标题。重定向最多跟随 3 次，每一跳都重新校验目标地址，防止借重定向跳回内网。
 */
@Slf4j
@Service
public class LinkPreviewService {

    static final Duration TOTAL_TIMEOUT = Duration.ofSeconds(3);
    static final int MAX_REDIRECTS = 3;
    static final int MAX_BODY_BYTES = 512 * 1024;
    static final int MAX_TITLE = 300;
    static final int MAX_SUMMARY = 500;

    private static final String USER_AGENT = "Mozilla/5.0 (compatible; hundun-share-bot/1.0; +link preview)";

    private final ShareMapper shareMapper;

    public LinkPreviewService(ShareMapper shareMapper) {
        this.shareMapper = shareMapper;
    }

    /**
     * @throws IllegalArgumentException 链接格式不合法或指向内网时抛出
     */
    public LinkPreviewVO preview(String rawUrl) {
        String url = SafeUrl.normalize(rawUrl);
        String[] meta = fetchTitleAndSummary(url);
        ShareRow existing = shareMapper.selectLatestRowByUrl(url);
        return new LinkPreviewVO(meta[0], meta[1], existing == null ? null : existing.getAuthorUsername());
    }

    /**
     * @return [title, summary]，抓取不到时对应位置为 null；域名无法解析视为失败而不是错误
     */
    String[] fetchTitleAndSummary(String url) {
        long deadline = System.nanoTime() + TOTAL_TIMEOUT.toNanos();
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            long remainingMs = (deadline - System.nanoTime()) / 1_000_000;
            if (remainingMs <= 0) {
                log.debug("链接预览超时：{}", url);
                return new String[]{null, null};
            }
            String host = null;
            try {
                host = URI.create(current).getHost();
                if (host == null) {
                    return new String[]{null, null};
                }
                // 每一跳都校验：重定向到内网同样要拒绝
                SafeUrl.requirePublicHost(host);
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (Exception e) {
                log.info("链接预览：域名无法解析 host={} 原因={}", host, e.getMessage());
                return new String[]{null, null};
            }

            Connection.Response response;
            try {
                response = Jsoup.connect(current)
                        .followRedirects(false)
                        .ignoreContentType(true)
                        .ignoreHttpErrors(true)
                        .maxBodySize(MAX_BODY_BYTES)
                        .userAgent(USER_AGENT)
                        .timeout((int) Math.max(1, Math.min(Integer.MAX_VALUE, remainingMs)))
                        .execute();
            } catch (Exception e) {
                log.info("链接预览抓取失败 url={} 原因={}", current, e.getMessage());
                return new String[]{null, null};
            }

            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.header("Location");
                if (location == null || hop == MAX_REDIRECTS) {
                    return new String[]{null, null};
                }
                try {
                    current = URI.create(current).resolve(location).toString();
                } catch (Exception e) {
                    return new String[]{null, null};
                }
                continue;
            }
            if (status != 200) {
                return new String[]{null, null};
            }
            return extractMeta(response);
        }
        return new String[]{null, null};
    }

    private String[] extractMeta(Connection.Response response) {
        String title = null;
        String summary = null;
        try {
            Document doc = response.parse();
            title = clean(doc.title());
            if (title == null) {
                // 无 <title> 时退回 og:title
                Element og = doc.selectFirst("meta[property=og:title]");
                title = og == null ? null : clean(og.attr("content"));
            }
            Element description = doc.selectFirst("meta[name=description]");
            if (description == null || description.attr("content").isBlank()) {
                description = doc.selectFirst("meta[property=og:description]");
            }
            if (description != null) {
                summary = clean(description.attr("content"));
            }
        } catch (Exception e) {
            // 非 HTML（PDF、图片等）解析失败：标题与简介都留给用户手填
            log.debug("链接预览：页面无法解析为 HTML，原因={}", e.getMessage());
        }
        return new String[]{truncate(title, MAX_TITLE), truncate(summary, MAX_SUMMARY)};
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        String collapsed = s.replaceAll("\\s+", " ").trim();
        return collapsed.isEmpty() ? null : collapsed;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
