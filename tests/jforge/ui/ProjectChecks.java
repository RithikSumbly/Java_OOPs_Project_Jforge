package jforge.ui;

import jforge.core.*;
import jforge.editor.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.swing.*;

public final class ProjectChecks {
    private static final class Answers extends Dialogs {
        Path path;
        String answer, selected, newName, lastError = "", lastChoice = "";
        LabCase caseForm;
        @Override boolean form(Component p, String title, Object content) {
            Object[] fields = (Object[])content;
            if (title.equals("New Java file")) {
                ((JTextField)fields[3]).setText("Hello");
                return true;
            }
            if (caseForm != null) {
                ((JTextField)fields[1]).setText(caseForm.name);
                ((JTextArea)((JScrollPane)fields[3]).getViewport().getView()).setText(caseForm.input);
                ((JTextArea)((JScrollPane)fields[5]).getViewport().getView()).setText(caseForm.expected);
                caseForm = null;
                return true;
            }
            return false;
        }
        @Override Path file(Component p, String title, Path start, boolean folder, boolean save) { Path result = path; path = null; return result; }
        @Override String choice(Component p, String title, String text, String preferred, String... options) {
            lastChoice = text;
            String result = answer == null ? preferred : answer; answer = null; return result;
        }
        @Override String select(Component p, String title, String prompt, String[] values, String initial) {
            String result = selected == null ? initial : selected; selected = null; return result;
        }
        @Override String name(Component p, String title, String prompt, String initial) { return newName; }
        @Override void error(Component p, String message) { lastError = message; }
    }

    private final Answers answers = new Answers();
    private final Path temp, data, lab, main, helper, images;
    private Workbench ui;
    private JRootPane root;
    private int passed;

    private ProjectChecks(Path temp, Path images) {
        this.temp = temp; this.images = images;
        data = temp.resolve("app data");
        lab = temp.resolve("NumberLab");
        main = lab.resolve("src/lab/NumberLab.java");
        helper = lab.resolve("src/lab/Factorial.java");
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("jforge-checks-");
        ProjectChecks checks = new ProjectChecks(temp, args.length == 0 ? null : Path.of(args[0]));
        try {
            checks.run();
            System.out.println("Passed " + checks.passed + " checks on Java " + System.getProperty("java.version") + ".");
        } finally {
            if (checks.ui != null) edt(() -> { checks.ui.results.console.shutdown(); checks.ui.jobs.stop(); return null; });
            FilesSupport.removeTree(temp);
        }
    }

