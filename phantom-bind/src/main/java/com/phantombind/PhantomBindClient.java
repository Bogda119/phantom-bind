package com.phantombind;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class PhantomBindClient implements ClientModInitializer {
    private static KeyBinding menuKey;
    private static final KeyBinding[] itemKeys = new KeyBinding[3];

    private static final String[] defaultNames = {
            "Дезорієнтація", "Явна пил", "Божа аура"
    };
    private static final String[] names = defaultNames.clone();
    private static final boolean[] enabled = {true, true, true};
    private static final int[] defaultKeyCodes = {GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K};
    private static final int[] keyCodes = defaultKeyCodes.clone();

    private static final Path CONFIG = FabricLoader.getInstance()
            .getConfigDir().resolve("phantom-bind.properties");

    private enum Stage { IDLE, WAIT_USE, WAIT_RETURN }
    private static Stage stage = Stage.IDLE;
    private static int waitTicks = 0;
    private static int foundInventoryIndex = -1;
    private static int targetSlotId = -1;
    private static int hotbarButton = -1;
    private static int previousSelectedSlot = -1;
    private static boolean swappedFromMainInventory = false;

    @Override
    public void onInitializeClient() {
        loadConfig();

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.phantom_bind.open_menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.phantom_bind"
        ));

        for (int i = 0; i < 3; i++) {
            itemKeys[i] = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    "key.phantom_bind.item_" + i,
                    InputUtil.Type.KEYSYM,
                    keyCodes[i],
                    "category.phantom_bind"
            ));
        }

        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(MinecraftClient client) {
        while (menuKey.wasPressed()) {
            if (client.currentScreen == null) {
                client.setScreen(new BindConfigScreen(null));
            }
        }

        for (int i = 0; i < itemKeys.length; i++) {
            while (itemKeys[i].wasPressed()) {
                if (enabled[i] && stage == Stage.IDLE) {
                    activateConfiguredItem(client, i);
                }
            }
        }

        if (stage == Stage.IDLE) return;
        if (client.player == null || client.interactionManager == null) {
            resetState();
            return;
        }

        if (waitTicks > 0) {
            waitTicks--;
            return;
        }

        if (stage == Stage.WAIT_USE) {
            // The server gets a tick to process the inventory swap before the use packet.
            client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
            stage = Stage.WAIT_RETURN;
            waitTicks = 2;
            return;
        }

        if (stage == Stage.WAIT_RETURN) {
            if (swappedFromMainInventory && targetSlotId >= 0) {
                client.interactionManager.clickSlot(
                        client.player.currentScreenHandler.syncId,
                        targetSlotId,
                        hotbarButton,
                        SlotActionType.SWAP,
                        client.player
                );
            }
            client.player.getInventory().selectedSlot = previousSelectedSlot;
            resetState();
        }
    }

    private static void activateConfiguredItem(MinecraftClient client, int bindIndex) {
        if (client.player == null || client.interactionManager == null || client.world == null) return;
        if (client.currentScreen != null) return; // Do not interfere with an open GUI.

        String wantedName = names[bindIndex].trim();
        if (wantedName.isEmpty()) return;

        var inventory = client.player.getInventory();
        int match = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.getName().getString().equalsIgnoreCase(wantedName)) {
                match = i;
                break;
            }
        }

        if (match < 0) {
            client.player.sendMessage(Text.literal("Phantom Bind: предмет не знайдено: " + wantedName), true);
            return;
        }

        previousSelectedSlot = inventory.selectedSlot;
        foundInventoryIndex = match;
        swappedFromMainInventory = match >= 9;

        if (match < 9) {
            inventory.selectedSlot = match;
        } else {
            // Player inventory handler slot IDs: main inventory 9..35, hotbar 36..44.
            targetSlotId = match;
            hotbarButton = previousSelectedSlot;
            client.interactionManager.clickSlot(
                    client.player.currentScreenHandler.syncId,
                    targetSlotId,
                    hotbarButton,
                    SlotActionType.SWAP,
                    client.player
            );
        }

        stage = Stage.WAIT_USE;
        waitTicks = 2;
    }

    private static void resetState() {
        stage = Stage.IDLE;
        waitTicks = 0;
        foundInventoryIndex = -1;
        targetSlotId = -1;
        hotbarButton = -1;
        previousSelectedSlot = -1;
        swappedFromMainInventory = false;
    }

    static String getItemName(int index) { return names[index]; }
    static void setItemName(int index, String value) { names[index] = value; }
    static boolean isEnabled(int index) { return enabled[index]; }
    static void setEnabled(int index, boolean value) { enabled[index] = value; }
    static KeyBinding getItemKey(int index) { return itemKeys[index]; }
    static void save() { saveConfig(); }

    static void changeKey(int index, int keyCode) {
        keyCodes[index] = keyCode;
        itemKeys[index].setBoundKey(InputUtil.Type.KEYSYM.createFromCode(keyCode));
        KeyBinding.updateKeysByCode();
        saveConfig();
    }

    private static void loadConfig() {
        if (!Files.exists(CONFIG)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG)) {
            p.load(in);
            for (int i = 0; i < 3; i++) {
                names[i] = p.getProperty("item." + i + ".name", defaultNames[i]);
                enabled[i] = Boolean.parseBoolean(p.getProperty("item." + i + ".enabled", "true"));
                keyCodes[i] = Integer.parseInt(p.getProperty("item." + i + ".key", Integer.toString(defaultKeyCodes[i])));
            }
        } catch (IOException ignored) {
        }
    }

    private static void saveConfig() {
        Properties p = new Properties();
        for (int i = 0; i < 3; i++) {
            p.setProperty("item." + i + ".name", names[i]);
            p.setProperty("item." + i + ".enabled", Boolean.toString(enabled[i]));
            p.setProperty("item." + i + ".key", Integer.toString(keyCodes[i]));
        }
        try {
            Files.createDirectories(CONFIG.getParent());
            try (OutputStream out = Files.newOutputStream(CONFIG)) {
                p.store(out, "Phantom Bind settings");
            }
        } catch (IOException ignored) {
        }
    }
}
