import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.spi.ToolProvider;
import java.util.stream.Stream;

/**
 * Second half of the installer build (profile "package"), run by Maven with
 * the build JDK as a single-file program:
 *
 * <pre>
 * java tools/AotPackage.java &lt;app-image dir&gt; &lt;app name&gt; &lt;installer args file&gt; [skip]
 * </pre>
 *
 * 1. Trains an AOT cache (JEP 514/515) with the packaged launcher: the app
 * starts with -Dphotoslide.aotTraining=true (see org.photoslide.AotTraining),
 * renders all tools and quits; a second launcher run assembles the cache.
 * Two steps, because the jlink runtime has no bin/java for the one-step
 * workflow (-XX:AOTCacheOutput).
 * 2. Adds -XX:AOTCache=$APPDIR/photoslide.aot to the launcher's .cfg.
 * 3. Builds the installer from the app image (jpackage --app-image).
 *
 * 4. Sets the file times in the DMG / DEB again (jpackage does not keep them).
 *
 * The JVM only uses the cache if the jars have the same size and
 * modification time as in training, so all files get a fixed time; copying
 * the app from the DMG (Finder) and installing the DEB keep it. Not on
 * Windows: the MSI keeps file times only in local time, the cache would not
 * be used. If the training fails, the installer is built without a cache
 * (the app then starts as before) and the build goes on.
 */
public class AotPackage {

    private static final String CACHE = "photoslide.aot";
    private static final FileTime FIXED_TIME = FileTime.from(Instant.parse("2020-01-01T00:00:00Z"));
    private static final long TRAINING_MINUTES = 6;

    public static void main(String[] args) throws Exception {
        Path images = Path.of(args[0]);
        String name = args[1];
        String installerArgs = args[2];
        boolean skip = args.length > 3 && Boolean.parseBoolean(args[3]);
        Layout l = Layout.of(images, name);
        if (skip) {
            log("AOT cache skipped (photoslide.aot.skip)");
        } else if (l.windows) {
            // the MSI stores file times in local time without a zone: after installing, the
            // times of the jars differ and the JVM would never use the cache
            log("AOT cache skipped on Windows (MSI does not keep the file times)");
        } else {
            try {
                train(l);
            } catch (IOException | InterruptedException | RuntimeException ex) {
                log("AOT cache not created, the installer is built without it: " + ex);
                Files.deleteIfExists(l.appDir.resolve(CACHE));
            }
        }
        int rc = ToolProvider.findFirst("jpackage").orElseThrow()
                .run(System.out, System.err, "@" + installerArgs, "--app-image", l.image.toString());
        if (rc != 0) {
            throw new IllegalStateException("jpackage failed: " + rc);
        }
        if (Files.isRegularFile(l.appDir.resolve(CACHE))) {
            // jpackage copies the app image without its file times: set them in the installer again
            Path dest = Path.of(option(installerArgs, "--dest"));
            try {
                if (l.mac) {
                    for (Path dmg : list(dest, ".dmg")) {
                        pinTimesInDmg(dmg);
                    }
                } else {
                    for (Path deb : list(dest, ".deb")) {
                        pinTimesInDeb(deb);
                    }
                }
            } catch (IOException | InterruptedException | RuntimeException ex) {
                log("file times in the installer not set, the app starts without the AOT cache: " + ex);
            }
        }
    }

