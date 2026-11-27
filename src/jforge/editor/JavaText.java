package jforge.editor;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.*;

public final class JavaText {
    private JavaText() {}

    public static final Pattern TOKENS = Pattern.compile(
            "(?<COMMENT>//[^\\n]*|/\\*[\\s\\S]*?(?:\\*/|\\z))"
            + "|(?<STRING>\"\"\"[\\s\\S]*?(?:\"\"\"|\\z)|\"(?:[^\"\\\\\\n]++|\\\\.)*+\"?|'(?:[^'\\\\\\n]++|\\\\.)*+'?)"
            + "|(?<WORD>\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*)"
            + "|(?<NUMBER>\\b\\d[\\w.]*)");
    private static final Set<String> KEYWORDS = Set.of(("abstract assert boolean break byte case catch char class "
            + "const continue default do double else enum extends final finally float for goto if implements import "
            + "instanceof int interface long native new package private protected public return short static strictfp "
            + "super switch synchronized this throw throws transient try void volatile while true false null var "
            + "record sealed permits yield").split(" "));
    public static boolean keyword(String text) { return KEYWORDS.contains(text); }

    public static int commentLines(String text) {
        BitSet lines = new BitSet();
        Matcher m = TOKENS.matcher(text);
        int offset = 0, line = 0;
        while (m.find()) {
            while (offset < m.start()) if (text.charAt(offset++) == '\n') line++;
            int first = line;
            while (offset < m.end()) if (text.charAt(offset++) == '\n') line++;
            if (m.group("COMMENT") != null) lines.set(first, line + 1);
        }
        return lines.cardinality();
    }

    public static String packageName(String source) {
        StringBuilder code = new StringBuilder(source);
        Matcher tokens = TOKENS.matcher(source);
        while (tokens.find()) {
            if (tokens.group("COMMENT") != null || tokens.group("STRING") != null)
                for (int i = tokens.start(); i < tokens.end(); i++) code.setCharAt(i, ' ');
        }
        Matcher pkg = Pattern.compile("\\bpackage\\s+([\\p{javaJavaIdentifierPart}.\\s]+);").matcher(code);
        return pkg.find() ? pkg.group(1).replaceAll("\\s", "") : "";
    }

    public static Path sourceRoot(Path file, String source) {
        String pkg = packageName(source);
        Path root = file.getParent();
        if (pkg.isEmpty()) return root;
        String[] parts = pkg.split("\\.");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (root == null || root.getFileName() == null || !root.getFileName().toString().equals(parts[i]))
                return file.getParent();
            root = root.getParent();
        }
        return root == null ? file.getParent() : root;
    }
}
