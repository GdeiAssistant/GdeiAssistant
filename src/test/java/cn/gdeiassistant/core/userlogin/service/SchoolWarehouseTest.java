package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SchoolWarehouseTest {
    private static final String INDEX = "root/index/root_index.yaml";
    private static final String FIRST = "root/resources/r0/adapters.yaml";
    private final SchoolDirectory directory = mock(SchoolDirectory.class);

    SchoolWarehouseTest() {
        when(directory.uses(any())).thenReturn(true);
    }

    private SchoolInstallation normalize(String url) {
        return SchoolInstallation.normalize(SchoolInstallation.parse(url), directory);
    }

    @Test
    void recognizesOnlyConfiguredInstallationsAndDiscardsExtraUrlParts() {
        var expected = new SchoolInstallation("zfsoft", true, "jw.example.edu.cn", "/jwglxt");
        assertEquals(expected, normalize("https://jw.example.edu.cn/jwglxt"));
        assertEquals(expected, normalize("https://jw.example.edu.cn:443/jwglxt/kbcx/x?x=%20#test"));
        assertEquals(new SchoolInstallation("zfsoft", false, "xjiaowu.example.edu.cn", null),
                normalize("http://xjiaowu.example.edu.cn:80/xtgl/login_slogin.html"));
        assertEquals(new SchoolInstallation("qiangzhi", true, "jw2.sub.example.edu.cn", null),
                normalize("https://jw2.sub.example.edu.cn/jsxsd/"));
        for (String path : List.of("/student", "/student/", "/student/login", "/student/for-std/course-table")) {
            assertEquals(new SchoolInstallation("supwisdom", true, "eams.example.edu.cn", null),
                    normalize("https://eams.example.edu.cn" + path));
        }
        assertEquals(new SchoolInstallation("supwisdom", false, "jxgl.example.edu.cn", "/integration"),
                normalize("http://jxgl.example.edu.cn/integration/for-std/course-table"));
        when(directory.uses(AdapterKind.QIANGZHI)).thenReturn(false);
        assertNull(normalize("https://jw.example.edu.cn/jsxsd"));
        assertEquals("example.edu.cn", SchoolInstallation.domain(SchoolInstallation.parse("https://other.a.example.edu.cn:8443/x")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "bad url", "https://jw.example.edu.cn.evil.com/jsxsd", "ftp://jw.example.edu.cn/jsxsd",
            "https://jw.example.edu.cn:80/jsxsd", "http://jw.example.edu.cn:443/jsxsd", "https://jw.example.edu.cn:/jsxsd",
            "https://JW.example.edu.cn/jsxsd", "https://jw.example.edu.cn./jsxsd", "https://user@jw.example.edu.cn/jsxsd",
            "https://@jw.example.edu.cn/jsxsd", "https://%6aw.example.edu.cn/jsxsd", "https://jw.example.edu.cn/%6asxsd",
            "https://jw.example.edu.cn/jwglxt/%2e%2e/", "https://jw.example.edu.cn/jsxsd/../sso",
            "https://127.0.0.1/jsxsd", "https://[::1]/jsxsd", "https://jw.é.edu.cn/jsxsd", "https://jw.-x.edu.cn/jsxsd",
            "https://vpn.jw.example.edu.cn/jsxsd", "https://jw.example.edu.cn/sso?goto=/jwglxt",
            "https://jw.example.edu.cn/xtgl/login_slogin.html/", "https://jw.example.edu.cn/jsxsdx",
            "https://jw.example.edu.cn/jwglxtx", "https://jw.example.edu.cn/student/sso/login",
            "https://jw.example.edu.cn/a/b/for-std/x", "https://jw.example.edu.cn/other/login", "https://jw.example.edu.cn/"})
    void rejectsUnsupportedUrls(String input) {
        assertNull(normalize(input));
    }

    static Map<String, String> archive(int count, int supported) {
        var files = new LinkedHashMap<String, String>();
        var index = new StringBuilder("schools:\n");
        for (int i = 0; i < count; i++) {
            index.append("  - {name: School ").append(i).append(", resource_folder: r").append(i).append("}\n");
            files.put("root/resources/r" + i + "/adapters.yaml",
                    "adapters:\n  - import_url: https://jw.example" + i + ".edu.cn/" + (i < supported ? "jsxsd" : "other"));
        }
        files.put(INDEX, index.toString());
        return files;
    }

    static SchoolWarehouse read(Map<String, String> files, SchoolDirectory directory) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return SchoolWarehouse.read(new ByteArrayInputStream(bytes.toByteArray()), directory);
    }

    @Test
    void skipsMalformedMetadataAndUnrelatedEntriesAndPrefersTlsThenShorterPrefix() throws IOException {
        var files = archive(54, 0);
        files.put(FIRST, """
                adapters:
                  - import_url: http://jw.example0.edu.cn/xtgl/login_slogin.html
                  - import_url: https://jw.example0.edu.cn/jwglxt
                  - import_url: https://jw.example0.edu.cn/xtgl/login_slogin.html
                  - import_url: https://jw.example0.edu.cn/jwglxt
                  - import_url: 4
                  - [wrong]
                """);
        files.put("root/resources/r1/adapters.yaml", "adapters: [");
        files.put("root/resources/r2/adapters.yaml", "adapters: 42");
        files.put("root/resources/r3/adapters.yaml", "adapters: !!java.lang.Object {}");
        files.put("root/resources/../adapters.yaml", "x".repeat(300000));
        files.put("../index/root_index.yaml/extra", "x".repeat(300000));
        files.put("root/resources/r4/script.js", "x".repeat(300000));
        files.put(INDEX, files.get(INDEX) + "  - {name: [x], resource_folder: r4}\n  - false\n");
        var result = read(files, directory);
        assertEquals(51, result.domains().size());
        assertEquals(1, result.candidates().size());
        assertEquals(new SchoolInstallation("zfsoft", true, "jw.example0.edu.cn", null),
                result.candidates().get(new SchoolWarehouse.Key("School 0", "zfsoft")));
    }

    @Test
    void missingIndexSmallSnapshotAndOversizedArchivesFailClosed() {
        var files = archive(49, 1);
        assertThrows(IOException.class, () -> read(files, directory));
        files.remove(INDEX);
        assertThrows(IOException.class, () -> read(files, directory));
        assertThrows(IOException.class, () -> SchoolWarehouse.read(new ByteArrayInputStream(new byte[10485761]), directory));
        var many = archive(50, 1);
        for (int i = 0; i < 2950; i++) many.put("root/script" + i, "");
        assertThrows(IOException.class, () -> read(many, directory));
        var large = archive(51, 1);
        large.put(FIRST, " ".repeat(262145));
        assertThrows(IOException.class, () -> read(large, directory));
        var total = archive(50, 1);
        for (int i = 0; i < 16; i++) total.put("root/resources/extra" + i + "/adapters.yaml", " ".repeat(262144));
        assertThrows(IOException.class, () -> read(total, directory));
        assertThrows(IOException.class, () -> SchoolWarehouse.download("http://example.invalid/archive", directory));
    }

    @Test
    void aliasAndDepthLimitsAbortEvenWithEnoughGoodFiles() {
        var files = archive(51, 0);
        files.put(FIRST, "a: &a [1,2]\nb: &b [*a,*a,*a]\nc: [*b,*b,*b]");
        assertThrows(YAMLException.class, () -> read(files, directory));
        files.put(FIRST, "[".repeat(40) + "]".repeat(40));
        assertThrows(YAMLException.class, () -> read(files, directory));
    }
}
