package com.createpen.fifteenhundun.common.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户端 IP 解析
 *
 * 来源优先级：
 * <ol>
 *   <li>TCP 连接的对端地址 remoteAddr —— 默认只信这个</li>
 *   <li>可信代理（app.security.trusted-proxies，支持单个 IP 或 CIDR 网段）：
 *       仅当 remoteAddr 命中可信代理时才读取代理追加的头。此时优先取
 *       CF-Connecting-IP（由 Cloudflare 边缘写入，客户端无法伪造），
 *       否则从右向左扫描 X-Forwarded-For，跳过仍是可信代理的跳数，取第一个非可信地址。
 *       典型场景：Cloudflare Tunnel(cloudflared) / Nginx 与应用同机或同在 Docker 网络。</li>
 *   <li>旧开关 TRUST_PROXY_HEADERS=true：无条件读取代理头。只应在应用端口不对外、
 *       且前置反代会覆盖这些头时使用，否则客户端可伪造 X-Forwarded-For 污染审计日志和限流计数。</li>
 * </ol>
 */
@Component
public class IpUtil {

    private static final String DEFAULT_TRUSTED_PROXIES = "127.0.0.1,::1";

    private final boolean trustProxyHeaders;
    private final List<IpRange> trustedProxies;

    public IpUtil(@Value("${app.security.trust-proxy-headers:false}") boolean trustProxyHeaders) {
        this(trustProxyHeaders, DEFAULT_TRUSTED_PROXIES);
    }

    @Autowired
    public IpUtil(@Value("${app.security.trust-proxy-headers:false}") boolean trustProxyHeaders,
                  @Value("${app.security.trusted-proxies:127.0.0.1,::1}") String trustedProxies) {
        this.trustProxyHeaders = trustProxyHeaders;
        this.trustedProxies = parseTrustedProxies(trustedProxies);
    }

    public String getClientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        remote = remote == null ? null : remote.trim();
        if (remote == null || remote.isEmpty()) {
            return "unknown";
        }
        // remoteAddr 由 Servlet 容器给出，不经过任何客户端可控的头，先归一化成可比较的字面量
        String remoteLiteral = isIpLiteral(remote) ? normalize(remote) : null;

        if (remoteLiteral != null && isTrustedProxy(remoteLiteral)) {
            String forwarded = resolveForwarded(request);
            if (forwarded != null) {
                return forwarded;
            }
            // 可信代理没有带回任何合法的转发头：退回对端地址而不是相信来路不明的值
            return remote;
        }

        if (trustProxyHeaders) {
            String ip = firstNonBlank(
                    request.getHeader("X-Forwarded-For"),
                    request.getHeader("X-Real-IP"),
                    request.getHeader("Proxy-Client-IP"));
            if (ip != null && ip.contains(",")) {
                // 代理链格式为 client, proxy1, proxy2，取第一个
                ip = ip.split(",")[0].trim();
            }
            if (isIpLiteral(ip)) {
                return ip;
            }
        }

