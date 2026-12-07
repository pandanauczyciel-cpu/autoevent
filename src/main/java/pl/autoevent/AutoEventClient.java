
package pl.autoevent;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class AutoEventClient implements ClientModInitializer {
    private static KeyBinding toggleKey;
    private static KeyBinding modeKey;
    private static boolean enabled = false;
    private static boolean rightClick = true;
    private static int clickCooldown = 0;
    private static Entity target = null;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autoevent.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K,
            KeyBinding.Category.MISC));
        modeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autoevent.mode", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J,
            KeyBinding.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            target = null;
            if (client.player != null) {
                client.player.sendMessage(Text.literal("AutoEvent: " +
                    (enabled ? "WLACZONY" : "WYLACZONY")), true);
            }
        }

        while (modeKey.wasPressed()) {
            rightClick = !rightClick;
            if (client.player != null) {
                client.player.sendMessage(Text.literal("AutoEvent: " +
                    (rightClick ? "PPM" : "LPM")), true);
            }
        }

        if (!enabled || client.player == null || client.world == null ||
            client.interactionManager == null) return;

        if (clickCooldown > 0) clickCooldown--;

        if (target == null || !target.isAlive() || !isGift(target) ||
            target.getEntityWorld() != client.world) {
            target = findNearest(client);
        }

        if (target == null) {
            client.options.forwardKey.setPressed(false);
            return;
        }

        Vec3d eye = client.player.getEyePos();
        Vec3d center = target.getBoundingBox().getCenter();
        double distance = client.player.getEntityPos().distanceTo(center);

        float yaw = (float)(MathHelper.atan2(center.z - eye.z,
            center.x - eye.x) * (180.0 / Math.PI)) - 90.0F;

        float pitch = (float)(-(MathHelper.atan2(center.y - eye.y,
            Math.sqrt(Math.pow(center.x - eye.x, 2) +
            Math.pow(center.z - eye.z, 2))) * (180.0 / Math.PI)));

        client.player.setYaw(yaw);
        client.player.setPitch(MathHelper.clamp(pitch, -70.0F, 70.0F));

        if (distance > 3.2) {
            client.options.forwardKey.setPressed(true);
            client.options.sprintKey.setPressed(false);
            client.options.leftKey.setPressed(false);
            client.options.rightKey.setPressed(false);
        } else {
            client.options.forwardKey.setPressed(false);

            if (clickCooldown == 0) {
                if (rightClick) {
                    client.interactionManager.interactEntity(
                        client.player, target, Hand.MAIN_HAND);
                } else {
                    client.interactionManager.attackEntity(client.player, target);
                }
                clickCooldown = 12;
            }
        }
    }

    private Entity findNearest(MinecraftClient client) {
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity entity : client.world.getEntities()) {
            if (!isGift(entity) || !entity.isAlive()) continue;

            double d = client.player.squaredDistanceTo(entity);
            if (d < bestDistance && d < 32 * 32) {
                best = entity;
                bestDistance = d;
            }
        }
        return best;
    }

    private boolean isGift(Entity entity) {
        Text name = entity.getCustomName();
        if (name == null) return false;

        String plain = name.getString().toLowerCase();
        return plain.contains("prezent poz. 1") ||
               plain.contains("prezent poz. 2") ||
               plain.contains("prezent poz. 3");
    }
}
