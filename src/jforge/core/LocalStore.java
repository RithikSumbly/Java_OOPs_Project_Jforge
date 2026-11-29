package jforge.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class LocalStore {
    public static final class RunRecord {
        public final long time, duration;
        public final String target, build, outcome, exit;
        public RunRecord(long time, String target, String build, String outcome, long duration, String exit) {
            this.time = time;
            this.target = target;
            this.build = build;
            this.outcome = outcome;
            this.duration = duration;
            this.exit = exit;
        }
    }

    private final Path data;
    private final Properties settings;
    public LocalStore(Path data) throws IOException {
        this.data = data;
        Files.createDirectories(data);
        settings = read(data.resolve("settings.properties"));
    }

    private static Properties read(Path path) throws IOException {
        Properties p = new Properties();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                p.load(r);
            } catch (IllegalArgumentException ex) {
                throw new IOException("Cannot read settings in " + path.getFileName(), ex);
            }
        }
        return p;
    }

    private static void write(Path path, Properties p) throws IOException {
        Files.createDirectories(path.getParent());
        StringWriter s = new StringWriter();
        p.store(s, null);
        FilesSupport.write(path, s.toString());
    }

    public String setting(String key, String fallback) { return settings.getProperty(key, fallback); }
    public void setting(String key, boolean value) throws IOException {
        settings.setProperty(key, Boolean.toString(value));
        write(data.resolve("settings.properties"), settings);
    }

    public List<Path> recent(String group) {
        LinkedList<Path> paths = new LinkedList<>();
        for (int i = 0; i < 12; i++) {
            String path = settings.getProperty(group + "." + i);
            if (path != null) paths.add(Path.of(path));
        }
        return paths;
    }

    public void remember(String group, Path file) throws IOException {
        List<Path> paths = recent(group);
        paths.remove(file);
        paths.add(0, file);
        for (int i = 0; i < Math.min(12, paths.size()); i++) settings.setProperty(group + "." + i, paths.get(i).toString());
        write(data.resolve("settings.properties"), settings);
    }

    private Path scope(Path source) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(source.toAbsolutePath().normalize()
                    .toString().getBytes(StandardCharsets.UTF_8));
            return data.resolve("workspaces").resolve(HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the JDK.", ex);
        }
    }

    public List<LabCase> cases(Path key) throws IOException {
        Path saved = scope(key).resolve("cases.properties");
        if (!Files.exists(saved) && Files.isDirectory(key)) saved = key.resolve("jforge-cases.properties");
        Properties p = read(saved);
        List<LabCase> list = new ArrayList<>();
        try {
            int n = Integer.parseInt(p.getProperty("count", "0"));
            if (n < 0) throw new IllegalArgumentException("Case count must be zero or greater.");
            for (int i = 0; i < n; i++) list.add(new LabCase(p.getProperty(i + ".name", ""),
                    p.getProperty(i + ".input", ""), p.getProperty(i + ".expected", "")));
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid test cases in " + saved.getFileName() + ": " + ex.getMessage(), ex);
        }
        return list;
    }

    public void saveCases(Path key, List<LabCase> cases) throws IOException {
        Properties p = new Properties();
        p.setProperty("count", Integer.toString(cases.size()));
        for (int i = 0; i < cases.size(); i++) {
            LabCase c = cases.get(i);
            p.setProperty(i + ".name", c.name);
            p.setProperty(i + ".input", c.input);
            p.setProperty(i + ".expected", c.expected);
        }
        write(scope(key).resolve("cases.properties"), p);
    }

    public List<RunRecord> history() throws IOException {
        Properties p = read(data.resolve("history.properties"));
        List<RunRecord> list = new ArrayList<>();
        try {
            for (int i = 0; p.containsKey(i + ".target"); i++) {
                String k = i + ".";
                list.add(new RunRecord(Long.parseLong(p.getProperty(k + "time")), p.getProperty(k + "target"),
                        p.getProperty(k + "build"), p.getProperty(k + "outcome"),
                        Long.parseLong(p.getProperty(k + "duration")), p.getProperty(k + "exit", "")));
            }
        } catch (NumberFormatException ex) {
            throw new IOException("Invalid run history.", ex);
        }
        return list;
    }

    public void record(RunRecord entry) throws IOException {
        List<RunRecord> rows = history();
        rows.add(0, entry);
        Properties p = new Properties();
        for (int i = 0; i < Math.min(200, rows.size()); i++) {
            RunRecord r = rows.get(i);
            String k = i + ".";
            p.setProperty(k + "time", Long.toString(r.time));
            p.setProperty(k + "target", r.target);
            p.setProperty(k + "build", r.build);
            p.setProperty(k + "outcome", r.outcome);
            p.setProperty(k + "duration", Long.toString(r.duration));
            p.setProperty(k + "exit", r.exit);
        }
        write(data.resolve("history.properties"), p);
    }

    public String snapshot(Path project, Map<Path, String> sources) throws IOException {
        if (sources.isEmpty()) throw new IOException("There are no source files to snapshot.");
        Properties p = new Properties();
        for (Map.Entry<Path, String> item : sources.entrySet()) {
            if (!item.getKey().startsWith(project)) throw new IOException("Source is outside this project.");
            p.setProperty(project.relativize(item.getKey()).toString(), item.getValue());
        }
        String id = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"))
                + " " + UUID.randomUUID().toString().substring(0, 8);
        write(scope(project).resolve("snapshots").resolve(id + ".properties"), p);
        return id;
    }

    public List<String> snapshots(Path project) throws IOException {
        List<String> names = new ArrayList<>();
        Path dir = scope(project).resolve("snapshots");
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.properties")) {
                for (Path path : stream) {
                    String file = path.getFileName().toString();
                    names.add(file.substring(0, file.length() - ".properties".length()));
                }
            }
        }
        names.sort(Comparator.reverseOrder());
        return names;
    }

    public Map<Path, String> restore(Path project, String id) throws IOException {
        if (!snapshots(project).contains(id)) throw new IOException("This snapshot is unavailable.");
        Properties p = read(scope(project).resolve("snapshots").resolve(id + ".properties"));
        Map<Path, String> copies = new TreeMap<>();
        for (String name : p.stringPropertyNames()) {
            Path file = project.resolve(name).normalize();
            Path ancestor = file;
            while (ancestor != null && !Files.exists(ancestor, LinkOption.NOFOLLOW_LINKS)) ancestor = ancestor.getParent();
            if (!file.startsWith(project) || ancestor == null || !ancestor.toRealPath().startsWith(project)
                    || !FilesSupport.javaFile(file)) throw new IOException("Invalid source path in snapshot: " + name);
            copies.put(file, p.getProperty(name));
        }
        return copies;
    }
}
