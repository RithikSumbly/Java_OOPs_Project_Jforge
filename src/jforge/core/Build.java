package jforge.core;

import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.lang.model.element.*;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.*;

public final class Build implements AutoCloseable {
    public static final class Problem {
        public final Path file;
        public final long line, column, offset;
        public final String level, message;

        Problem(Diagnostic<? extends JavaFileObject> d) {
            file = d.getSource() == null ? null : Path.of(d.getSource().toUri()).toAbsolutePath().normalize();
            line = d.getLineNumber();
            column = d.getColumnNumber();
            offset = d.getPosition();
            level = d.getKind().toString().toLowerCase(Locale.ROOT);
            message = d.getMessage(Locale.getDefault());
        }
    }

    private final Path classes;
    private final List<Problem> problems = new ArrayList<>();
    private final SortedMap<String, Path> mains = new TreeMap<>();
    private boolean successful;

    private Build() throws IOException {
        classes = Files.createTempDirectory("jforge-classes-");
    }

    public static Build compile(List<Path> files, Path sourceRoot) throws IOException {
        if (files.isEmpty()) throw new IOException("There are no Java sources to compile.");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IOException("Start JForge with a full JDK 17 or newer to compile Java.");
        Build build = new Build();
        try {
            build.compileWith(compiler, files, sourceRoot);
            return build;
        } catch (IOException | RuntimeException ex) {
            try { build.close(); } catch (IOException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
    }

    private void compileWith(JavaCompiler compiler, List<Path> files, Path root) throws IOException {
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            List<String> options = List.of("--release", "17", "-proc:none", "-Xlint:all", "-encoding", "UTF-8",
                    "-d", classes.toString(), "-classpath", classes.toString(), "-sourcepath", root.toString());
            JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics, options, null,
                    manager.getJavaFileObjectsFromPaths(files));
            task.addTaskListener(new TaskListener() {
                @Override public void finished(TaskEvent event) {
                    if (event.getKind() == TaskEvent.Kind.ANALYZE && event.getTypeElement() != null) {
                        collectMains(task, event.getTypeElement(), Path.of(event.getSourceFile().toUri()));
                    }
                }
            });
            successful = Boolean.TRUE.equals(task.call());
        }
        for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) problems.add(new Problem(d));
        if (!successful) mains.clear();
    }

    private void collectMains(JavacTask task, TypeElement type, Path file) {
        TypeMirror stringArray = task.getTypes().getArrayType(task.getElements().getTypeElement("java.lang.String").asType());
        for (ExecutableElement method : ElementFilter.methodsIn(task.getElements().getAllMembers(type))) {
            Set<Modifier> mods = method.getModifiers();
            if (method.getSimpleName().contentEquals("main") && mods.contains(Modifier.PUBLIC)
                    && mods.contains(Modifier.STATIC) && method.getReturnType().getKind() == TypeKind.VOID
                    && method.getParameters().size() == 1
                    && task.getTypes().isSameType(method.getParameters().get(0).asType(), stringArray)) {
                mains.put(task.getElements().getBinaryName(type).toString(), file.toAbsolutePath().normalize());
                break;
            }
        }
        for (TypeElement member : ElementFilter.typesIn(type.getEnclosedElements())) collectMains(task, member, file);
    }

    public boolean successful() { return successful; }
    public Path classes() { return classes; }
    public List<Problem> problems() { return Collections.unmodifiableList(problems); }
    public Map<String, Path> mains() { return Collections.unmodifiableMap(mains); }
    @Override public void close() throws IOException { FilesSupport.removeTree(classes); }
}