    /** Converts the DMG to read/write, sets the times of the app's files and compresses it again. */
    private static void pinTimesInDmg(Path dmg) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory("photoslide-dmg");
        try {
            pinTimesInDmg(dmg, work);
        } finally {
            deleteTree(work);
        }
    }

    private static void pinTimesInDmg(Path dmg, Path work) throws IOException, InterruptedException {
        Path rw = work.resolve("rw.dmg");
        Path mount = work.resolve("mnt");
        Path out = work.resolve("out.dmg");
        exec("hdiutil", "convert", dmg.toString(), "-format", "UDRW", "-o", rw.toString());
        exec("hdiutil", "attach", "-nobrowse", "-noautoopen", "-mountpoint", mount.toString(), rw.toString());
        try {
            try (Stream<Path> s = Files.list(mount)) {
                for (Path app : (Iterable<Path>) s.filter(p -> p.toString().endsWith(".app"))::iterator) {
                    pinTimes(app);
                }
            }
        } finally {
            exec("hdiutil", "detach", mount.toString());
        }
        exec("hdiutil", "convert", rw.toString(), "-format", "UDZO", "-imagekey", "zlib-level=9", "-o", out.toString());
        Files.move(out, dmg, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        log("file times set in " + dmg);
    }

    /** Unpacks the DEB, sets the times of all files and packs it again. */
    private static void pinTimesInDeb(Path deb) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory("photoslide-deb");
        try {
            pinTimesInDeb(deb, work);
        } finally {
            deleteTree(work);
        }
    }

    private static void pinTimesInDeb(Path deb, Path work) throws IOException, InterruptedException {
        Path root = work.resolve("root");
        Path out = work.resolve("out.deb");
        exec("dpkg-deb", "-R", deb.toString(), root.toString());
        pinTimes(root);
        if (onPath("fakeroot")) {
            exec("fakeroot", "dpkg-deb", "-b", root.toString(), out.toString());
        } else {
            exec("dpkg-deb", "--root-owner-group", "-b", root.toString(), out.toString());
        }
        Files.move(out, deb, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        log("file times set in " + deb);
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static void exec(String... cmd) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(cmd).inheritIO().start();
        if (p.waitFor() != 0) {
            throw new IOException(String.join(" ", cmd) + " ended with " + p.exitValue());
        }
    }

    private static List<Path> list(Path dir, String suffix) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(suffix)).toList();
        }
    }

    /** Value of an option in a jpackage args file. */
    private static String option(String argsFile, String name) throws IOException {
        for (String line : Files.readAllLines(Path.of(argsFile))) {
            if (line.startsWith(name + " ")) {
                return line.substring(name.length() + 1).trim();
            }
        }
        throw new IOException(name + " missing in " + argsFile);
    }

    private static void train(Layout l) throws IOException, InterruptedException {
        pinTimes(l.image);
        Path work = Files.createTempDirectory("photoslide-aot");
        try {
            train(l, work);
        } finally {
            deleteTree(work);
        }
    }

    private static void train(Layout l, Path work) throws IOException, InterruptedException {
        Path conf = work.resolve("photoslide.aotconf");
        Path cache = l.appDir.resolve(CACHE);
        long t0 = System.nanoTime();
        run(l, work, "-XX:AOTMode=record -XX:AOTConfiguration=" + quote(conf)
                + " -Dphotoslide.aotTraining=true", true);
        if (!Files.isRegularFile(conf)) {
            throw new IOException("the training run wrote no AOT configuration");
        }
        log("AOT training run: " + (System.nanoTime() - t0) / 1_000_000_000 + " s");
        run(l, work, "-XX:AOTMode=create -XX:AOTConfiguration=" + quote(conf)
                + " -XX:AOTCache=" + quote(cache), false);
        if (!Files.isRegularFile(cache) || Files.size(cache) == 0) {
            throw new IOException("no AOT cache was created");
        }
        Files.setLastModifiedTime(cache, FIXED_TIME);
        addToConfig(l.cfg);
        resign(l);
        log("AOT cache " + cache + ": " + Files.size(cache) / (1024 * 1024) + " MB");
    }

    /** Starts the launcher with extra JVM options; the user's settings stay untouched (own home). */
    private static void run(Layout l, Path work, String options, boolean gui) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        if (gui && l.linux && System.getenv("DISPLAY") == null && onPath("xvfb-run")) {
            cmd.addAll(List.of("xvfb-run", "-a"));
        }
        cmd.add(l.launcher.toString());
        ProcessBuilder pb = new ProcessBuilder(cmd).inheritIO().directory(work.toFile());
        Map<String, String> env = pb.environment();
        Path home = work.resolve("home");
        Files.createDirectories(home);
        env.put("JAVA_TOOL_OPTIONS", options + " -Duser.home=" + quote(home));
        env.put("APPDATA", home.toString());
        Process p = pb.start();
        if (!p.waitFor(TRAINING_MINUTES, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            throw new IOException("launcher did not end within " + TRAINING_MINUTES + " minutes");
        }
        if (p.exitValue() != 0) {
            throw new IOException("launcher ended with " + p.exitValue());
        }
    }

    /** Same size and time of every file at training and after the installation. */
    private static void pinTimes(Path image) throws IOException {
        try (Stream<Path> s = Files.walk(image)) {
            for (Path f : (Iterable<Path>) s::iterator) {
                if (Files.isRegularFile(f, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    Files.setLastModifiedTime(f, FIXED_TIME);
                }
            }
        }
    }

    /** Adds the cache to the [JavaOptions] of the launcher configuration. */
    private static void addToConfig(Path cfg) throws IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(cfg));
        String option = "java-options=-XX:AOTCache=$APPDIR/" + CACHE;
        int section = lines.indexOf("[JavaOptions]");
        if (section < 0) {
            lines.add("[JavaOptions]");
            lines.add(option);
        } else {
            int at = section + 1;
            while (at < lines.size() && !lines.get(at).startsWith("[")) {
                at++;
            }
            lines.add(at, option);
        }
        Files.write(cfg, lines);
    }

    /** macOS: the changed bundle gets a new ad-hoc signature (jpackage signs the app image ad-hoc). */
    private static void resign(Layout l) throws IOException, InterruptedException {
        if (!l.mac) {
            return;
        }
        Process p = new ProcessBuilder("codesign", "--force", "--deep", "--sign", "-", l.image.toString())
                .inheritIO().start();
        if (p.waitFor() != 0) {
            throw new IOException("codesign failed");
        }
    }

    private static String quote(Path p) {
        String s = p.toAbsolutePath().toString();
        return s.contains(" ") ? '"' + s + '"' : s;
    }

    private static boolean onPath(String exe) {
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            if (Files.isExecutable(Path.of(dir, exe))) {
                return true;
            }
        }
        return false;
    }

    private static void log(String s) {
        System.out.println("[AotPackage] " + s);
    }

    /** Where jpackage puts launcher, configuration and jars on each platform. */
    private record Layout(Path image, Path launcher, Path appDir, Path cfg, boolean mac, boolean linux, boolean windows) {

        static Layout of(Path images, String name) {
            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            if (os.contains("mac")) {
                Path app = images.resolve(name + ".app");
                Path dir = app.resolve("Contents/app");
                return new Layout(app, app.resolve("Contents/MacOS/" + name), dir, dir.resolve(name + ".cfg"), true, false, false);
            }
            Path root = images.resolve(name);
            if (os.contains("win")) {
                Path dir = root.resolve("app");
                return new Layout(root, root.resolve(name + ".exe"), dir, dir.resolve(name + ".cfg"), false, false, true);
            }
            Path dir = root.resolve("lib/app");
            return new Layout(root, root.resolve("bin/" + name), dir, dir.resolve(name + ".cfg"), false, true, false);
        }
    }
}
