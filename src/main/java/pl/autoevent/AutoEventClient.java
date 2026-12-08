
package pl.autoevent;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class AutoEventClient implements ClientModInitializer {
    private static KeyBinding toggleKey;
    private static KeyBinding modeKey;

    private static boolean enabled = false;
    private static boolean rightClick = true;
    private static boolean turnLeft = true;

    private static int clickCooldown = 0;
    private static int searchCooldown = 0;
    private static Entity target = null;

    private static final double IGNORE_X = 120.50;
    private static final double IGNORE_Y = 11.00;
    private static final double IGNORE_Z = 105.50;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autoevent.toggle", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));

        modeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autoevent.mode", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_J, KeyBinding.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            target = null;
            clearMovement(client);

            if (client.player != null) {
                client.player.sendMessage(Text.literal(
                    "AutoEvent: " + (enabled ? "WLACZONY" : "WYLACZONY")
                ), true);
            }
        }

        while (modeKey.wasPressed()) {
            rightClick = !rightClick;

            if (client.player != null) {
                client.player.sendMessage(Text.literal(
                    "AutoEvent: " + (rightClick ? "PPM" : "LPM")
                ), true);
            }
        }

        if (!enabled || client.player == null ||
            client.world == null || client.interactionManager == null) {
            clearMovement(client);
            return;
        }

        if (clickCooldown > 0) clickCooldown--;
        if (searchCooldown > 0) searchCooldown--;

        if (target == null || !target.isAlive() ||
            !isGift(target) || target.getEntityWorld() != client.world) {
            target = null;
        }

        if (target == null && searchCooldown == 0) {
            target = findNearest(client);
            searchCooldown = 5;
        }

        if (target == null) {
            clearMovement(client);

            // Rozglądanie się za prezentem
            client.player.setYaw(client.player.getYaw() + 4.0F);
            client.player.setPitch(0);
            return;
        }

        Vec3d eye = client.player.getEyePos();
        Vec3d center = target.getBoundingBox().getCenter();

        Vec3d direction = new Vec3d(
            center.x - eye.x, 0, center.z - eye.z
        );

        if (direction.lengthSquared() < 0.001) return;

        Vec3d forward = direction.normalize();
        Vec3d left = new Vec3d(-forward.z, 0, forward.x);
        Vec3d right = left.multiply(-1);

        double distance = client.player.getEntityPos().distanceTo(center);

        float yaw = (float)(MathHelper.atan2(
            center.z - eye.z, center.x - eye.x
        ) * (180.0 / Math.PI)) - 90.0F;

        float pitch = (float)(-(MathHelper.atan2(
            center.y - eye.y,
            Math.sqrt(Math.pow(center.x - eye.x, 2) +
                      Math.pow(center.z - eye.z, 2))
        ) * (180.0 / Math.PI)));

        client.player.setYaw(yaw);
        client.player.setPitch(MathHelper.clamp(pitch, -70.0F, 70.0F));

        if (distance > 3.2) {
            Box box = client.player.getBoundingBox();

            boolean frontFree = canMove(client, box, forward);
            boolean leftFree = canMove(client, box, left);
            boolean rightFree = canMove(client, box, right);

            client.options.forwardKey.setPressed(frontFree);
            client.options.sprintKey.setPressed(false);
            client.options.backKey.setPressed(false);
            client.options.leftKey.setPressed(false);
            client.options.rightKey.setPressed(false);

            if (!frontFree) {
                if (turnLeft && leftFree) {
                    client.options.leftKey.setPressed(true);
                } else if (rightFree) {
                    client.options.rightKey.setPressed(true);
                } else if (leftFree) {
                    client.options.leftKey.setPressed(true);
                } else {
                    client.options.backKey.setPressed(true);
                }

                turnLeft = !turnLeft;
            }
        } else {
            clearMovement(client);

            if (clickCooldown == 0) {
                if (rightClick) {
                    client.interactionManager.interactEntity(
                        client.player, target, Hand.MAIN_HAND);
                } else {
                    client.interactionManager.attackEntity(
                        client.player, target);
                }

                clickCooldown = 12;
            }
        }
    }

    private boolean canMove(MinecraftClient client, Box box, Vec3d direction) {
        Vec3d offset = direction.normalize().multiply(0.65);
        return client.world.isSpaceEmpty(
            client.player, box.offset(offset));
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
        if (entity.getType() != EntityType.INTERACTION) return false;

        Vec3d pos = entity.getEntityPos();

        // Ignorowanie niechcianej encji
        double dx = pos.x - IGNORE_X;
        double dy = pos.y - IGNORE_Y;
        double dz = pos.z - IGNORE_Z;

        return dx * dx + dy * dy + dz * dz > 2.25;
    }

    private void clearMovement(MinecraftClient client) {
        client.options.forwardKey.setPressed(false);
        client.options.backKey.setPressed(false);
        client.options.leftKey.setPressed(false);
        client.options.rightKey.setPressed(false);
        client.options.sprintKey.setPressed(false);
    }
}
