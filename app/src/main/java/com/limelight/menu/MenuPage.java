package com.limelight.menu;

import java.util.ArrayList;
import java.util.List;

/** A page of the stream's menu: round switches side by side, then rows, then rows set apart by a line. */
public final class MenuPage {
    /** Null: the first page, whose header names the game. */
    public final String title;
    public final List<MenuItem> rounds = new ArrayList<>();
    public final List<MenuItem> rows = new ArrayList<>();
    public final List<MenuItem> last = new ArrayList<>();

    public MenuPage(String title) {
        this.title = title;
    }

    public MenuPage add(MenuItem item) {
        rows.add(item);
        return this;
    }

    public boolean isEmpty() {
        return rounds.isEmpty() && rows.isEmpty() && last.isEmpty();
    }

    /** What up and down move through; left and right move within a line. */
    List<List<MenuItem>> lines() {
        List<List<MenuItem>> lines = new ArrayList<>();
        if (!rounds.isEmpty()) {
            lines.add(rounds);
        }
        for (MenuItem item : rows) {
            lines.add(java.util.Collections.singletonList(item));
        }
        for (MenuItem item : last) {
            lines.add(java.util.Collections.singletonList(item));
        }
        return lines;
    }
}
