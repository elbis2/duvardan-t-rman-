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

import java.util.concurrent.ThreadLocalRandom;

public class DuvarTirmanis implements ClientModInitializer {
    private boolean acik = false;
    private boolean zipladi = false;
    private boolean bitti = false;

    // Her ziplama/tirmanis adiminda gercek baslangic ve hedef katman takibi
    private int baslangicYBlock = Integer.MIN_VALUE;
    private int ardisikKoymaSayaci = 0;

    // Blok koyduktan sonra 2-3 blokluk parkur boslugu birakmak icin atlanacak yukseklik adimi
    private int boslukAdimi = 2;

    // Hizli kosu (Ctrl) sirasinda dogal gorunen bakis gecisi ve donusu
    private Float oncekiYaw = null;
    private Float oncekiPitch = null;
    private int donusTick = 0;
    private int beklemeTick = 0;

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

        // Blok koyulduktan sonra eski bakis acisina yumusak donus
        if (donusTick > 0 && oncekiYaw != null && oncekiPitch != null) {
            float donusHizi = 0.30f;
            float dyaw = Mth.wrapDegrees(oncekiYaw - p.getYRot()) * donusHizi;
            float dpitch = (oncekiPitch - p.getXRot()) * donusHizi;
            p.setYRot(p.getYRot() + dyaw);
            p.setXRot(Mth.clamp(p.getXRot() + dpitch, -90f, 90f));
            donusTick--;
            if (donusTick == 0) {
                oncekiYaw = null;
                oncekiPitch = null;
            }
        }

        if (beklemeTick > 0) {
            beklemeTick--;
        }

        // Shift basiliysa mudale etme (kullanici shift kullanmadan ctrl ile kosarak ilerleyecek)
        if (p.isShiftKeyDown() || p.isCrouching()) {
            return;
        }

        if (p.onGround()) {
            int guncelY = (int) Math.floor(p.getY());
            if (baslangicYBlock == Integer.MIN_VALUE || guncelY > baslangicYBlock) {
                baslangicYBlock = guncelY;
            } else if (guncelY < baslangicYBlock - 1) {
                // Asagi dustuyse yeni seviyeden tekrar basla
                baslangicYBlock = guncelY;
                ardisikKoymaSayaci = 0;
            }
            zipladi = false;
            bitti = false;
            return;
        }

        // Ziplama baslangici (kosarken / sprint sirasinda da yakalar)
        if (p.getDeltaMovement().y > 0.18) {
            zipladi = true;
        }

        if (!acik || !zipladi || bitti || beklemeTick > 0 || mc.screen != null) return;
        if (p.getAbilities().flying || p.isFallFlying() || p.isInWater() || p.onClimbable()) return;
        if (!(p.getMainHandItem().getItem() instanceof BlockItem)) return;

        // Kosarken (sprinting) daha seri yukari tirmanma penceresi:
        // Yere inip takilmadan, ziplamanin tepe noktasina dogru (vy <= 0.14 ve y >= baslangicYBlock + 1)
        int mevcutYBlock = (int) Math.floor(p.getY());
        if (baslangicYBlock == Integer.MIN_VALUE) {
            baslangicYBlock = mevcutYBlock;
        }

        // 2-3 blokluk parkur boslugu: her boslukAdimi (2 veya 3) katmanda bir bosluk birakarak
        // asagi dusmeden yukari tirmanis ritmi olusturur.
        int cikilanKatman = mevcutYBlock - baslangicYBlock;
        if (cikilanKatman > 0 && cikilanKatman % boslukAdimi == 0 && ardisikKoymaSayaci > 0 && ardisikKoymaSayaci % boslukAdimi == 0) {
            // 2-3 blok bosluk birakildi; sonraki adimda 2 ve 3 arasinda degis
            boslukAdimi = (boslukAdimi == 2) ? 3 : 2;
            ardisikKoymaSayaci = 0;
            return;
        }

        // Altina (veya hemen ayak hizasindaki bosluga) blok koyarak yukselmeyi sagla
        BlockPos hedef = BlockPos.containing(p.getX(), Math.floor(p.getY() - 0.15), p.getZ());
        if (!mc.level.getBlockState(hedef).canBeReplaced()) {
            // Bir ust katmana gecildiyse ayak altindaki boslugu kontrol et
            hedef = BlockPos.containing(p.getX(), Math.floor(p.getY() - 0.95), p.getZ());
            if (!mc.level.getBlockState(hedef).canBeReplaced()) {
                return;
            }
        }

        // Yandaki duvari bul (kosarken ve zipleyorken en az aci farki gerektiren saglam yuzey)
        Vec3 goz = p.getEyePosition();
        float enIyiYaw = 0, enIyiPitch = 0, enAz = Float.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos duvar = hedef.relative(d);
            BlockState s = mc.level.getBlockState(duvar);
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
        if (enAz == Float.MAX_VALUE) return;

        // Surukleme/kitlenme hissi vermeyen, fare ivmesine benzer dogal bakis gecisi
        if (oncekiYaw == null && oncekiPitch == null) {
            oncekiYaw = p.getYRot();
            oncekiPitch = p.getXRot();
        }
        float oran = p.isSprinting() ? 0.48f : 0.40f;
        float mikroSapmaYaw = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.65f;
        float mikroSapmaPitch = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.55f;

        float adimYaw = Mth.clamp(Mth.wrapDegrees(enIyiYaw - p.getYRot()) * oran + mikroSapmaYaw, -26f, 26f);
        float adimPitch = Mth.clamp((enIyiPitch - p.getXRot()) * oran + mikroSapmaPitch, -24f, 24f);

        p.setYRot(p.getYRot() + adimYaw);
        p.setXRot(Mth.clamp(p.getXRot() + adimPitch, -90f, 90f));

        // Yuksege cikamadan dusmeyi onlemek icin tepeye yaklasirken erken/zamaninda blok koy
        if (p.getDeltaMovement().y > 0.16) return;

        if (p.pick(p.blockInteractionRange(), 1.0f, false) instanceof BlockHitResult h
                && h.getType() == HitResult.Type.BLOCK
                && h.getBlockPos().relative(h.getDirection()).equals(hedef)
                && mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, h).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            bitti = true;
            ardisikKoymaSayaci++;
            beklemeTick = p.isSprinting() ? 1 : 2;
            donusTick = 4;
        }
    }
}
