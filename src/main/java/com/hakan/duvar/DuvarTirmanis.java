package com.hakan.duvar;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class DuvarTirmanis implements ClientModInitializer {
    private boolean acik = false;
    private boolean zipladi = false;
    private boolean bitti = false;
    private double yerY = Double.NaN;

    @Override
    public void onInitializeClient() {
        KeyMapping tus = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Duvar Tirmanis Ac/Kapat", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (tus.consumeClick()) {
                acik = !acik;
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("Duvar Tirmanis: " + (acik ? "ACIK" : "KAPALI")), true);
                }
            }
            tick(mc);
        });
    }

    private void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        if (p.onGround()) {
            yerY = p.getY();
            zipladi = false;
            bitti = false;
            return;
        }
        if (p.getDeltaMovement().y > 0.2) zipladi = true;
        if (!acik || !zipladi || bitti || mc.screen != null || Double.isNaN(yerY)) return;
        if (p.getAbilities().flying || p.isFallFlying() || p.isInWater() || p.onClimbable()) return;
        if (!(p.getMainHandItem().getItem() instanceof BlockItem)) return;

        BlockPos hedef = BlockPos.containing(p.getX(), yerY, p.getZ());
        if (p.getY() < yerY || !mc.level.getBlockState(hedef).canBeReplaced()) return;

        // Yandaki duvari bul (kosedeyse en az donus gerektireni sec)
        Vec3 goz = p.getEyePosition();
        float enIyiYaw = 0, enIyiPitch = 0, enAz = Float.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos duvar = hedef.relative(d);
            BlockState s = mc.level.getBlockState(duvar);
            // sandik gibi acilan bloklari atla
            if (s.hasBlockEntity() || !s.isFaceSturdy(mc.level, duvar, d.getOpposite())) continue;
            double dx = hedef.getX() + 0.5 + d.getStepX() * 0.51 - goz.x;
            double dy = hedef.getY() + 0.5 - goz.y;
            double dz = hedef.getZ() + 0.5 + d.getStepZ() * 0.51 - goz.z;
            float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            float fark = Math.abs(Mth.wrapDegrees(yaw - p.getYRot()));
            if (fark < enAz) {
                enAz = fark;
                enIyiYaw = yaw;
                enIyiPitch = pitch;
            }
        }
        if (enAz == Float.MAX_VALUE) return; // yanda duvar yok

        // Kamerayi fareyle ceviriyormus gibi yumusak dondur
        p.setYRot(p.getYRot() + Mth.clamp(Mth.wrapDegrees(enIyiYaw - p.getYRot()) * 0.6f, -40f, 40f));
        p.setXRot(p.getXRot() + Mth.clamp((enIyiPitch - p.getXRot()) * 0.6f, -40f, 40f));

        // Tepe noktasinda ve nisan gercekten dogru yuzeydeyken koy
        if (p.getY() < hedef.getY() + 1.0 || p.getDeltaMovement().y > 0.1) return;
        if (p.pick(p.blockInteractionRange(), 1.0f, false) instanceof BlockHitResult h
                && h.getType() == HitResult.Type.BLOCK
                && h.getBlockPos().relative(h.getDirection()).equals(hedef)
                && mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, h).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            bitti = true;
        }
    }
}
