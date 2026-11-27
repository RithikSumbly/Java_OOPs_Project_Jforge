package jforge.editor;

import javax.lang.model.SourceVersion;

public enum Templates {
    MAIN("Main method", "    public static void main(String[] args) {\n        System.out.println(\"Hello, Java!\");\n    }"),
    CLASS("Basic class", ""),
    SCANNER("Scanner program", "    public static void main(String[] args) {\n        try (Scanner input = new Scanner(System.in)) {\n            String line = input.nextLine();\n            System.out.println(line);\n        }\n    }"),
    ABSTRACT("Abstract class", "    public abstract String describe();"),
    INTERFACE("Interface", "    void execute();"),
    INHERITANCE("Inheritance example", ""),
    THREAD("Runnable", "    @Override\n    public void run() {\n        System.out.println(\"Worker started\");\n    }\n\n    public static void main(String[] args) {\n        new Thread(new %s()).start();\n    }");
    private final String label, body;
    Templates(String label, String body) { this.label = label; this.body = body; }
    @Override public String toString() { return label; }

    public String source(String name, String pkg) {
        if (!SourceVersion.isIdentifier(name) || SourceVersion.isKeyword(name)
                || java.util.Set.of("var", "yield", "record", "sealed", "permits").contains(name))
            throw new IllegalArgumentException("Enter a valid Java class name.");
        if (!pkg.isEmpty() && !SourceVersion.isName(pkg))
            throw new IllegalArgumentException("Enter a valid package name.");
        String prefix = pkg.isEmpty() ? "" : "package " + pkg + ";\n\n";
        String declaration = "public class " + name;
        String content = body;
        if (this == SCANNER) prefix += "import java.util.Scanner;\n\n";
        if (this == INTERFACE) declaration = "public interface " + name;
        if (this == ABSTRACT) declaration = "public abstract class " + name;
        if (this == THREAD) {
            declaration += " implements Runnable";
            content = body.formatted(name);
        }
        if (this == INHERITANCE) {
            String base = name.equals("LabItem") ? "BaseItem" : "LabItem";
            prefix += "class " + base + " {\n    public String describe() {\n        return \"Lab item\";\n    }\n}\n\n";
            declaration += " extends " + base;
            content = "    @Override\n    public String describe() {\n        return \"Specialised item\";\n    }";
        }
        return prefix + declaration + " {\n" + content + "\n}\n";
    }
}
