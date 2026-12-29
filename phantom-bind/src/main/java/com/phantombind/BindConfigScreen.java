package com.phantombind;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class BindConfigScreen extends Screen {
    private final Screen parent;
    private final TextFieldWidget[] nameFields = new TextFieldWidget[3];
    private final ButtonWidget[] keyButtons = new ButtonWidget[3];
    private final ButtonWidget[] enableButtons = new ButtonWidget[3];
    private int waitingForKey = -1;

    private static final String[] labels = {
            "Дезорієнтація", "Явна пил", "Божа аура"
    };

    public BindConfigScreen(Screen parent) {
        super(Text.literal("Phantom Bind"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = this.width / 2;
        int top = Math.max(35, this.height / 2 - 105);

        for (int i = 0; i < 3; i++) {
            final int index = i;
            int y = top + i * 58;

            nameFields[i] = new TextFieldWidget(textRenderer, center - 150, y + 17, 175, 20,
                    Text.literal("Точна назва предмета"));
            nameFields[i].setMaxLength(100);
            nameFields[i].setText(PhantomBindClient.getItemName(i));
            addDrawableChild(nameFields[i]);

            keyButtons[i] = ButtonWidget.builder(
                    Text.literal("Клавіша: " + PhantomBindClient.getItemKey(i).getBoundKeyLocalizedText().getString()),
                    button -> {
                        waitingForKey = index;
                        button.setMessage(Text.literal("Натисни клавішу..."));
                    }
            ).dimensions(center + 32, y + 17, 100, 20).build();
            addDrawableChild(keyButtons[i]);

            enableButtons[i] = ButtonWidget.builder(
                    Text.literal(PhantomBindClient.isEnabled(i) ? "Увімкнено" : "Вимкнено"),
                    button -> {
                        boolean next = !PhantomBindClient.isEnabled(index);
                        PhantomBindClient.setEnabled(index, next);
                        button.setMessage(Text.literal(next ? "Увімкнено" : "Вимкнено"));
                    }
            ).dimensions(center + 138, y + 17, 90, 20).build();
            addDrawableChild(enableButtons[i]);
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Зберегти"), button -> {
            for (int i = 0; i < 3; i++) {
                PhantomBindClient.setItemName(i, nameFields[i].getText());
            }
            PhantomBindClient.save();
            close();
        }).dimensions(center - 70, top + 190, 140, 24).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Закрити"), button -> close())
                .dimensions(center - 70, top + 220, 140, 20).build());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForKey >= 0) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                waitingForKey = -1;
                return true;
            }
            PhantomBindClient.changeKey(waitingForKey, keyCode);
            int i = waitingForKey;
            keyButtons[i].setMessage(Text.literal(
                    "Клавіша: " + PhantomBindClient.getItemKey(i).getBoundKeyLocalizedText().getString()
            ));
            waitingForKey = -1;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "PHANTOM BIND", width / 2, 16, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                "Впиши точну назву предмета так, як вона показана в грі.",
                width / 2, 29, 0xAAAAAA);

        int top = Math.max(35, this.height / 2 - 105);
        for (int i = 0; i < 3; i++) {
            context.drawTextWithShadow(textRenderer, labels[i], width / 2 - 150, top + i * 58 + 4, 0xFFFFFF);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }
}
