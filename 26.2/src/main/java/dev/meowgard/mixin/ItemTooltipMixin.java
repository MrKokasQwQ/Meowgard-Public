package dev.meowgard.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No "minecraft:iron_axe" / "19 component(s)" lines (advanced tooltips, F3+H): never wanted (from Meowtils). */
@Mixin(ItemStack.class)
public class ItemTooltipMixin {
    @ModifyReturnValue(method = "getTooltipLines", at = @At("RETURN"))
    private java.util.List<Component> meowgard$noIdLines(java.util.List<Component> lines) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(((ItemStack) (Object) this).getItem()).toString();
        java.util.List<Component> out = new java.util.ArrayList<>(lines.size());
        for (Component c : lines) {
            if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("item.components")) continue;
            if (c.getString().equals(id)) continue;
            out.add(c);
        }
        return dev.meowgard.ravengard.Gear.tooltip((ItemStack) (Object) this, dev.meowgard.ravengard.Salvage.tooltip((ItemStack) (Object) this, dev.meowgard.ravengard.Crafts.checks(out)));
    }
}
