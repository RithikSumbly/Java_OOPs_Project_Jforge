package jforge.core;

import java.util.StringTokenizer;

public final class LabCase {
    public final String name, input, expected;
    public LabCase(String name, String input, String expected) {
        if (name.isBlank()) throw new IllegalArgumentException("Give the test case a name.");
        this.name = name.strip();
        this.input = input;
        this.expected = expected;
    }

    public enum Comparison {
        TOKENS("Ignore whitespace") {
            @Override public boolean matches(String a, String b) {
                StringTokenizer left = new StringTokenizer(a), right = new StringTokenizer(b);
                while (left.hasMoreTokens() && right.hasMoreTokens()) {
                    if (!left.nextToken().equals(right.nextToken())) return false;
                }
                return !left.hasMoreTokens() && !right.hasMoreTokens();
            }
        },
        EXACT("Exact text") {
            @Override public boolean matches(String a, String b) {
                return newlines(a).equals(newlines(b));
            }
        };
        private final String label;
        Comparison(String label) { this.label = label; }
        public abstract boolean matches(String expected, String actual);
        @Override public String toString() { return label; }
    }

    public static String newlines(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    public String verdict(ProgramRun.Result result, Comparison comparison) {
        if (!result.state.equals("Exited")) return result.state;
        if (result.exitCode != 0) return "Runtime error";
        return comparison.matches(expected, result.stdout) ? "Passed" : "Failed";
    }
}
