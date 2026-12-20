package dev.meowguard.gui;

import dev.meowguard.core.Keys;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** One line in a settings list. Plain data; RowList draws and clicks them. */
public final class Row {
    public enum Kind { HEADER, TOGGLE, INT, CYCLE, TEXT, KEY, COMBO, BUTTON, CUSTOM }

    /** A row that draws itself (e.g. a preview box). */
    public interface Custom {
        int height();
        void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my);
        /** Returns true when the click changed a setting. */
        boolean click(double mx, double my, int x, int y, int w, int h, int button);
        /** Mouse dragged after pressing on this row. */
        default void drag(double dx, double dy) {}
        /** Scrolled over this row; true when it used the scroll (the page doesn't scroll then). */
        default boolean scroll(double amount, boolean shift) { return false; }
    }

    Custom custom;

    public static Row custom(String label, Custom c) { Row r = new Row(Kind.CUSTOM, label, ""); r.custom = c; return r; }

    public final Kind kind;
    public final String label, tip;
    BooleanSupplier getBool; Consumer<Boolean> setBool;
    IntSupplier getInt; IntConsumer setInt; int min, max, step;
    String[] names;
    Supplier<String> getText; Consumer<String> setText;
    Runnable action; Supplier<String> valueText;
    /** Drawn at the start of the row: an item, or a colour square (a negative colour: none). */
    java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon;
    java.util.function.IntSupplier swatch;
    /** Right-click action for buttons (e.g. delete a list entry). */
    Runnable rightAction;
    /** For headers in search results: the page to open when clicked (-1 = none). */
    int jumpTo = -1;
    /** Section headers in a page: 0 not foldable, 1 open, 2 folded. */
    int fold = 0;
    /** How a number is shown (null: as it is). */
    java.util.function.IntFunction<String> fmt;
    /** A ✕ on the row that runs this (deletes a list entry). */
    Runnable deleteAction;

    private Row(Kind kind, String label, String tip) { this.kind = kind; this.label = label; this.tip = tip == null ? "" : tip; }

    public static Row header(String label) { return new Row(Kind.HEADER, label, ""); }

    public static Row toggle(String label, String tip, BooleanSupplier get, Consumer<Boolean> set) {
        Row r = new Row(Kind.TOGGLE, label, tip); r.getBool = get; r.setBool = set; return r;
    }

    /** Left click +step, right click -step, shift = 5x. */
    public static Row num(String label, String tip, int min, int max, int step, IntSupplier get, IntConsumer set) {
        Row r = new Row(Kind.INT, label, tip); r.getInt = get; r.setInt = set; r.min = min; r.max = max; r.step = step; return r;
    }

    public static Row cycle(String label, String tip, String[] names, IntSupplier get, IntConsumer set) {
        Row r = new Row(Kind.CYCLE, label, tip); r.names = names; r.getInt = get; r.setInt = set; return r;
    }

    public static Row text(String label, String tip, Supplier<String> get, Consumer<String> set) {
        Row r = new Row(Kind.TEXT, label, tip); r.getText = get; r.setText = set; return r;
    }

    /** A single key or mouse button (raw code, -1 = none). */
    public static Row key(String label, String tip, IntSupplier get, IntConsumer set) {
        Row r = new Row(Kind.KEY, label, tip); r.getInt = get; r.setInt = set; return r;
    }

    /** A combination like CTRL+RIGHT_CLICK. */
    public static Row combo(String label, String tip, Supplier<String> get, Consumer<String> set) {
        Row r = new Row(Kind.COMBO, label, tip); r.getText = get; r.setText = set; return r;
    }

    public static Row button(String label, String tip, Supplier<String> value, Runnable action) {
        Row r = new Row(Kind.BUTTON, label, tip); r.valueText = value; r.action = action; return r;
    }

    public Row onRightClick(Runnable r) { this.rightAction = r; return this; }

    public Row icon(java.util.function.Supplier<net.minecraft.world.item.ItemStack> s) { this.icon = s; return this; }

    public Row swatch(java.util.function.IntSupplier c) { this.swatch = c; return this; }

    Row jump(int page) { this.jumpTo = page; return this; }

    public Row fmt(java.util.function.IntFunction<String> f) { this.fmt = f; return this; }

    public Row onDelete(Runnable r) { this.deleteAction = r; this.rightAction = r; return this; }

    /** Text shown on the right of the row. */
    String value() {
        return switch (kind) {
            case HEADER -> "";
            case TOGGLE -> getBool.getAsBoolean() ? "ON" : "OFF";
            case INT -> fmt != null ? fmt.apply(getInt.getAsInt()) : String.valueOf(getInt.getAsInt());
            case CYCLE -> { int i = getInt.getAsInt(); yield i >= 0 && i < names.length ? names[i] : "?"; }
            case TEXT -> { String s = getText.get(); yield s == null || s.isEmpty() ? "(empty)" : s; }
            case KEY -> Keys.name(getInt.getAsInt());
            case COMBO -> { String s = getText.get(); yield s == null || s.isEmpty() ? "NONE" : s; }
            case BUTTON -> valueText == null ? "" : valueText.get();
            case CUSTOM -> "";
        };
    }
}
