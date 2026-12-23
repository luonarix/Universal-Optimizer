package dev.luonarix.universaloptimize.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Một dòng trong Cloth Config gồm nhãn và nút bấm thực hiện hành động ngay lập tức
 * (áp dụng preset, reset, reload...). Không lưu giá trị vào file cấu hình.
 */
public final class ActionButtonEntry extends TooltipListEntry<Object> {
    private final Button button;
    private final List<AbstractWidget> widgets;

    public ActionButtonEntry(Component fieldName, Component buttonText, Runnable action, Component tooltip) {
        super(fieldName, () -> tooltip == null ? Optional.empty() : Optional.of(new Component[] {tooltip}));
        this.button = new Button(0, 0, 150, 20, buttonText, ignored -> action.run());
        this.widgets = Collections.singletonList(this.button);
    }

    @Override
    public void render(PoseStack poseStack, int index, int y, int x, int width, int height, int mouseX, int mouseY, boolean hovered, float tickDelta) {
        super.render(poseStack, index, y, x, width, height, mouseX, mouseY, hovered, tickDelta);
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.font.drawShadow(poseStack, getFieldName().getString(), (float) x, (float) (y + 6), getPreferredTextColor());
        this.button.active = isEditable();
        this.button.x = x + width - 152;
        this.button.y = y + 2;
        this.button.render(poseStack, mouseX, mouseY, tickDelta);
    }

    @Override
    public Object getValue() {
        return null;
    }

    @Override
    public Optional<Object> getDefaultValue() {
        return Optional.empty();
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return this.widgets;
    }

    @Override
    public List<? extends NarratableEntry> narratables() {
        return this.widgets;
    }
}
