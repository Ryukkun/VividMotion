package fox.ryukkun_.vividmotion.platform;

import fox.ryukkun_.MapPacket;
import org.bukkit.entity.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class PacketSender {
    private static final PacketSendInterface CONNECTION;
    private static final List<?> EMPTY_ICONS = Collections.emptyList();

    static {
        if (MCVersion.isNewerThan(MCVersion.v26_1)
                || (MCVersion.isNewerThan(MCVersion.v1_20_5) && hasClass("net.minecraft.network.protocol.game.ClientboundMapItemDataPacket"))) {
            CONNECTION = new v26_1();
        } else if (MCVersion.isNewerThan(MCVersion.v1_20_5)) {
            CONNECTION = new v1_20_5();
        } else if (MCVersion.isNewerThan(MCVersion.v1_17_R1)) {
            CONNECTION = new v1_17_R1();
        } else if (MCVersion.isNewerThan(MCVersion.v1_14_R1)) {
            CONNECTION = new v1_14_R1();
        } else {
            CONNECTION = new LessThanV1_14_R1();
        }
    }

    private PacketSender() {}

    public static final class CompiledPacket {
        public final int mapId;
        public final int payloadBytes;
        final Object nmsPacket;

        CompiledPacket(int mapId, int payloadBytes, Object nmsPacket) {
            this.mapId = mapId;
            this.payloadBytes = payloadBytes;
            this.nmsPacket = nmsPacket;
        }
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** Builds immutable NMS packets once so they can be reused across all viewers. */
    public static List<CompiledPacket> compilePackets(List<MapPacket> packets) {
        if (packets == null || packets.isEmpty()) {
            return Collections.emptyList();
        }
        List<CompiledPacket> compiled = new ArrayList<>(packets.size());
        for (MapPacket packet : packets) {
            Object nms = CONNECTION.createNmsPacket(packet);
            if (nms != null) {
                int approxBytes = (packet.color != null ? packet.color.length : 0) + 25;
                compiled.add(new CompiledPacket(packet.mapId, approxBytes, nms));
            }
        }
        return compiled;
    }

    public static void sendCompiled(Player player, List<CompiledPacket> compiledPackets) {
        if (compiledPackets == null || compiledPackets.isEmpty() || !player.isOnline()) {
            return;
        }
        CONNECTION.sendCompiled(player, compiledPackets);
    }

    public static void sendPacket(Player player, List<MapPacket> packets) {
        if (packets == null || packets.isEmpty() || !player.isOnline()) {
            return;
        }
        sendCompiled(player, compilePackets(packets));
    }

    private interface PacketSendInterface {
        Object createNmsPacket(MapPacket packet);

        void sendCompiled(Player player, List<CompiledPacket> compiledPackets);
    }

    private static abstract class ReflectionSenderBase implements PacketSendInterface {
        protected MethodHandle getHandleMh;
        protected MethodHandle getConnectionMh;
        protected MethodHandle sendPacketMh;

        protected void initConnectionHandles(Class<?> craftPlayerClass, Class<?> playerClass, Class<?> connectionClass, Method sendMethod, Field connField)
                throws IllegalAccessException, NoSuchMethodException {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            getHandleMh = lookup.unreflect(craftPlayerClass.getMethod("getHandle"));
            getConnectionMh = lookup.unreflectGetter(connField);
            sendPacketMh = lookup.unreflect(sendMethod);
        }

        @Override
        public void sendCompiled(Player player, List<CompiledPacket> compiledPackets) {
            try {
                Object handle = getHandleMh.invoke(player);
                Object connection = getConnectionMh.invoke(handle);
                for (int i = 0, n = compiledPackets.size(); i < n; i++) {
                    sendPacketMh.invoke(connection, compiledPackets.get(i).nmsPacket);
                }
            } catch (Throwable e) {
                e.printStackTrace();
            }
        }
    }

    /** Unobfuscated Mojang-mapped runtime (Minecraft 26.1+ and Mojang-mapped Paper 1.20.5+). */
    private static class v26_1 extends ReflectionSenderBase {
        private static final ConcurrentHashMap<Integer, Object> MAP_ID_CACHE = new ConcurrentHashMap<>();
        private static Constructor<?> mapPacketCo;
        private static Constructor<?> mapPatchCo;
        private static Constructor<?> mapIdCo;

        v26_1() {
            try {
                Class<?> mapPacketClass = Class.forName("net.minecraft.network.protocol.game.ClientboundMapItemDataPacket");
                Class<?> connectionClass = Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl");
                Class<?> playerClass = Class.forName("net.minecraft.server.level.ServerPlayer");
                Class<?> patchClass = Class.forName("net.minecraft.world.level.saveddata.maps.MapItemSavedData$MapPatch");
                Class<?> packetClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> mapIdClass = Class.forName("net.minecraft.world.level.saveddata.maps.MapId");
                Class<?> craftPlayerClass = MCVersion.craftBukkitClass("entity.CraftPlayer");

                mapIdCo = mapIdClass.getConstructor(int.class);
                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(mapIdClass, byte.class, boolean.class, java.util.Collection.class, patchClass);

                initConnectionHandles(
                        craftPlayerClass,
                        playerClass,
                        connectionClass,
                        Reflection.findMethod(connectionClass, void.class, packetClass),
                        Reflection.findField(playerClass, connectionClass)
                );
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public Object createNmsPacket(MapPacket packet) {
            try {
                Object mapIdObj = MAP_ID_CACHE.computeIfAbsent(packet.mapId, id -> {
                    try {
                        return mapIdCo.newInstance(id);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                return mapPacketCo.newInstance(
                        mapIdObj,
                        (byte) 4,
                        false,
                        EMPTY_ICONS,
                        mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                );
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

    private static class v1_20_5 extends ReflectionSenderBase {
        private static final ConcurrentHashMap<Integer, Object> MAP_ID_CACHE = new ConcurrentHashMap<>();
        private static Constructor<?> mapPacketCo;
        private static Constructor<?> mapPatchCo;
        private static Constructor<?> mapIdCo;

        v1_20_5() {
            try {
                Class<?> mapPacketClass = Class.forName("net.minecraft.network.protocol.game.PacketPlayOutMap");
                Class<?> connectionClass = Class.forName("net.minecraft.server.network.PlayerConnection");
                Class<?> playerClass = Class.forName("net.minecraft.server.level.EntityPlayer");
                Class<?> patchClass = Class.forName("net.minecraft.world.level.saveddata.maps.WorldMap$"
                        + (MCVersion.isNewerThan(MCVersion.v1_21_2) ? "c" : "b"));
                Class<?> packetClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> mapIdClass = Class.forName("net.minecraft.world.level.saveddata.maps.MapId");
                Class<?> craftPlayerClass = MCVersion.craftBukkitClass("entity.CraftPlayer");

                mapIdCo = mapIdClass.getConstructor(int.class);
                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(mapIdClass, byte.class, boolean.class, java.util.Collection.class, patchClass);

                initConnectionHandles(
                        craftPlayerClass,
                        playerClass,
                        connectionClass,
                        Reflection.findMethod(connectionClass, void.class, packetClass),
                        Reflection.findField(playerClass, connectionClass)
                );
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public Object createNmsPacket(MapPacket packet) {
            try {
                Object mapIdObj = MAP_ID_CACHE.computeIfAbsent(packet.mapId, id -> {
                    try {
                        return mapIdCo.newInstance(id);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                return mapPacketCo.newInstance(
                        mapIdObj,
                        (byte) 4,
                        false,
                        EMPTY_ICONS,
                        mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                );
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

    private static class v1_17_R1 extends ReflectionSenderBase {
        private static Constructor<?> mapPacketCo;
        private static Constructor<?> mapPatchCo;

        v1_17_R1() {
            try {
                Class<?> mapPacketClass = Class.forName("net.minecraft.network.protocol.game.PacketPlayOutMap");
                Class<?> connectionClass = Class.forName("net.minecraft.server.network.PlayerConnection");
                Class<?> playerClass = Class.forName("net.minecraft.server.level.EntityPlayer");
                Class<?> patchClass = Class.forName("net.minecraft.world.level.saveddata.maps.WorldMap$b");
                Class<?> packetClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> craftPlayerClass = MCVersion.craftBukkitClass("entity.CraftPlayer");

                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(int.class, byte.class, boolean.class, java.util.Collection.class, patchClass);

                initConnectionHandles(
                        craftPlayerClass,
                        playerClass,
                        connectionClass,
                        Reflection.findMethod(connectionClass, void.class, packetClass),
                        Reflection.findField(playerClass, connectionClass)
                );
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public Object createNmsPacket(MapPacket packet) {
            try {
                return mapPacketCo.newInstance(
                        packet.mapId,
                        (byte) 4,
                        false,
                        EMPTY_ICONS,
                        mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                );
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

    private static class v1_14_R1 extends ReflectionSenderBase {
        private static Constructor<?> mapPacketCo;

        v1_14_R1() {
            try {
                Class<?> c = MCVersion.nmsClass("PacketPlayOutMap");
                mapPacketCo = c.getConstructor(int.class, byte.class, boolean.class, boolean.class, java.util.Collection.class, byte[].class, int.class, int.class, int.class, int.class);
                Class<?> connectionClass = MCVersion.nmsClass("PlayerConnection");
                Class<?> playerClass = MCVersion.nmsClass("EntityPlayer");
                initConnectionHandles(
                        MCVersion.craftBukkitClass("entity.CraftPlayer"),
                        playerClass,
                        connectionClass,
                        connectionClass.getMethod("sendPacket", MCVersion.nmsClass("Packet")),
                        playerClass.getField("playerConnection")
                );
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public Object createNmsPacket(MapPacket packet) {
            try {
                return mapPacketCo.newInstance(
                        packet.mapId, (byte) 4, false, false, EMPTY_ICONS,
                        packet.color, packet.sX, packet.sY, packet.fX, packet.fY
                );
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }

    private static class LessThanV1_14_R1 extends ReflectionSenderBase {
        private static Constructor<?> mapPacketCo;

        LessThanV1_14_R1() {
            try {
                Class<?> c = MCVersion.nmsClass("PacketPlayOutMap");
                mapPacketCo = c.getConstructor(int.class, byte.class, boolean.class, java.util.Collection.class, byte[].class, int.class, int.class, int.class, int.class);
                Class<?> connectionClass = MCVersion.nmsClass("PlayerConnection");
                Class<?> playerClass = MCVersion.nmsClass("EntityPlayer");
                initConnectionHandles(
                        MCVersion.craftBukkitClass("entity.CraftPlayer"),
                        playerClass,
                        connectionClass,
                        connectionClass.getMethod("sendPacket", MCVersion.nmsClass("Packet")),
                        playerClass.getField("playerConnection")
                );
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public Object createNmsPacket(MapPacket packet) {
            try {
                return mapPacketCo.newInstance(
                        packet.mapId, (byte) 4, false, EMPTY_ICONS,
                        packet.color, packet.sX, packet.sY, packet.fX, packet.fY
                );
            } catch (Exception e) {
                e.printStackTrace();
                return null;
            }
        }
    }
}
