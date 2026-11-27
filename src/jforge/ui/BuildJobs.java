package jforge.ui;

import jforge.core.*;
import jforge.editor.*;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

final class BuildJobs {
    enum Mode { COMPILE, RUN, TEST }
    private final Workbench ui;
    private ProgramRun active;
    private Thread worker;
    private String previousMain;

    BuildJobs(Workbench ui) { this.ui = ui; }
    boolean busy() { return active != null; }

    void start(Mode mode) {
        if (busy() || !ui.prepareBuild()) return;
        Path scope = ui.scope();
        boolean project = scope != null && scope.equals(ui.project());
        Editor editor = ui.editor();
        Path selected = editor == null ? null : editor.file();
        if (scope == null) { ui.status("Open a project or save a Java file first."); return; }
        TestPane tests = ui.results.tests;
        List<LabCase> cases = tests.copy();
        if (mode == Mode.TEST && cases.isEmpty()) {
            ui.results.setSelectedIndex(2);
            ui.status("Add a test case to run this suite.");
            return;
        }
        LabCase.Comparison compare = tests.comparison();
        long limit = tests.limit();
        ProgramRun run = new ProgramRun();
        active = run;
        ui.setBusy(true);
        ui.results.problems(List.of());
        ui.results.console.clear();
        ui.results.console.session(run);
        ui.results.setSelectedIndex(mode == Mode.TEST ? 2 : 0);
        if (mode == Mode.TEST) tests.reset("Queued");
        ui.status("Compiling " + scope.getFileName() + "…");
        long started = System.currentTimeMillis();
        worker = new Thread(() -> {
            try {
                List<Path> files = project ? FilesSupport.sources(scope) : List.of(scope);
                Path sourceRoot = project ? scope : JavaText.sourceRoot(scope, Files.readString(scope));
                ui.results.console.append("Compiling " + files.size() + (files.size() == 1 ? " source" : " sources") + "…\n");
                try (Build build = Build.compile(files, sourceRoot)) {
                    SwingUtilities.invokeLater(() -> ui.results.problems(build.problems()));
                    if (run.cancelled()) { post("Stopped."); return; }
                    if (!build.successful()) {
                        String message = "Build failed · " + build.problems().size() + " diagnostic(s)";
                        ui.results.console.append(message + "\n");
                        SwingUtilities.invokeLater(() -> ui.results.setSelectedIndex(1));
                        record(started, displayName(scope), "Failed", "Build failed", System.currentTimeMillis() - started, "");
                        post(message);
                        return;
                    }
                    ui.results.console.append("Build successful.\n");
                    if (mode == Mode.COMPILE) { post("Build successful."); return; }
                    if (build.mains().isEmpty()) { post("Build successful. No public static void main(String[]) found."); return; }
                    String main = choose(build, selected);
                    if (main == null || run.cancelled()) { post("Run cancelled."); return; }
                    SwingUtilities.invokeLater(() -> { ui.setEditorLock(false); ui.actions.enabled(); });
                    Path dir = project ? scope : scope.getParent();
                    if (mode == Mode.TEST) runCases(run, build, dir, main, cases, compare, limit);
                    else {
                        ui.results.console.append("Running " + main + "\n\n");
                        post("Running " + main);
                        ProgramRun.Result r = run.execute(build.classes(), dir, main, null, 0, ui.results.console::append);
                        String outcome = r.state.equals("Exited") && r.exitCode != 0 ? "Runtime error" : r.state;
                        String message = outcome + " · code " + r.exitCode + " · " + r.millis + " ms";
                        ui.results.console.append("\n\n" + message + "\n");
                        record(started, main, "Passed", outcome, r.millis, Integer.toString(r.exitCode));
                        post(message);
                    }
                }
            } catch (IOException | RuntimeException ex) {
                String message = "Operation failed: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage());
                ui.results.console.append(message + "\n");
                post(message);
                SwingUtilities.invokeLater(() -> ui.dialogs.error(ui, message));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                post("Operation interrupted.");
            } finally {
                SwingUtilities.invokeLater(() -> {
                    if (mode == Mode.TEST) tests.finishPending(run.cancelled() ? "Stopped" : "Not run");
                    active = null;
                    worker = null;
                    ui.results.console.session(null);
                    ui.setBusy(false);
                    ui.jobFinished();
                });
            }
        }, "jforge-build");
        worker.start();
    }

    private static String displayName(Path path) { return path.getFileName() == null ? path.toString() : path.getFileName().toString(); }

    private String choose(Build build, Path selected) throws InterruptedException {
        Map<String, Path> mains = build.mains();
        if (mains.size() == 1) return mains.keySet().iterator().next();
        AtomicReference<String> answer = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> {
                if (active.cancelled()) return;
                String initial = mains.containsKey(previousMain == null ? "" : previousMain)
                        ? previousMain : mains.keySet().iterator().next();
                for (Map.Entry<String, Path> entry : mains.entrySet())
                    if (entry.getValue().equals(selected)) { initial = entry.getKey(); break; }
                previousMain = ui.dialogs.select(ui, "Select main class", "Entry point for this run",
                        mains.keySet().toArray(new String[0]), initial);
                answer.set(previousMain);
            });
        } catch (InvocationTargetException ex) { throw new IllegalStateException("Could not select a main class.", ex.getCause()); }
        return answer.get();
    }

    private void runCases(ProgramRun run, Build build, Path dir, String main, List<LabCase> cases,
                          LabCase.Comparison compare, long limit) throws IOException, InterruptedException {
        int passed = 0;
        for (int i = 0; i < cases.size() && !run.cancelled(); i++) {
            int index = i;
            LabCase c = cases.get(i);
            post("Testing " + main + " · " + (i + 1) + " of " + cases.size());
            long started = System.currentTimeMillis();
            ProgramRun.Result r = run.execute(build.classes(), dir, main, c.input, limit, null);
            String verdict = c.verdict(r, compare);
            if (verdict.equals("Passed")) passed++;
            SwingUtilities.invokeLater(() -> ui.results.tests.outcome(index, verdict, r));
            record(started, main + " / " + c.name, "Passed", verdict, r.millis, Integer.toString(r.exitCode));
        }
        post(run.cancelled() ? "Test run stopped." : passed + " of " + cases.size() + " cases passed.");
    }

    private void record(long started, String name, String build, String outcome, long duration, String exit) throws IOException {
        ui.store.record(new LocalStore.RunRecord(started, name, build, outcome, duration, exit));
        SwingUtilities.invokeLater(() -> {
            try { ui.results.history(); }
            catch (IOException ex) { ui.dialogs.error(ui, ex.getMessage()); }
        });
    }
    private void post(String message) { SwingUtilities.invokeLater(() -> ui.status(message)); }
    void stop() {
        if (active != null) { active.stop(); ui.status("Stopping…"); }
    }
}
