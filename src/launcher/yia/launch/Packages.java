package yia.launch;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static yia.launch.Fileset.*;

final class Packages {
    private Packages() {}

    record Artifact(String hash, long bytes, URI url) {
        String name() {
            return url.getPath().substring(url.getPath().lastIndexOf('/') + 1);
        }
        boolean valid(Path path) throws IOException {
            return Files.isRegularFile(path, NOFOLLOW_LINKS) && Files.size(path) == bytes && digest(path).equals(hash);
        }
    }

    static List<Artifact> lock() throws IOException {
        return lock(GameBuild.LEGACY);
    }

    static List<Artifact> lock(GameBuild build) throws IOException {
        require(build.tuned(),"No packages for this game profile.");
        var items = new ArrayList<Artifact>();
        for (String line : new String(resource("profiles/"+build.resourceName("packages.lock")), StandardCharsets.UTF_8).lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] fields = line.split(" +");
            require(fields.length == 3 && fields[0].matches("[a-f0-9]{64}"), "Invalid package lock");
            var asset = new Artifact(fields[0], Long.parseLong(fields[1]), URI.create(fields[2]));
            require(asset.name().matches("[A-Za-z0-9_.-]+\\.(zip|jar)") && trusted(asset.url), "Invalid release URL");
            items.add(asset);
        }
        int count = 4;
        require(items.size() == count && items.stream().map(Artifact::name).distinct().count() == count,
                "Incomplete package lock");
        return List.copyOf(items);
    }

    static boolean trusted(URI uri) {
        return "https".equals(uri.getScheme()) && uri.getUserInfo() == null && uri.getPort() == -1
                && uri.getHost() != null && Set.of("github.com", "objects.githubusercontent.com",
                "release-assets.githubusercontent.com", "repo.maven.apache.org").contains(uri.getHost());
    }

    static void transfer(InputStream input, OutputStream output, Artifact asset, Progress status) throws IOException {
        long received = 0;
        byte[] buf = new byte[65536];
        for (int n; (n = input.read(buf)) >= 0;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Download cancelled.");
            received += n;
            require(received <= asset.bytes, "Unexpected download size for " + asset.name());
            output.write(buf, 0, n);
            status.show("Downloading", asset.name(), received, asset.bytes);
        }
        require(received == asset.bytes, "Incomplete download of " + asset.name());
    }

    static void download(Artifact asset, Path temp, Progress status) throws IOException {
        URI source = asset.url;
        for (int redirects = 0; redirects <= 5; redirects++) {
            require(trusted(source), "Unexpected release host. Check the download links in the README.");
            var conn = (HttpURLConnection) source.toURL().openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Years-in-Autumn-Launcher/1");
            try {
                int code = conn.getResponseCode();
                if (Set.of(301,302,303,307,308).contains(code)) {
                    String location = conn.getHeaderField("Location");
                    require(location != null, "Missing release redirect.");
                    source = source.resolve(location);
                    continue;
                }
                require(code == 200, "Download failed for " + asset.name() + " (HTTP " + code + ").");
                try (var input = conn.getInputStream(); var output = Files.newOutputStream(temp)) {
                    transfer(input, output, asset, status);
                }
                return;
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Too many redirects for " + asset.name());
    }

    static List<Path> resolve(Path cache, boolean online, Progress progress) throws IOException {
        return resolve(cache,online,progress,GameBuild.LEGACY);
    }

    static List<Path> resolve(Path cache, boolean online, Progress progress, GameBuild build) throws IOException {
        directory(cache);
        var items = new ArrayList<Path>();
        for (var file : lock(build)) {
            Path path = cache.resolve(file.name());
            progress.stage("Verifying packages", file.name());
            if (!file.valid(path)) {
                require(!Files.exists(path, NOFOLLOW_LINKS),
                        "The file " + path + " failed verification. Remove it before retrying.");
                require(online, "Missing verified download " + path);
                Path temp = Files.createTempFile(cache, "download-", ".part");
                try {
                    download(file, temp, progress);
                    require(file.valid(temp), "SHA-256 mismatch for " + file.name() + ". Setup stopped.");
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            items.add(path);
        }
        return items;
    }

    static Path destination(Path root, String name) throws IOException {
        require(!name.isBlank() && !name.contains(":") && !name.contains("\\") && !name.startsWith("/"),
                "Invalid path in release archive.");
        for (String item : name.split("/", -1))
            require(!item.isBlank() && !item.equals("..") && !item.equals("."), "Unsafe path in release archive.");
        Path path = root.resolve(name).normalize();
        require(path.startsWith(root), "Unexpected archive destination.");
        return path;
    }

    // Only files inside the hash-pinned runtime trees are ever extracted. Ignore upstream
    // launchers, configuration tools, hooks in the game's Lua paths and uninstall scripts.
    static void optimizer(Path archive, Path stage, GameBuild build) throws IOException {
        require(build.tuned(), "Select a supported optimizer release.");
        int count = 0;
        try (var zip = new ZipFile(archive.toFile())) {
            for (var e : Collections.list(zip.entries())) {
                String n = e.getName();
                if (e.isDirectory() || !(n.startsWith("pzopt/") || n.startsWith("media/shaders/") ||
                        n.startsWith("media/ui/pzopt/"))) continue;
                Path output = destination(stage, n);
                directory(output.getParent());
                try (var in = zip.getInputStream(e)) {
                    Files.copy(in, output);
                }
                count++;
            }
        }
        require(count == (build==GameBuild.CURRENT ? 1916 : 1774), "Optimizer release layout changed.");
    }

    // The exact manifest bytes are pinned, including the indentation and order of its modules.
    // Select core + Standard and reproduce the canonical ASCII form used by the reference.
    static byte[] standard(byte[] manifest, GameBuild build) throws IOException {
        require(build.tuned(), "Expected a tuned build.");
        boolean current=build==GameBuild.CURRENT;
        require(digest(manifest).equals(current ?
                "ccaba42bd3b4bb7427b3c162dc300e839265ce7acea8bb84089637b5c7b026ab" :
                "e3e78b64e7c51cfdef20309c70013beb9362cf831ed66a399b84b49664b4d476"),
                "Unexpected MiniDoraCat manifest.");
        String doc = new String(manifest, StandardCharsets.UTF_8);
        // Only use the cross-platform agent. Omit the Windows loader and legacy uninstall data.
        doc = doc.substring(0, doc.indexOf("  \"loader\"")) +
                doc.substring(doc.indexOf("  \"modules\""), doc.indexOf(",\n  \"legacyPackages\"")) + "\n}\n";
        require(digest(doc.getBytes(StandardCharsets.UTF_8))
                         .equals(current ?
                        "52628f3b42f79b7d4bc4c236c382e0089aa10ac266cef6667a6ebc63cd95def9" :
                        "7a191ac0090b38e1e9ce9403df7778073ba003128dcc8a37517069fd14d39cc7"),
                "MiniDoraCat cross-platform metadata differs from the reference.");
        String[] parts = doc.split("\n    \\{\n      \"id\": \"", -1);
        require(parts.length == 6 && parts[1].startsWith("core\"") && parts[3].startsWith("client-fixes-standard\""),
                "MiniDoraCat module list changed.");
        String prefix = "\n    {\n      \"id\": \"";
        String selected = parts[0].replace("\"source\": \"MinidoracatClientPatches.jar\"",
                "\"path\": \".mdc-patches/MinidoracatClientPatches.jar\"") +
                prefix + parts[1] + prefix + parts[3].stripTrailing().replaceFirst(",$", "") + "\n  ]\n}";
        var ascii = new StringBuilder();
        for (char c : selected.toCharArray()) {
            if (c > 127) ascii.append(String.format(Locale.ROOT, "\\u%04x", (int)c));
            else ascii.append(c);
        }
        return ascii.toString().getBytes(StandardCharsets.US_ASCII);
    }

    static void standard(Path archive, Path stage, GameBuild build) throws IOException {
        Path dir = Files.createDirectory(stage.resolve(".mdc-patches"));
        try (var zip = new ZipFile(archive.toFile());
             var in = zip.getInputStream(zip.getEntry("MinidoracatClientPatches.jar"));
             var manifest = zip.getInputStream(zip.getEntry("manifest.json"))) {
            Files.copy(in, dir.resolve("MinidoracatClientPatches.jar"));
            Files.write(dir.resolve("state.json"), standard(manifest.readAllBytes(), build), StandardOpenOption.CREATE_NEW);
        }
    }
}
