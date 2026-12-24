package dev.chromastudio.client.ui.tabs;

import java.util.concurrent.atomic.AtomicInteger;

public final class Debounce {
    private boolean wanted;
    private final AtomicInteger generation = new AtomicInteger();

    public void request() {
        wanted = true;
    }

    public boolean pending() {
        return wanted;
    }

    public int poll() {
        if (!wanted) return -1;
        wanted = false;
        return generation.incrementAndGet();
    }

    public boolean current(int run) {
        return run == generation.get();
    }
}
