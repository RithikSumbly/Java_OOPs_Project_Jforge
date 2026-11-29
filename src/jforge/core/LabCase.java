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
            @Override public String firstDifference(String a, String b) {
                StringTokenizer left = new StringTokenizer(a), right = new StringTokenizer(b);
                int position = 1;
                while (left.hasMoreTokens() || right.hasMoreTokens()) {
                    String expected = left.hasMoreTokens() ? left.nextToken() : null;
                    String actual = right.hasMoreTokens() ? right.nextToken() : null;
                    if (!java.util.Objects.equals(expected, actual))
                        return difference("Token " + position, expected, actual);
                    position++;
                }
                return "";
            }
        },
        EXACT("Exact text") {
            @Override public String firstDifference(String a, String b) {
                String expected = newlines(a), actual = newlines(b);
                int offset = 0, line = 1, column = 1;
                while (offset < expected.length() && offset < actual.length()) {
                    int character = expected.codePointAt(offset);
                    if (character != actual.codePointAt(offset)) break;
                    if (character == '\n') { line++; column = 1; }
                    else column++;
                    offset += Character.charCount(character);
                }
                if (offset == expected.length() && offset == actual.length()) return "";
                return difference("Line " + line + ", column " + column,
                        characterAt(expected, offset), characterAt(actual, offset));
            }
        };
        private final String label;
        Comparison(String label) { this.label = label; }
        public abstract String firstDifference(String expected, String actual);
        public boolean matches(String expected, String actual) { return firstDifference(expected, actual).isEmpty(); }
        private static String characterAt(String text, int offset) {
            return offset == text.length() ? null : Character.toString(text.codePointAt(offset));
        }
        private static String difference(String where, String expected, String actual) {
            return where + ": expected " + describe(expected) + ", got " + describe(actual);
        }
        private static String describe(String value) {
            if (value == null) return "end of output";
            return switch (value) {
                case "\n" -> "newline";
                case "\t" -> "tab";
                case " " -> "space";
                default -> "\"" + value + "\"";
            };
        }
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
