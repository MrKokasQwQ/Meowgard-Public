package dev.meowguard.mixin;

import dev.meowguard.chat.VisualWords;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Visual words: swap phrases in every piece of text your game draws (same hooks as SkyHanni). */
@Mixin(Font.class)
public abstract class FontMixin {
    @ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", index = 1, at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence meowguard$seq(FormattedCharSequence value) { return VisualWords.transform(value); }

    @ModifyVariable(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;", index = 1, at = @At("HEAD"), argsOnly = true)
    private String meowguard$str(String value) { return VisualWords.transformString(value); }

    /** Light HUD panels: the draw colour darkened too (white, grey...), so it reads. */
    @ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", ordinal = 0, at = @At("HEAD"), argsOnly = true)
    private int meowguard$hudInk(int color) { return dev.meowguard.gui.Look.hudText && dev.meowguard.gui.Look.lightHud ? dev.meowguard.gui.Look.hudInk(color) : color; }

    @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", index = 1, at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence meowguard$widthSeq(FormattedCharSequence value) { return VisualWords.transform(value); }

    @ModifyVariable(method = "width(Ljava/lang/String;)I", index = 1, at = @At("HEAD"), argsOnly = true)
    private String meowguard$widthStr(String value) { return VisualWords.transformString(value); }

    // ---- Meowguard HUDs draw in the menu font (Rounded / Smooth) ----

    @ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", index = 1, at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence meowguard$hudSeq(FormattedCharSequence value) { return dev.meowguard.gui.Look.restyleHud() ? dev.meowguard.gui.Look.restyle(value) : value; }

    /** No drop shadow on the smooth fonts: it draws as dark lines along every letter. */
    @ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", ordinal = 0, at = @At("HEAD"), argsOnly = true)
    private boolean meowguard$hudShadow(boolean shadow) { return dev.meowguard.gui.Look.forceShadow() || (shadow && (!dev.meowguard.gui.Look.restyleHud() || dev.meowguard.gui.Look.keepShadow)); }

    @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", index = 1, at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence meowguard$hudWidthSeq(FormattedCharSequence value) { return dev.meowguard.gui.Look.restyleHud() ? dev.meowguard.gui.Look.restyle(value) : value; }

    @org.spongepowered.asm.mixin.injection.Inject(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;", at = @At("HEAD"), cancellable = true)
    private void meowguard$hudStr(String s, float x, float y, int color, boolean shadow, int bg,
                                 org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Font.PreparedText> cir) {
        if (dev.meowguard.gui.Look.restyleHud()) cir.setReturnValue(((Font) (Object) this).prepareText(meowguard$seq(s), x, y, color, dev.meowguard.gui.Look.forceShadow() || (shadow && dev.meowguard.gui.Look.keepShadow), false, bg));
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), cancellable = true)
    private void meowguard$hudWidthStr(String s, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (dev.meowguard.gui.Look.restyleHud()) cir.setReturnValue(((Font) (Object) this).width(meowguard$seq(s)));
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "width(Lnet/minecraft/network/chat/FormattedText;)I", at = @At("HEAD"), cancellable = true)
    private void meowguard$hudWidthText(net.minecraft.network.chat.FormattedText t, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (dev.meowguard.gui.Look.restyleHud()) cir.setReturnValue(((Font) (Object) this).width(net.minecraft.locale.Language.getInstance().getVisualOrder(t)));
    }

    /** A string with its § colours, as a sequence. */
    private static FormattedCharSequence meowguard$seq(String s) {
        return sink -> net.minecraft.util.StringDecomposer.iterateFormatted(s, net.minecraft.network.chat.Style.EMPTY, sink);
    }
}
