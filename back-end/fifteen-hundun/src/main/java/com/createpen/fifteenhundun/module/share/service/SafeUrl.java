package com.createpen.fifteenhundun.module.share.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * 分享链接的地址校验
 * <p>
 * 服务器会代用户去抓取链接，因此除了格式，还必须拒绝指向内网/本机的地址，
 * 否则任何登录用户都能借服务器探测内网服务（SSRF）。
 */
public final class SafeUrl {

    private static final int MAX_URL_LENGTH = 2048;

    private SafeUrl() {
    }

    /**
     * 只做格式校验：必须是 http/https、有主机名、无账号信息、长度合法
     *
     * @return 规范化后的地址（去掉首尾空白）
     * @throws IllegalArgumentException 不合法时抛出，信息可直接展示给用户
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("请输入链接");
        }
        String url = raw.trim();
        if (url.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("链接过长");
        }
        // 不允许控制字符与空白，避免解析器差异被利用
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                throw new IllegalArgumentException("链接不能包含空格或控制字符");
            }
        }
        URI uri;
        try {
            uri = new URI(url).parseServerAuthority();
        } catch (Exception e) {
            throw new IllegalArgumentException("链接格式不正确");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException("仅支持 http 或 https 链接");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("链接缺少主机名");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalArgumentException("链接不能包含账号信息");
        }
        return uri.toString();
    }

    /**
     * 校验目标主机解析出的所有地址都不是内网/本网/链路本地/保留地址
     *
     * @throws IllegalArgumentException 命中内网地址时抛出
     * @throws UnknownHostException      域名无法解析时抛出
     */
    public static void requirePublicHost(String host) throws UnknownHostException {
        String h = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(h) || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) {
            throw new IllegalArgumentException("不允许访问内网地址");
        }
        // 去掉 IPv6 字面量的方括号
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(h);
        } catch (UnknownHostException e) {
            throw new UnknownHostException("无法解析该域名");
        }
        if (addresses.length == 0) {
            throw new UnknownHostException("无法解析该域名");
        }
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new IllegalArgumentException("不允许访问内网地址");
            }
        }
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress()      // 0.0.0.0 / ::
                || address.isLoopbackAddress()   // 127.0.0.0/8 / ::1
                || address.isLinkLocalAddress()  // 169.254.0.0/16 / fe80::/10
                || address.isSiteLocalAddress() // 10/8, 172.16/12, 192.168/16 / fec0::/10
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (b.length == 4) {
            int first = b[0] & 0xFF;
            int second = b[1] & 0xFF;
            // 100.64.0.0/10 运营商级 NAT（云服务器元数据服务常在 100.100.100.200）
            if (first == 100 && second >= 64 && second <= 127) {
                return false;
            }
            // 0.0.0.0/8、192.0.0.0/24、198.18.0.0/15 基准测试、240.0.0.0/4 保留
            return !(first == 0 || first >= 240)
                    && !(first == 198 && (second == 18 || second == 19));
        }
        if (b.length == 16) {
            // fc00::/7 唯一本地地址（Java 的 isSiteLocalAddress 不覆盖这一段）
            if ((b[0] & 0xFE) == 0xFC) {
                return false;
            }
            // 2001:db8::/32 文档用地址；2002::/16 6to4（可映射任意 IPv4）
            if ((b[0] & 0xFF) == 0x20 && (b[1] & 0xFF) == 0x01 && (b[2] & 0xFF) == 0x0D && (b[3] & 0xFF) == 0xB8) {
                return false;
            }
            return !((b[0] & 0xFF) == 0x20 && (b[1] & 0xFF) == 0x02);
        }
        return false;
    }
}
