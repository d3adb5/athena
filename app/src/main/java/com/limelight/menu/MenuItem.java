package com.limelight.menu;

import android.graphics.drawable.Drawable;

/** One entry of the stream's menu: what it says and what A does on it. No views here. */
public final class MenuItem {
    /** Asked each time it is drawn: the menu stays open while states change. */
    public interface State {
        boolean on();
    }

    public interface Value {
        String get();
    }

    public enum Kind {
        /** Closes the menu, then runs. */
        ACTION,
        /** Changes and stays, showing its state. */
        SWITCH,
        /** One of a page's choices: as a switch, drawn with a tick. */
        CHOICE,
        /** Opens a page in place. */
        PAGE,
        /** Asks in place first, then as an action. */
        QUESTION
    }

    public final Kind kind;
    /** 0: none. */
    public final int icon;
    public final String label;
    public final State state;
    public final MenuPage page;
    final Runnable run;

    /** The second line, the text at the right end: null for none. */
    public String note;
    public Value value;

    /** In the icon's place, in its own colours: null for none. */
    public Drawable dot;

    /** Runs as the entry gets the focus: null for nothing. */
    public Runnable seen;

    /** Drawn as a warning: it ends or removes something. */
    public boolean red;

    /** A QUESTION's words. */
    public String question;
    public String warning;
    public String stay;
    public String go;

    private MenuItem(Kind kind, int icon, String label, State state, MenuPage page, Runnable run) {
        this.kind = kind;
        this.icon = icon;
        this.label = label;
        this.state = state;
        this.page = page;
        this.run = run;
    }

    public static MenuItem action(int icon, String label, Runnable run) {
        return new MenuItem(Kind.ACTION, icon, label, null, null, run);
    }

    /** One of a list to pick from: with a tick on the one in use, and gone once picked. */
    public static MenuItem pick(Drawable dot, String label, State state, Runnable seen, Runnable run) {
        MenuItem item = new MenuItem(Kind.ACTION, 0, label, state, null, run);
        item.dot = dot;
        item.seen = seen;
        return item;
    }

    public static MenuItem toggle(int icon, String label, State state, Runnable run) {
        return new MenuItem(Kind.SWITCH, icon, label, state, null, run);
    }

    public static MenuItem choice(int icon, String label, State state, Runnable run) {
        return new MenuItem(Kind.CHOICE, icon, label, state, null, run);
    }

    public static MenuItem page(int icon, String label, MenuPage page) {
        return new MenuItem(Kind.PAGE, icon, label, null, page, null);
    }

    public static MenuItem question(int icon, String label, String question, String warning, String stay, String go,
                                    Runnable run) {
        MenuItem item = new MenuItem(Kind.QUESTION, icon, label, null, null, run);
        item.question = question;
        item.warning = warning;
        item.stay = stay;
        item.go = go;
        item.red = true;
        return item;
    }

    public MenuItem note(String text) {
        note = text;
        return this;
    }

    public MenuItem value(Value text) {
        value = text;
        return this;
    }
}
