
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

    private static Entity target = null;

    private static int clickCooldown = 0;
    private static int searchCooldown = 0;
    private static int detourTicks = 0;
    private static int stuckTicks = 0;
    private static int failedAttempts = 0;

    private static float detourYaw = 0;
    private static double lastDistance = Double.MAX_VALUE;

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
            releaseMovement(client);
            detourTicks = 0;
            stuckTicks = 0;
            failedAttempts = 0;

            if (client.player != null) {
                client.player.sendMessage(Text.literal(
                    "AutoEvent: " +
                    (enabled ? "WLACZONY" : "WYLACZONY")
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

        if (!enabled) return;

        if (client.player == null || client.world == null ||
            client.interactionManager == null) {
            return;
        }

        if (clickCooldown > 0) clickCooldown--;
        if (searchCooldown > 0) searchCooldown--;

        if (target != null &&
            (!target.isAlive() || !isGift(target) ||
             target.getEntityWorld() != client.world)) {
            target = null;
        }

        if (target == null && searchCooldown == 0) {
            target = findNearest(client);
            searchCooldown = 5;
            detourTicks = 0;
            stuckTicks = 0;
            failedAttempts = 0;
            lastDistance = Double.MAX_VALUE;
        }

        if (target == null) {
            releaseMovement(client);
            client.player.setYaw(client.player.getYaw() + 2.0F);
            return;
        }

        Vec3d eye = client.player.getEyePos();
        Vec3d center = target.getBoundingBox().getCenter();

        double distance = client.player.getEntityPos().distanceTo(center);

        // Jeśli prezent jest zbyt wysoko, pomiń go.
        double heightDifference =
            center.y - client.player.getEntityPos().y;

        if (heightDifference > 2.5) {
            skipTarget(client);
            return;
        }

        float targetYaw = (float)(
            MathHelper.atan2(center.z - eye.z, center.x - eye.x)
            * (180.0 / Math.PI)
        ) - 90.0F;

        float targetPitch = (float)(-(
            MathHelper.atan2(
                center.y - eye.y,
                Math.sqrt(
                    Math.pow(center.x - eye.x, 2) +
                    Math.pow(center.z - eye.z, 2)
                )
            ) * (180.0 / Math.PI)
        ));

        client.player.setPitch(
            MathHelper.clamp(targetPitch, -70.0F, 70.0F)
        );

        if (distance <= 3.2) {
            releaseMovement(client);
            detourTicks = 0;

            if (clickCooldown == 0) {
                if (rightClick) {
                    client.interactionManager.interactEntity(
                        client.player, target, Hand.MAIN_HAND
                    );
                } else {
                    client.interactionManager.attackEntity(
                        client.player, target
                    );
                }

                clickCooldown = 12;
            }
            return;
        }

        // Sprawdzanie, czy zbliżamy się do prezentu.
        if (distance < lastDistance - 0.15) {
            lastDistance = distance;
            stuckTicks = 0;
        } else {
            stuckTicks++;
        }

        if (stuckTicks > 100) {
            skipTarget(client);
            return;
        }

        Vec3d forward = directionFromYaw(targetYaw);
        Box playerBox = client.player.getBoundingBox();

        if (detourTicks > 0) {
            Vec3d detourDirection = directionFromYaw(detourYaw);

            if (canMove(client, playerBox, detourDirection)) {
                client.player.setYaw(detourYaw);
                client.options.forwardKey.setPressed(true);
                client.options.backKey.setPressed(false);
                client.options.leftKey.setPressed(false);
                client.options.rightKey.setPressed(false);
                client.options.sprintKey.setPressed(false);
                detourTicks--;
                return;
            }

            detourTicks = 0;
        }

        client.player.setYaw(targetYaw);

        if (canMove(client, playerBox, forward)) {
            releaseSideMovement(client);
            client.options.forwardKey.setPressed(true);
            detourTicks = 0;
            return;
        }

        // Przeszkoda: próbuj obejść ją z lewej lub prawej.
        Vec3d left = directionFromYaw(targetYaw - 75.0F);
        Vec3d right = directionFromYaw(targetYaw + 75.0F);

        boolean leftFree = canMove(client, playerBox, left);
        boolean rightFree = canMove(client, playerBox, right);

        releaseMovement(client);

        if (turnLeft && leftFree) {
            detourYaw = targetYaw - 75.0F;
            detourTicks = 22;
        } else if (rightFree) {
            detourYaw = targetYaw + 75.0F;
            detourTicks = 22;
        } else if (leftFree) {
            detourYaw = targetYaw - 75.0F;
            detourTicks = 22;
        } else {
            failedAttempts++;
            if (failedAttempts >= 4) {
                skipTarget(client);
                return;
            }
            detourYaw = targetYaw + 160.0F;
            detourTicks = 15;
        }

        turnLeft = !turnLeft;
        client.player.setYaw(detourYaw);
        client.options.forwardKey.setPressed(true);
    }

    private Vec3d directionFromYaw(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3d(
            -Math.sin(radians), 0, Math.cos(radians)
        );
    }

    private boolean canMove(
        MinecraftClient client, Box box, Vec3d direction
    ) {
        Vec3d offset = direction.normalize().multiply(0.65);
        return client.world.isSpaceEmpty(
            client.player, box.offset(offset)
        );
    }

    private Entity findNearest(MinecraftClient client) {
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity entity : client.world.getEntities()) {
            if (!isGift(entity) || !entity.isAlive()) continue;

            double heightDifference =
                entity.getBoundingBox().getCenter().y -
                client.player.getEntityPos().y;

            if (heightDifference > 2.5) continue;

            double distance = client.player.squaredDistanceTo(entity);

            if (distance < bestDistance && distance < 32 * 32) {
                best = entity;
                bestDistance = distance;
            }
        }

        return best;
    }

    private boolean isGift(Entity entity) {
        if (entity.getType() != EntityType.INTERACTION) return false;

        Vec3d pos = entity.getEntityPos();

        double dx = pos.x - IGNORE_X;
        double dy = pos.y - IGNORE_Y;
        double dz = pos.z - IGNORE_Z;

        return dx * dx + dy * dy + dz * dz > 2.25;
    }

    private void skipTarget(MinecraftClient client) {
        target = null;
        detourTicks = 0;
        stuckTicks = 0;
        failedAttempts = 0;
        lastDistance = Double.MAX_VALUE;
        searchCooldown = 1;
        releaseMovement(client);
    }

    private void releaseSideMovement(MinecraftClient client) {
        client.options.backKey.setPressed(false);
        client.options.leftKey.setPressed(false);
        client.options.rightKey.setPressed(false);
        client.options.sprintKey.setPressed(false);
    }

    private void releaseMovement(MinecraftClient client) {
        client.options.forwardKey.setPressed(false);
        client.options.backKey.setPressed(false);
        client.options.leftKey.setPressed(false);
        client.options.rightKey.setPressed(false);
        client.options.sprintKey.setPressed(false);
    }
}
