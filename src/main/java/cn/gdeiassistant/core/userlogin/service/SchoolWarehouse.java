package cn.gdeiassistant.core.userlogin.service;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.reader.ReaderException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;

record SchoolWarehouse(Map<String, String> domains, Map<Key, SchoolInstallation> candidates) {
    record Key(String name, String auth) { }

    private static final int FILE_LIMIT = 256 * 1024;
    private static final Comparator<SchoolInstallation> ORDER = Comparator.comparing(SchoolInstallation::tls)
            .reversed().thenComparing(i -> i.prefix() != null);

    static SchoolWarehouse download(String url, SchoolDirectory directory) throws IOException {
        var request = new Request.Builder().url(url).header("Accept-Encoding", "identity").build();
        if (!request.url().isHttps()) throw new IOException("HTTPS required");
        var client = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .callTimeout(60, TimeUnit.SECONDS).build();
        try (var response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Download failed");
            return read(response.body().byteStream(), directory);
        }
    }

    // ZipInputStream inflates skipped entries. Stream to a bounded file for selective access instead.
    static SchoolWarehouse read(InputStream input, SchoolDirectory directory) throws IOException {
        var file = Files.createTempFile("warehouse-", ".zip");
        try {
            try (var output = Files.newOutputStream(file)) {
                byte[] buffer = new byte[8192];
                int remaining = 10 * 1024 * 1024;
                for (int n; (n = input.read(buffer)) != -1; ) {
                    if ((remaining -= n) < 0) throw new IOException("Archive too large");
                    output.write(buffer, 0, n);
                }
            }
            try (var zip = new ZipFile(file.toFile())) {
                return parse(zip, directory);
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static SchoolWarehouse parse(ZipFile zip, SchoolDirectory directory) throws IOException {
        if (zip.size() > 3000) throw new IOException("Too many entries");
        var index = zip.stream().filter(e -> e.getName().matches("[^/\\\\]+/index/root_index[.]yaml")).toList();
        if (index.size() != 1) throw new IOException("Expected one index");
        String root = index.get(0).getName().split("/")[0];
        if (root.equals(".") || root.equals("..")) throw new IOException("Invalid root");
        var files = new HashMap<String, List<?>>();
        int remaining = 4 * 1024 * 1024;
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            var entry = entries.nextElement();
            if (!entry.getName().startsWith(root + "/")) continue;
            String path = entry.getName().substring(root.length() + 1);
            boolean schools = path.equals("index/root_index.yaml");
            if (!schools && !path.matches("resources/(?![.]{1,2}/)[^/\\\\]+/adapters[.]yaml")) continue;
            try (var stream = zip.getInputStream(entry)) {
                byte[] bytes = stream.readNBytes(FILE_LIMIT + 1);
                if (bytes.length > FILE_LIMIT || (remaining -= bytes.length) < 0) throw new IOException("YAML too large");
                files.put(path, rows(bytes, schools ? "schools" : "adapters"));
            }
        }
        return collect(files, directory);
    }

    private static List<?> rows(byte[] bytes, String key) {
        var options = new LoaderOptions();
        options.setMaxAliasesForCollections(0);
        options.setNestingDepthLimit(16);
        options.setAllowDuplicateKeys(false);
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            Object data = new Yaml(new SafeConstructor(options)).load(text);
            if (data instanceof Map<?, ?> map && map.get(key) instanceof List<?> list) return list;
        } catch (CharacterCodingException | MarkedYAMLException | ReaderException | IllegalArgumentException malformed) {
            // Syntax errors are local. Alias and nesting limit exceptions abort the entire import.
        }
        return List.of();
    }

    private static SchoolWarehouse collect(Map<String, List<?>> files, SchoolDirectory directory) throws IOException {
        var domains = new HashMap<String, String>();
        var candidates = new LinkedHashMap<Key, SchoolInstallation>();
        for (var item : files.get("index/root_index.yaml")) {
            if (!(item instanceof Map<?, ?> school) || !(school.get("name") instanceof String name)
                    || name.isBlank() || name.length() > 128 || !(school.get("resource_folder") instanceof String folder)) continue;
            for (var row : files.getOrDefault("resources/" + folder + "/adapters.yaml", List.of())) {
                if (!(row instanceof Map<?, ?> adapter) || !(adapter.get("import_url") instanceof String url)) continue;
                var uri = SchoolInstallation.parse(url);
                String domain = SchoolInstallation.domain(uri);
                if (domain == null) continue;
                domains.merge(domain, name, (a, b) -> a.equals(b) ? a : "");
                var installation = SchoolInstallation.normalize(uri, directory);
                if (installation != null) candidates.merge(new Key(name, installation.auth()), installation,
                        (a, b) -> ORDER.compare(a, b) <= 0 ? a : b);
            }
        }
        domains.values().removeIf(String::isEmpty);
        if (domains.size() < 50) throw new IOException("Too few domains");
        return new SchoolWarehouse(domains, candidates);
    }
}
