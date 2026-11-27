package jforge.core;

public final class OutputBuffer {
    public static final int LIMIT = 65536;
    private final boolean keepTail;
    private final StringBuilder data = new StringBuilder();
    private boolean clipped;

    public OutputBuffer(boolean keepTail) { this.keepTail = keepTail; }

    public synchronized void append(String chunk) {
        if (keepTail) {
            int overflow = data.length() + chunk.length() - LIMIT;
            if (overflow > 0) {
                clipped = true;
                data.delete(0, Math.min(overflow, data.length()));
            }
            data.append(chunk, Math.max(0, chunk.length() - LIMIT), chunk.length());
        } else {
            int take = Math.min(LIMIT - data.length(), chunk.length());
            data.append(chunk, 0, take);
            if (take < chunk.length()) clipped = true;
        }
    }

    public synchronized boolean clipped() { return clipped; }
    public synchronized String contents() { return data.toString(); }

    public synchronized String drain() {
        String text = (clipped ? "[Earlier output trimmed]\n" : "") + data;
        data.setLength(0);
        clipped = false;
        return text;
    }
}
