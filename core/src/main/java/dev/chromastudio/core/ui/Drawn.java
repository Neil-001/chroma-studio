package dev.chromastudio.core.ui;

public final class Drawn {
    private int last;
    private boolean on;

    public void start(int frame) {
        last = frame;
        on = true;
    }

    public void stop() {
        on = false;
    }

    public boolean draw(int frame) {
        boolean kept = frame >= 0 && (!on || last >= 0 && frame - last <= 1);
        last = frame;
        on = true;
        return kept;
    }

    public boolean missed(int frame) {
        return on && (frame < 0 || last < 0 || frame - last >= 2);
    }
}
