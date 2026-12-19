/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.combat;


import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixininterface.IVec3;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.entity.EntityUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MaceItem;

public class Criticals extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgMace = settings.createGroup("Mace");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Packet modes spread spoofed position packets across client ticks.")
        .defaultValue(Mode.Packet)
        .build()
    );

    private final Setting<Boolean> ka = sgGeneral.add(new BoolSetting.Builder()
        .name("only-killaura")
        .description("Only performs crits when using killaura.")
        .defaultValue(false)
        .visible(() -> mode.get() != Mode.None)
        .build()
    );

    private final Setting<Boolean> mace = sgMace.add(new BoolSetting.Builder()
        .name("smash-attack")
        .description("Will always perform smash attacks when using a mace.")
        .defaultValue(true)
        .build()
    );

    private ServerboundAttackPacket attackPacket;
    private ServerboundPunchPacket swingPacket;
    private boolean sendPackets;
    private int sendTimer;
    private double lastY;
    private boolean waitingForPeak;
    private double[] packetHeights;
    private int packetIndex;
    private double packetBaseY;
    private boolean suppressMovementPackets;
    private boolean sendingSpoofPacket;
    private boolean sendingQueuedPackets;
    private final Setting<Double> extraHeight = sgMace.add(new DoubleSetting.Builder()
        .name("additional-height")
        .description("Additional height used by the Mace packet sequence.")
        .defaultValue(0.0)
        .min(0)
        .sliderRange(0, 100)
        .visible(mace::get)
        .build()
    );

    public Criticals() {
        super(Categories.Combat, "criticals", "Performs critical attacks when you hit your target.");
    }

    @Override
    public void onActivate() {
        attackPacket = null;
        swingPacket = null;
        sendPackets = false;
        sendTimer = 0;
        lastY = 0;
        waitingForPeak = false;
        packetHeights = null;
        packetIndex = 0;
        suppressMovementPackets = false;
        sendingSpoofPacket = false;
        sendingQueuedPackets = false;
    }

    @EventHandler
    private void onSendPacket(PacketEvent.Send event) {
        if (event.packet instanceof ServerboundMovePlayerPacket movePacket && movePacket.hasPosition()
            && suppressMovementPackets && !sendingSpoofPacket) {
            event.cancel();
            return;
        }

        if (sendingQueuedPackets) return;

        if (event.packet instanceof ServerboundAttackPacket(int entityId)) {
            if (mace.get() && mc.player.getMainHandItem().getItem() instanceof MaceItem) {
                if (mc.player.isFallFlying() || !mc.player.onGround()) return;

                if (!sendPackets) beginPacketCrit((ServerboundAttackPacket) event.packet, 0, 1.501 + extraHeight.get(), 0);
                event.cancel();
            } else {
                if (skipCrit()) return;

                Entity entity = mc.level.getEntity(entityId);

                if (!(entity instanceof LivingEntity) || (entity != Modules.get().get(KillAura.class).getTarget() && ka.get()))
                    return;

                switch (mode.get()) {
                    case Packet, UpdatedNCP, OldNCP -> {
                        if (!sendPackets) {
                            switch (mode.get()) {
                                case Packet -> beginPacketCrit((ServerboundAttackPacket) event.packet, 0.0625, 0);
                                case UpdatedNCP -> beginPacketCrit((ServerboundAttackPacket) event.packet, 0.0000008, 0);
                                case OldNCP -> beginPacketCrit((ServerboundAttackPacket) event.packet, 0.11, 0.1100013579, 0.0000013579);
                                default -> { }
                            }
                            event.cancel();
                        } else {
                            event.cancel();
                        }
                    }
                    case Jump, MiniJump -> {
                        if (!sendPackets) {
                            if (mode.get() == Mode.Jump) {
                                beginJumpCrit((ServerboundAttackPacket) event.packet);
                            } else {
                                sendPackets = true;
                                attackPacket = (ServerboundAttackPacket) event.packet;
                                waitingForPeak = false;
                                ((IVec3) mc.player.getDeltaMovement()).meteor$setY(0.25);
                                sendTimer = 4;
                            }
                            event.cancel();
                        } else {
                            event.cancel();
                        }
                    }
                }
            }
        } else if (event.packet instanceof ServerboundPunchPacket serverboundPunchPacket) {
            if (sendPackets && swingPacket == null) {
                swingPacket = serverboundPunchPacket;
                event.cancel();
            } else if (skipCrit()) return;
        }
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        suppressMovementPackets = false;
        if (sendPackets) {
            if (packetHeights != null) {
                suppressMovementPackets = true;
                sendingSpoofPacket = true;
                try {
                    double height = packetHeights[packetIndex++];
                    mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(
                        mc.player.getX(), packetBaseY + height, mc.player.getZ(), false, false
                    ));
                } finally {
                    sendingSpoofPacket = false;
                }

                if (packetIndex >= packetHeights.length) {
                    if (attackPacket != null && swingPacket != null) {
                        sendingQueuedPackets = true;
                        try {
                            mc.getConnection().send(attackPacket);
                            mc.getConnection().send(swingPacket);
                        } finally {
                            sendingQueuedPackets = false;
                        }
                    }
                    attackPacket = null;
                    swingPacket = null;
                    packetHeights = null;
                    packetIndex = 0;
                    sendPackets = false;
                }
                return;
            }

            if (waitingForPeak) {
                double currentY = mc.player.getY();
                if (currentY <= lastY) {
                    waitingForPeak = false;
                    sendTimer = 0; // Attack on next tick after reaching peak
                }
                lastY = currentY;
                return;
            }

            if (sendTimer <= 0) {
                if (attackPacket == null || swingPacket == null) {
                    sendPackets = false;
                    waitingForPeak = false;
                    return;
                }
                mc.getConnection().send(attackPacket);
                mc.getConnection().send(swingPacket);

                attackPacket = null;
                swingPacket = null;

                sendPackets = false;
                waitingForPeak = false;
            } else {
                sendTimer--;
            }
        }
    }

    private void beginPacketCrit(ServerboundAttackPacket packet, double... heights) {
        sendPackets = true;
        attackPacket = packet;
        swingPacket = null;
        packetHeights = heights;
        packetIndex = 0;
        packetBaseY = mc.player.getY();
        waitingForPeak = false;
    }

    private void beginJumpCrit(ServerboundAttackPacket packet) {
        sendPackets = true;
        attackPacket = packet;
        waitingForPeak = true;
        mc.player.jumpFromGround();
        lastY = mc.player.getY();
    }

    private boolean skipCrit() {
        if (EntityUtils.isInCobweb(mc.player) && (mode.get() == Mode.Jump || mode.get() == Mode.MiniJump))
            return true;

        return !mc.player.onGround() || mc.player.isInWater() || mc.player.isInLava() || mc.player.onClimbable();
    }

    @Override
    public String getInfoString() {
        return mode.get().name();
    }

    public enum Mode {
        None,
        Packet,
        UpdatedNCP,
        OldNCP,
        Jump,
        MiniJump
    }
}