    private static <T> T edt(Callable<T> function) throws Exception {
        FutureTask<T> task = new FutureTask<>(function);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
    private void check(String name, boolean good) {
        if (!good) throw new AssertionError(name + " (last dialog: " + answers.lastError + ")");
        passed++;
        System.out.println("PASS  " + name);
    }
    private void action(String name) throws Exception {
        edt(() -> {
            Action act = ui.actions.get(name);
            if (!act.isEnabled()) throw new AssertionError("Disabled action: " + name);
            act.actionPerformed(new ActionEvent(ui, ActionEvent.ACTION_PERFORMED, name));
            return null;
        });
    }
    private static void until(Callable<Boolean> predicate) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!edt(predicate)) {
            if (System.nanoTime() >= deadline) throw new AssertionError("Timed out waiting for the UI.");
            Thread.sleep(20);
        }
    }
    private void idle() throws Exception { until(() -> !ui.jobs.busy()); }
    private String output() throws Exception { return edt(() -> ui.results.console.contents()); }
    private void open(Path file) throws Exception { edt(() -> { ui.open(file); return null; }); }
    private void change(String source) throws Exception { edt(() -> { ui.editor().restoreText(source); return null; }); }

    private void start() throws Exception {
        edt(() -> {
            LocalStore store = new LocalStore(data);
            Theme.apply(Boolean.parseBoolean(store.setting("dark", "false")));
            ui = new Workbench(store, answers);
            root = new JRootPane();
            root.setJMenuBar(ui.menu());
            root.setContentPane(ui);
            root.setSize(1120, 728);
            layout(root);
            ui.fitDividers(); layout(root);
            return null;
        });
    }
    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) if (child instanceof Container && child.isVisible()) layout((Container)child);
    }
    private static <T extends Component> T control(Container c, Class<T> type, java.util.function.Predicate<T> match) {
        for (Component child : c.getComponents()) {
            if (type.isInstance(child) && match.test(type.cast(child))) return type.cast(child);
            if (child instanceof Container) {
                T found = control((Container)child, type, match);
                if (found != null) return found;
            }
        }
        return null;
    }
    private void testButton(String caption) throws Exception {
        edt(() -> { control(ui.results.tests, JButton.class, b -> caption.equals(b.getText())).doClick(); return null; });
    }
    private JButton closeButton(Editor editor) {
        Container header = (Container)ui.tabs.getTabComponentAt(ui.tabs.indexOfComponent(editor));
        return control(header, JButton.class, b -> "×".equals(b.getText()));
    }
    private void clickClose(Editor editor, String choice) throws Exception {
        edt(() -> { answers.answer = choice; closeButton(editor).doClick(0); return null; });
    }

    private void checkBackgroundClose() throws Exception {
        Path studentFile = temp.resolve("Student.java"), mainFile = temp.resolve("Main.java");
        String original = "class Student {}\n", edited = "class Student { int id; }\n";
        Files.writeString(studentFile, original);
        Files.writeString(mainFile, "class Main {}\n");
        open(studentFile);
        Editor student = edt(ui::editor);
        change(edited);
        open(mainFile);
        Editor active = edt(ui::editor);
        change("class Main { int total; }\n");

        clickClose(student, "Cancel");
        check("Cancel on the background Student.java tab names Student.java and keeps both edits",
                "Save changes to Student.java?".equals(answers.lastChoice) && Files.readString(studentFile).equals(original)
                && edt(() -> ui.tabs.getTabCount() == 2 && ui.editor() == active && active.dirty()
                        && ui.tabs.indexOfComponent(student) >= 0 && student.dirty() && student.text().equals(edited)));
        clickClose(student, "Discard");
        check("Discard on a background tab closes only that file and keeps its disk copy",
                Files.readString(studentFile).equals(original)
                && edt(() -> ui.tabs.getTabCount() == 1 && ui.editor() == active && active.dirty()));

        open(studentFile);
        Editor reopened = edt(ui::editor);
        change(edited);
        open(mainFile);
        clickClose(reopened, "Save");
        check("Save on a background tab writes only its own file",
                Files.readString(studentFile).equals(edited) && Files.readString(mainFile).equals("class Main {}\n")
                && edt(() -> ui.tabs.getTabCount() == 1 && ui.editor() == active && active.dirty()));
        answers.answer = "Discard"; action("Close tab");
    }
    private void capture(String filename) throws Exception {
        if (images == null) return;
        Files.createDirectories(images);
        edt(() -> {
            ui.results.console.flush();
            if (ui.editor() != null) ui.editor().colorize();
            layout(root); layout(root);
            BufferedImage image = new BufferedImage(root.getWidth() * 2, root.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.scale(2, 2);
            root.printAll(g);
            g.dispose();
            ImageIO.write(image, "png", images.resolve(filename + ".png").toFile());
            return null;
        });
    }

    private void run() throws Exception {
        Files.createDirectories(main.getParent());
        Path sample = Path.of("examples/NumberLab");
        Files.copy(sample.resolve("src/lab/NumberLab.java"), main);
        Files.copy(sample.resolve("src/lab/Factorial.java"), helper);
        Files.copy(sample.resolve("jforge-cases.properties"), lab.resolve("jforge-cases.properties"));
        start();
        checkBackgroundClose();
        check("Run and Stop are adjacent and the test panel offers Run Tests with F6", edt(() -> {
            JComponent toolbar = ui.actions.toolbar();
            JButton run = control(toolbar, JButton.class, b -> "Run".equals(b.getText()));
            JButton stop = control(toolbar, JButton.class, b -> "Stop".equals(b.getText()));
            Container row = run.getParent();
            return stop.getParent() == row && row.getComponentZOrder(stop) == row.getComponentZOrder(run) + 1
                    && control(toolbar, JButton.class, b -> "Run Tests".equals(b.getText())) == null
                    && control(ui.results.tests, JButton.class, b -> "Run Tests".equals(b.getText())) != null
                    && KeyStroke.getKeyStroke("F6").equals(ui.actions.get("Run Tests").getValue(Action.ACCELERATOR_KEY));
        }));
        Path hello = temp.resolve("Hello.java");
        action("New file");
        answers.path = hello;
        action("Save");
        check("Create and save editable Java source", Files.readString(hello).contains("public class Hello"));
        action("Close tab"); open(hello);
        check("Reopen original source", edt(() -> ui.editor().text().equals(Files.readString(hello))));
        action("Run"); idle();
        check("Standalone Hello World launches and exits zero", output().contains("Hello, Java!") && output().contains("code 0"));
        edt(() -> {
            Editor e = ui.editor();
            if (!e.find("Hello, Java!")) throw new AssertionError("Cannot find text.");
            if (!e.component().getSelectedText().equals("Hello, Java!")) throw new AssertionError("Wrong selection.");
            e.replaceAll("Hello, Java!", "Replacement");
            return null;
        });
        check("Literal find and replace changes the buffer", edt(() -> ui.editor().text().contains("Replacement")));
        action("Undo");
        check("Undo restores an entire replacement in one action", edt(() -> ui.editor().text().contains("Hello, Java!")));
        action("Redo");
        edt(() -> { ui.editor().component().setCaretPosition(0); ui.editor().component().replaceSelection("// note\n"); return null; });
        action("Undo");
        check("Undo reverses a text edit", edt(() -> !ui.editor().text().contains("// note")));
        action("Redo");
        check("Redo restores the edit", edt(() -> ui.editor().text().contains("// note")));
        answers.answer = "Cancel"; action("Close tab");
        check("Cancel preserves the dirty tab", edt(() -> ui.tabs.getTabCount() == 1 && ui.editor().dirty()));
        answers.answer = "Discard"; action("Close tab");
        check("Discard closes only the buffer", edt(() -> ui.tabs.getTabCount() == 0) && !Files.readString(hello).contains("Replacement"));
        open(hello);
        change(Files.readString(hello).replace("Hello, Java!", "Saved on close"));
        answers.answer = "Save"; action("Close tab");
        check("Save on close writes the edited buffer", Files.readString(hello).contains("Saved on close"));
        open(hello);
        Path copy = temp.resolve("Copy.java");
        answers.path = copy; action("Save as");
        check("Save As creates an independent file", Files.exists(hello) && edt(() -> ui.editor().file().equals(copy.toRealPath())));
        answers.newName = "Renamed.java"; action("Rename file");
        check("Rename updates disk and tab", Files.exists(temp.resolve("Renamed.java")) && !Files.exists(copy)
                && edt(() -> ui.editor().name().equals("Renamed.java")
                        && closeButton(ui.editor()).getAccessibleContext().getAccessibleName().equals("Close Renamed.java")));
        open(temp.resolve("Absent.java"));
        check("Missing source shows an error and preserves the tab", answers.lastError.contains("Cannot open source")
                && edt(() -> ui.editor().name().equals("Renamed.java")));
        Path blocked = temp.resolve("Restricted.java");
        Files.createDirectory(blocked);
        open(blocked);
        check("An inaccessible source target leaves the active document intact", answers.lastError.contains("Choose a .java source file")
                && edt(() -> ui.editor().name().equals("Renamed.java")));
        if (blocked.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Path denied = temp.resolve("Denied.java");
            Files.writeString(denied, "class Denied {}");
            Files.setPosixFilePermissions(denied, Set.of());
            try {
                if (!Files.isReadable(denied)) {
                    open(denied);
                    check("A permission-denied file displays an open error", answers.lastError.contains("Cannot open source")
                            && edt(() -> ui.editor().name().equals("Renamed.java")));
                }
            } finally { Files.setPosixFilePermissions(denied, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); }
        }
        open(hello);
        String beforeExternalEdit = Files.readString(hello);
        change(beforeExternalEdit + "// in editor\n");
        Files.writeString(hello, beforeExternalEdit + "// on disk\n");
        answers.answer = "Cancel"; action("Save");
        check("Conflicting disk edits require explicit overwrite approval", Files.readString(hello).endsWith("// on disk\n")
                && edt(() -> ui.editor().dirty() && ui.editor().text().endsWith("// in editor\n")));
        answers.answer = "Discard"; action("Close tab");
        check("Bracket pairing and Enter produce an indented block", edt(() -> {
            Editor e = new Editor(null, "Edit.java", "", false, () -> {});
            for (String key : new String[]{"typed {", "ENTER"}) {
                Object command = e.component().getInputMap().get(KeyStroke.getKeyStroke(key));
                e.component().getActionMap().get(command).actionPerformed(new ActionEvent(e, 0, key));
            }
            return e.text().equals("{\n    \n}") && e.line() == 2 && e.column() == 5;
        }));
        edt(() -> { ui.openProject(lab); return null; }); open(helper); open(main);
        check("Open a project with two editor tabs", edt(() -> ui.project().equals(lab.toRealPath()) && ui.tabs.getTabCount() == 2));
        String valid = Files.readString(main);
        action("Compile"); idle();
        check("Valid multi-class named package compiles", edt(() -> ui.status().equals("Build successful.") && ui.results.problems().isEmpty()));
        action("Run");
        until(() -> ui.results.console.contents().contains("Number: ") && ui.results.console.input().isEnabled());
        check("Prompt without newline is visible before input", output().endsWith("Number: "));
        edt(() -> { ui.results.console.input().setText("5"); ui.results.console.input().postActionEvent(); return null; });
        idle();
        check("Interactive Scanner reads a line and prints 120", output().contains("120") && output().contains("code 0"));
        capture("interactive");
        String invalid = valid.replace("Factorial.of(number)", "Factorial.missing(number)");
        change(invalid);
        answers.answer = "Cancel"; action("Run");
        check("Cancelling save-before-build preserves source and skips the run", Files.readString(main).equals(valid) && edt(() -> !ui.jobs.busy()));
        action("Run"); idle();
        check("Failed rebuild reports real javac diagnostics and skips stale code", !output().contains("Running lab.")
                && edt(() -> ui.results.getSelectedIndex() == 1 && ui.results.problems().get(0).message.contains("missing")));
        edt(() -> {
            JTable problems = control(ui.results, JTable.class, t -> "Level".equals(t.getColumnName(0)));
            if (problems.getSelectedRow() < 0) throw new AssertionError("No compiler error selected.");
            problems.getActionMap().get("jump").actionPerformed(new ActionEvent(problems, 0, "jump"));
            return null;
        });
        check("Diagnostic navigation selects the reported file and line", edt(() -> ui.editor().file().equals(main.toRealPath())
                && ui.editor().line() == ui.results.problems().get(0).line));
        capture("diagnostic");
        change(valid); action("Save"); testButton("Run Tests"); idle();
        check("Four independent sample cases pass including 20 factorial", edt(() -> ui.status().equals("4 of 4 cases passed.")
                && ui.results.tests.status(3).equals("Passed")));
        capture("cases");
        open(helper);
        String correctHelper = Files.readString(helper);
        change(correctHelper.replace("long product", "int product"));
        action("Run Tests"); idle();
        check("A finished suite selects its first failing case and explains the mismatch", edt(() ->
                control(ui.results.tests, JTable.class, t -> "Case".equals(t.getColumnName(0))).getSelectedRow() == 2
                && control(ui.results.tests, JLabel.class, l ->
                        "Token 2: expected \"6227020800\", got \"1932053504\"".equals(l.getText())) != null));
        check("An int accumulator fails both large factorial cases and exposes the 13 factorial overflow", edt(() ->
                ui.status().equals("2 of 4 cases passed.") && ui.results.tests.status(2).equals("Failed")
                && ui.results.tests.status(3).equals("Failed")
                && control(ui.results.tests, JTextArea.class, a -> a.getText().contains("1932053504")) != null));
        capture("overflow");
        change(correctHelper); action("Save"); open(main);
        answers.caseForm = new LabCase("Extra case", "2\n", "Number: 2\n");
        testButton("Add");
        check("The test editor persists a new multiline case", ui.store.cases(lab.toRealPath()).get(4).expected.equals("Number: 2\n"));
        answers.caseForm = new LabCase("Edited case", "3\n", "Number: 6\n");
        testButton("Edit");
        check("Editing a test updates the selected row", ui.store.cases(lab.toRealPath()).get(4).name.equals("Edited case"));
        answers.answer = "Remove"; testButton("Remove");
        check("Removing a test persists the remaining suite", ui.store.cases(lab.toRealPath()).size() == 4);
        List<LabCase> varied = List.of(new LabCase("Mismatch", "5\n", "121"), new LabCase("Exception", "21\n", ""));
        ui.store.saveCases(lab.toRealPath(), varied);
        edt(() -> { ui.results.tests.load(null); ui.results.tests.load(ui.scope()); return null; });
        action("Run Tests"); idle();
        check("Mismatch and non-zero exit have distinct test results", edt(() -> ui.results.tests.status(0).equals("Failed")
                && ui.results.tests.status(1).equals("Runtime error")));
        action("Run");
        until(() -> ui.results.console.contents().contains("Number: ") && ui.results.console.input().isEnabled());
        edt(() -> { ui.results.console.input().setText("21"); ui.results.console.input().postActionEvent(); return null; }); idle();
        check("Runtime exception and nonzero exit reach the console", output().contains("IllegalArgumentException") && output().contains("code 1"));
        action("Save snapshot");
        change(valid.replace("Number: ", "Changed: "));
        answers.answer = "Restore"; action("Restore snapshot");
        check("Snapshot restores independent source contents", edt(() -> ui.existing(main.toRealPath()).text().equals(valid)));
        try (Build b = Build.compile(List.of(main), JavaText.sourceRoot(main, valid))) {
            check("A standalone packaged file resolves its sibling class", b.successful() && b.mains().containsKey("lab.NumberLab"));
        }
        action("Switch light / dark"); capture("dark");
        String loop = "public class Loop { public static void main(String[] a) { System.out.print(\"ready\"); while (true) {} } }";
        Path separate = temp.resolve("OtherLab"); Files.createDirectories(separate);
        Path loopFile = separate.resolve("Loop.java"); Files.writeString(loopFile, loop);
        edt(() -> { ui.openProject(separate); return null; }); open(loopFile);
        action("Run");
        until(() -> ui.results.console.contents().contains("ready"));
        check("EDT stays responsive and duplicate builds are disabled during an infinite loop", edt(() -> ui.jobs.busy()
                && !ui.actions.get("Run").isEnabled() && !closeButton(ui.editor()).isEnabled() && ui.actions.get("Stop").isEnabled()));
        action("Stop"); idle();
        check("Stop terminates an infinite child and restores Run", output().contains("Stopped") && edt(() -> ui.actions.get("Run").isEnabled()));
        String verbose = "public class Loop { public static void main(String[] a) { for(int i=0;i<40000;i++) System.out.println(\"long output line \" + i); } }";
        change(verbose); action("Run"); idle();
        String flood = output();
        check("Large output retains a bounded console tail", flood.length() <= OutputBuffer.LIMIT && flood.contains("39999") && flood.contains("code 0"));
        Files.writeString(loopFile, loop);
        try (Build build = Build.compile(List.of(loopFile), separate)) {
            ProgramRun runner = new ProgramRun();
            ProgramRun.Result r = runner.execute(build.classes(), separate, "Loop", "x".repeat(500000), 350, null);
            check("Timeout also works when a child never consumes a large input", r.state.equals("Timed out") && r.millis < 8000);
        }
        Files.writeString(loopFile, "public class Loop {public static void main(String[] a) throws Exception {System.out.print(System.in.readAllBytes().length);}}");
        try (Build build = Build.compile(List.of(loopFile), separate)) {
            ProgramRun.Result r = new ProgramRun().execute(build.classes(), separate, "Loop", "12345", 3000, null);
            check("Test input reaches EOF", r.stdout.equals("5") && r.exitCode == 0);
        }
        Files.writeString(loopFile, verbose);
        try (Build build = Build.compile(List.of(loopFile), separate)) {
            ProgramRun.Result r = new ProgramRun().execute(build.classes(), separate, "Loop", "", 8000, null);
            check("Test output overflow cannot pass on a matching prefix", r.state.equals("Output limit") && r.stdout.length() == OutputBuffer.LIMIT);
        }
        check("Exact keeps final newline and normalized mode compares tokens",
                !LabCase.Comparison.EXACT.matches("1\n", "1") && LabCase.Comparison.EXACT.matches("1\r\n", "1\n")
                && LabCase.Comparison.TOKENS.matches("2 \n 3", "2\t3") && !LabCase.Comparison.TOKENS.matches("2 3", "23"));
        check("Exact difference locates a missing newline after a Unicode character",
                LabCase.Comparison.EXACT.firstDifference("ok\r\n😀\n", "ok\n😀")
                        .equals("Line 2, column 2: expected newline, got end of output"));
        check("Token difference identifies extra output after matching tokens",
                LabCase.Comparison.TOKENS.firstDifference("one", "one  two")
                        .equals("Token 2: expected end of output, got \"two\""));
        Path invalidSuite = Files.createDirectory(temp.resolve("negative-case-count"));
        Files.writeString(invalidSuite.resolve("jforge-cases.properties"), "count=-1\n");
        try {
            ui.store.cases(invalidSuite);
            throw new AssertionError("Negative case count was accepted.");
        } catch (java.io.IOException ex) {
            check("Negative case counts produce a readable file error", ex.getMessage().contains("zero or greater"));
        }
        check("Comment statistics ignore quoted comment markers", JavaText.commentLines("String s=\"//\";\n/* start\nend */\n// last") == 3);
        String many = "/*" + "ordinary ".repeat(12000) + "*/";
        check("Long block comments tokenize without recursion overflow", JavaText.commentLines(many) == 1);
        Files.writeString(loopFile, "public class Loop { public static void main(String... args) {} static class Nested { public static void main(String[] a) {} } }");
        try (Build build = Build.compile(List.of(loopFile), separate)) {
            check("Main selection recognizes nested and varargs entry points", build.mains().keySet().equals(Set.of("Loop", "Loop$Nested")));
        }
        answers.selected = "Loop$Nested"; action("Run"); idle();
        check("Chosen non-default entry point runs", output().contains("Running Loop$Nested") && output().contains("code 0"));
        edt(() -> { ui.results.console.shutdown(); return null; }); start();
        check("A new workbench restores theme, history, cases, snapshots and recents",
                Theme.dark && !ui.store.history().isEmpty() && ui.store.cases(lab.toRealPath()).size() == 2
                && !ui.store.snapshots(lab.toRealPath()).isEmpty() && ui.store.recent("projects").contains(lab.toRealPath()));
        check("Every source template builds", templates());
        Path crlf = temp.resolve("WindowsSource.java");
        String raw = "class WindowsSource {\r\n\tvoid method() {\r\n\t\tunknown();\r\n\t}\r\n}\r\n";
        Files.writeString(crlf, raw);
        open(crlf); action("Compile"); idle();
        edt(() -> { ui.jump(ui.results.problems().get(0)); return null; });
        check("Diagnostics locate a tab-indented identifier in a CRLF source", edt(() ->
                ui.editor().component().getCaretPosition() == ui.editor().text().indexOf("unknown")));
    }

    private boolean templates() throws Exception {
        for (Templates t : Templates.values()) {
            String name = "Example" + t.ordinal();
            Path file = temp.resolve(name + ".java");
            Files.writeString(file, t.source(name, "lab"));
            try (Build b = Build.compile(List.of(file), temp)) { if (!b.successful()) return false; }
        }
        return true;
    }
}
