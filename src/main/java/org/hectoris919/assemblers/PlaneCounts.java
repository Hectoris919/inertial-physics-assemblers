package org.hectoris919.assemblers;

/** Number of occupied blocks in each coordinate plane of one axis of a plot chunk. */
final class PlaneCounts {
    private final int[] counts;
    private final int origin;
    private int low;
    private int high = -1;

    PlaneCounts(int origin, int length) {
        this.origin = origin;
        this.counts = new int[length];
        this.low = length;
    }

    void add(int coordinate) {
        int i = coordinate - origin;
        if (counts[i]++ == 0) {
            low = Math.min(low, i);
            high = Math.max(high, i);
        }
    }

    void remove(int coordinate) {
        int i = coordinate - origin;
        if (--counts[i] != 0) return;
        if (low == high) {
            low = counts.length;
            high = -1;
        } else if (i == low) {
            do { low++; } while (counts[low] == 0);
        } else if (i == high) {
            do { high--; } while (counts[high] == 0);
        }
    }

    boolean empty() { return high < 0; }
    int min() { return origin + low; }
    int max() { return origin + high; }
}