        return remote;
    }

    /**
     * 仅在 remoteAddr 是可信代理时调用
     *
     * @return 真实客户端 IP（原始字面量）；无法确定时返回 null
     */
    private String resolveForwarded(HttpServletRequest request) {
        String cf = firstNonBlank(request.getHeader("CF-Connecting-IP"));
        if (isIpLiteral(cf)) {
            if (!isTrustedProxy(normalize(cf))) {
                return cf;
            }
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // 从最靠近本机的一跳往回走：遇到第一个非可信代理的地址即客户端。
            // 再往左的内容完全由客户端提供（例如 "1.2.3.4, <真实IP>"），不作为依据
            String[] hops = xff.split(",");
            for (int i = hops.length - 1; i >= 0; i--) {
                String hop = hops[i].trim();
                // 需要采信的这一跳不是合法 IP：整条链不可信，停止
                if (!isIpLiteral(hop)) {
                    return null;
                }
                if (!isTrustedProxy(normalize(hop))) {
                    return hop;
                }
            }
        }

        String real = firstNonBlank(request.getHeader("X-Real-IP"));
        if (isIpLiteral(real) && !isTrustedProxy(normalize(real))) {
            return real;
        }
        return null;
    }

    private boolean isTrustedProxy(String literal) {
        for (IpRange range : trustedProxies) {
            if (range.contains(literal)) {
                return true;
            }
        }
        return false;
    }

    static List<IpRange> parseTrustedProxies(String config) {
        if (config == null || config.isBlank()) {
            return Collections.emptyList();
        }
        List<IpRange> ranges = new ArrayList<>();
        for (String item : config.split(",")) {
            String cidr = item.trim();
            if (cidr.isEmpty()) {
                continue;
            }
            ranges.add(new IpRange(cidr));
        }
        return ranges;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank() && !"unknown".equalsIgnoreCase(value)) {
                return value.trim();
            }
        }
        return null;
    }

    /**
     * 归一化成 "family:decimal" 形式，便于按数值比较（兼容 0:0:0:0:0:0:0:1 与 ::1、::ffff:1.2.3.4 这类写法）
     */
    private static String normalize(String literal) {
        return toDecimal(literal);
    }

    /**
     * @return "4:<数值>" 或 "6:<数值>"；不是合法 IP 字面量时返回 null。
     * 只对已通过 isIpLiteral 校验的字符串调用，InetAddress 在这里不会触发 DNS 解析。
     */
    private static String toDecimal(String literal) {
        if (literal == null || !isIpLiteral(literal)) {
            return null;
        }
        try {
            InetAddress addr = InetAddress.getByName(literal);
            byte[] bytes = addr.getAddress();
            if (addr instanceof Inet6Address) {
                // IPv4 映射地址（::ffff:a.b.c.d）按 IPv4 处理
                boolean mapped = true;
                for (int i = 0; i < 10; i++) {
                    if (bytes[i] != 0) {
                        mapped = false;
                        break;
                    }
                }
                if (mapped && bytes[10] == (byte) 0xFF && bytes[11] == (byte) 0xFF) {
                    byte[] v4 = new byte[4];
                    System.arraycopy(bytes, 12, v4, 0, 4);
                    return "4:" + new BigInteger(1, v4);
                }
                return "6:" + new BigInteger(1, bytes);
            }
            if (addr instanceof Inet4Address) {
                return "4:" + new BigInteger(1, bytes);
            }
            return null;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static boolean isIpLiteral(String value) {
        if (value == null || value.isBlank() || value.length() > 45) {
            return false;
        }
        // IPv4
        String[] parts = value.split("\\.", -1);
        if (parts.length == 4) {
            for (String part : parts) {
                if (part.isEmpty() || part.length() > 3) {
                    return false;
                }
                for (char c : part.toCharArray()) {
                    if (!Character.isDigit(c)) {
                        return false;
                    }
                }
                if (Integer.parseInt(part) > 255) {
                    return false;
                }
            }
            return true;
        }
        // IPv6（只做格式约束，避免 InetAddress 触发 DNS 解析）
        if (value.contains(":")) {
            return value.matches("[0-9a-fA-F:.]+");
        }
        return false;
    }

    /**
     * 单个 IP 或 CIDR 网段（IPv4 / IPv6 均支持）
     */
    static final class IpRange {
        private final String raw;
        private final String family;
        private final BigInteger network;
        private final int prefixBits;

        IpRange(String cidr) {
            this.raw = cidr;
            String base = cidr;
            String bits = null;
            int slash = cidr.indexOf('/');
            if (slash >= 0) {
                base = cidr.substring(0, slash).trim();
                bits = cidr.substring(slash + 1).trim();
            }
            String decimal = toDecimal(base);
            if (decimal == null) {
                throw new IllegalArgumentException("非法的可信代理地址: " + cidr);
            }
            int colon = decimal.indexOf(':');
            this.family = decimal.substring(0, colon);
            this.network = new BigInteger(decimal.substring(colon + 1));
            int maxBits = "4".equals(family) ? 32 : 128;
            if (bits == null) {
                this.prefixBits = maxBits;
            } else {
                int parsed;
                try {
                    parsed = Integer.parseInt(bits);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("非法的可信代理网段前缀: " + cidr);
                }
                if (parsed < 0 || parsed > maxBits) {
                    throw new IllegalArgumentException("非法的可信代理网段前缀: " + cidr);
                }
                this.prefixBits = parsed;
            }
        }

        /**
         * @param normalizedDecimal 由 {@link #normalize} 产出的 "family:decimal" 形式
         */
        boolean contains(String normalizedDecimal) {
            if (normalizedDecimal == null) {
                return false;
            }
            int colon = normalizedDecimal.indexOf(':');
            if (colon < 0 || !family.equals(normalizedDecimal.substring(0, colon))) {
                return false;
            }
            BigInteger value = new BigInteger(normalizedDecimal.substring(colon + 1));
            int maxBits = "4".equals(family) ? 32 : 128;
            int shift = maxBits - prefixBits;
            return value.shiftRight(shift).equals(network.shiftRight(shift));
        }

        @Override
        public String toString() {
            return raw;
        }
    }
}
