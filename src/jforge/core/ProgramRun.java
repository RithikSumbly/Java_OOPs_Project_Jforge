package jforge.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class ProgramRun {
    public static final class Result {
        public final String state, stdout, stderr;
        public final int exitCode;
        public final long millis;

        Result(String state, int exitCode, long millis, OutputBuffer out, OutputBuffer err) {
            this.state = state;
            this.exitCode = exitCode;
            this.millis = millis;
            stdout = out.contents();
            stderr = err.contents();
        }
    }

    private volatile boolean cancelled;
    private Process active;
    private final LinkedList<String> input = new LinkedList<>();
    private boolean accepting, eof;

    public boolean cancelled() { return cancelled; }

    public synchronized void stop() {
        cancelled = true;
        accepting = false;
        notifyAll();
    }

    public synchronized boolean send(String line) {
        if (!accepting || eof || input.size() >= 100) return false;
        input.add(line + "\n");
        notifyAll();
        return true;
    }

    public synchronized void finishInput() {
        eof = true;
        notifyAll();
    }

    public synchronized boolean acceptsInput() { return accepting && !eof; }

    private synchronized String nextLine(Process process) throws InterruptedException {
        while (process == active && !cancelled && input.isEmpty() && !eof) wait();
        if (process != active || cancelled || input.isEmpty()) return null;
        return input.removeFirst();
    }

    public Result execute(Path classes, Path directory, String main, String testInput, long timeoutMs,
                          Consumer<String> output) throws IOException, InterruptedException {
        boolean interactive = testInput == null;
        String binary = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        String java = Path.of(System.getProperty("java.home"), "bin", binary).toString();
        ProcessBuilder builder = new ProcessBuilder(java, "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
                "-Dstderr.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "-Dsun.stderr.encoding=UTF-8", "-cp", classes.toString(), main);
        builder.directory(directory.toFile()).redirectErrorStream(interactive);
        OutputBuffer out = new OutputBuffer(false), err = new OutputBuffer(false);
        long start = System.nanoTime();
        Process process;
        synchronized (this) {
            if (cancelled) return new Result("Stopped", -1, 0, out, err);
            process = builder.start();
            active = process;
            input.clear();
            eof = false;
            accepting = interactive;
        }
        Thread stdout = reader(process.getInputStream(), out, output);
        Thread stderr = interactive ? null : reader(process.getErrorStream(), err, null);
        Thread writer = new Thread(() -> {
            try (Writer pipe = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8)) {
                if (interactive) {
                    String line;
                    while ((line = nextLine(process)) != null) {
                        pipe.write(line);
                        pipe.flush();
                    }
                } else {
                    pipe.write(testInput);
                }
            } catch (IOException ex) {
                if (interactive && process.isAlive() && !cancelled && output != null) output.accept("\n[Input closed]\n");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }, "jforge-stdin");
        writer.setDaemon(true);
        writer.start();
        String state = "Exited";
        try {
            while (!process.waitFor(40, TimeUnit.MILLISECONDS)) {
                if (cancelled || (timeoutMs > 0 && elapsed(start) >= timeoutMs)) {
                    state = cancelled ? "Stopped" : "Timed out";
                    terminate(process);
                    break;
                }
            }
            if (cancelled) state = "Stopped";
            stdout.join(1000);
            if (stderr != null) stderr.join(1000);
            if (!interactive && state.equals("Exited") && (stdout.isAlive() || stderr.isAlive())) state = "Output incomplete";
            if (!interactive && state.equals("Exited") && (out.clipped() || err.clipped())) state = "Output limit";
            return new Result(state, process.exitValue(), elapsed(start), out, err);
        } finally {
            synchronized (this) {
                accepting = false;
                active = null;
                input.clear();
                notifyAll();
            }
            if (process.isAlive()) terminate(process);
            writer.interrupt();
        }
    }

    private static Thread reader(InputStream pipe, OutputBuffer capture, Consumer<String> live) {
        Thread thread = new Thread(() -> {
            try (Reader reader = new InputStreamReader(pipe, StandardCharsets.UTF_8)) {
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    String chunk = new String(buffer, 0, count);
                    capture.append(chunk);
                    if (live != null) live.accept(chunk);
                }
            } catch (IOException ex) {
                if (live != null) live.accept("\n[Output closed: " + ex.getMessage() + "]\n");
            }
        }, "jforge-output");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }

    private static void terminate(Process process) throws InterruptedException {
        process.destroy();
        if (!process.waitFor(250, TimeUnit.MILLISECONDS)) process.destroyForcibly();
        process.waitFor();
    }
}
