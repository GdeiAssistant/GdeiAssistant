package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Row;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

record SchoolInstallation(String auth, boolean tls, String host, String prefix) {
    private static final Pattern SUPWISDOM = Pattern.compile("(/student)(?:/|/login)?|(/[A-Za-z0-9_-]+)/for-std/.*");
    private static final List<String> LABELS = List.of("jw", "jiaowu", "eams", "jxgl");

    boolean matches(Row row) {
        return auth.equals(row.auth()) && host.equals(row.host()) && tls == row.ssl()
                && (row.port() == null || row.port() == (tls ? 443 : 80))
                && Objects.toString(prefix, "").equals(Objects.toString(row.pathPrefix(), ""));
    }

    static URI parse(String url) {
        try {
            return url == null ? null : URI.create(url);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static String domain(URI url) {
        if (url == null || url.getHost() == null) return null;
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if (!SchoolDirectory.validHost(host)) return null;
        return host.substring(host.lastIndexOf('.', host.length() - ".edu.cn".length() - 1) + 1);
    }

    static SchoolInstallation normalize(URI url, SchoolDirectory directory) {
        if (url == null || !SchoolDirectory.validHost(url.getHost())) return null;
        String host = url.getHost();
        String label = host.substring(0, host.indexOf('.'));
        boolean tls = "https".equals(url.getScheme());
        if (!tls && !"http".equals(url.getScheme())) return null;
        if (LABELS.stream().noneMatch(label::contains)) return null;
        if (!host.equals(url.getRawAuthority()) && !(host + (tls ? ":443" : ":80")).equals(url.getRawAuthority())) return null;
        String path = url.getRawPath();
        if (path.contains("%") || !url.normalize().equals(url)) return null;
        String prefix = path.equals("/jwglxt") || path.startsWith("/jwglxt/") ? "/jwglxt" : null;
        var supwisdom = SUPWISDOM.matcher(path);
        AdapterKind kind;
        if (prefix != null || path.equals("/xtgl/login_slogin.html")) kind = AdapterKind.ZFSOFT;
        else if (path.equals("/jsxsd") || path.startsWith("/jsxsd/")) kind = AdapterKind.QIANGZHI;
        else if (supwisdom.matches()) {
            kind = AdapterKind.SUPWISDOM;
            // The adapter uses /student when no prefix is stored.
            prefix = supwisdom.group(2);
            if ("/student".equals(prefix)) prefix = null;
        } else return null;
        return directory.uses(kind) ? new SchoolInstallation(kind.auth, tls, host, prefix) : null;
    }
}
