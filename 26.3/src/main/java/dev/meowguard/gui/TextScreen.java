package dev.meowguard.gui;

import dev.meowguard.core.Hex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.function.Consumer;

/** Edit one piece of text (with a live colour preview). Enter or Done saves, Esc cancels. */
public class TextScreen extends Screen {
    private final Screen parent;
    private final String initial;
    private final Consumer<String> onDone;
    private EditBox box;

    public TextScreen(Screen parent, String label, String initial, Consumer<String> onDone) {
        super(Component.literal(label));
        this.parent = parent;
        this.initial = initial == null ? "" : initial;
        this.onDone = onDone;
    }

    @Override
    protected void init() {
        int w = Math.min(400, width - 40), x = (width - w) / 2, y = height / 2 - 20;
        box = new EditBox(font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(1024);
        box.setValue(initial);
        addRenderableWidget(box);
        setFocused(box);
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> done()).bounds(x, y + 50, w / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> back()).bounds(x + w / 2 + 2, y + 50, w / 2 - 2, 20).build());
    }

    private void done() { onDone.accept(box.getValue()); back(); }
    private void back() { Minecraft.getInstance().gui.setScreen(parent); }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) { done(); return true; }
        if (event.key() == InputConstants.KEY_ESCAPE) { back(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        int w = Math.min(400, width - 40), x = (width - w) / 2, y = height / 2 - 20;
        Theme.box(g, x - 12, y - 30, w + 24, 112);
        g.text(font, "§l" + title.getString(), x, y - 16, RowScreen.ACCENT, true);
        super.extractRenderState(g, mx, my, pt);
        if (box != null && Hex.hasCodes(box.getValue())) {
            g.text(font, Component.literal("Preview: ").append(Hex.parse(box.getValue())), x, y + 28, 0xFFFFFFFF, true);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
