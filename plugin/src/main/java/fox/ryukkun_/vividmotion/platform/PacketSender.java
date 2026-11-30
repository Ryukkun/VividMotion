package fox.ryukkun_.vividmotion.platform;

import fox.ryukkun_.MapPacket;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class PacketSender {
    private static final PacketSendInterface CONNECTION;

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

    private static boolean hasClass(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private PacketSender() {}

    public static void sendPacket(Player player, List<MapPacket> packets) {
        if (packets == null || packets.isEmpty() || !player.isOnline()) {
            return;
        }
        CONNECTION.sendPacket(player, packets);
    }

    private interface PacketSendInterface {
        void sendPacket(Player player, List<MapPacket> packets);
    }

    /** Unobfuscated Mojang-mapped runtime (Minecraft 26.1+ and Mojang-mapped Paper 1.20.5+). */
    private static class v26_1 implements PacketSendInterface {
        private static Constructor<?> mapPacketCo;
        private static Method getHandleMethod;
        private static Method sendPacketMethod;
        private static Field connectionF;
        private static Constructor<?> mapPatchCo;
        private static Constructor<?> mapIdCo;

        static {
            try {
                Class<?> mapPacketClass = Class.forName("net.minecraft.network.protocol.game.ClientboundMapItemDataPacket");
                Class<?> connectionClass = Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl");
                Class<?> playerClass = Class.forName("net.minecraft.server.level.ServerPlayer");
                Class<?> patchClass = Class.forName("net.minecraft.world.level.saveddata.maps.MapItemSavedData$MapPatch");
                Class<?> packetClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> mapIdClass = Class.forName("net.minecraft.world.level.saveddata.maps.MapId");
                Class<?> craftPlayerClass = MCVersion.craftBukkitClass("entity.CraftPlayer");

                mapIdCo = mapIdClass.getConstructor(int.class);
                getHandleMethod = craftPlayerClass.getMethod("getHandle");
                sendPacketMethod = Reflection.findMethod(connectionClass, void.class, packetClass);
                connectionF = Reflection.findField(playerClass, connectionClass);
                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(mapIdClass, byte.class, boolean.class, Collection.class, patchClass);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void sendPacket(Player player, List<MapPacket> packets) {
            try {
                Object connection = connectionF.get(getHandleMethod.invoke(player));
                List<?> icons = new ArrayList<>();
                for (MapPacket packet : packets) {
                    Object pkt = mapPacketCo.newInstance(
                            mapIdCo.newInstance(packet.mapId),
                            (byte) 4,
                            false,
                            icons,
                            mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                    );
                    sendPacketMethod.invoke(connection, pkt);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static class v1_20_5 implements PacketSendInterface {
        private static Constructor<?> mapPacketCo;
        private static Method getHandleMethod;
        private static Method sendPacketMethod;
        private static Field connectionF;
        private static Constructor<?> mapPatchCo;
        private static Constructor<?> mapIdCo;

        static {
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
                getHandleMethod = craftPlayerClass.getMethod("getHandle");
                sendPacketMethod = Reflection.findMethod(connectionClass, void.class, packetClass);
                connectionF = Reflection.findField(playerClass, connectionClass);
                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(mapIdClass, byte.class, boolean.class, Collection.class, patchClass);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void sendPacket(Player player, List<MapPacket> packets) {
            try {
                Object connection = connectionF.get(getHandleMethod.invoke(player));
                List<?> icons = new ArrayList<>();
                for (MapPacket packet : packets) {
                    Object pkt = mapPacketCo.newInstance(
                            mapIdCo.newInstance(packet.mapId),
                            (byte) 4,
                            false,
                            icons,
                            mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                    );
                    sendPacketMethod.invoke(connection, pkt);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static class v1_17_R1 implements PacketSendInterface {
        private static Constructor<?> mapPacketCo;
        private static Method getHandleMethod;
        private static Method sendPacketMethod;
        private static Field connectionF;
        private static Constructor<?> mapPatchCo;

        static {
            try {
                Class<?> mapPacketClass = Class.forName("net.minecraft.network.protocol.game.PacketPlayOutMap");
                Class<?> connectionClass = Class.forName("net.minecraft.server.network.PlayerConnection");
                Class<?> playerClass = Class.forName("net.minecraft.server.level.EntityPlayer");
                Class<?> patchClass = Class.forName("net.minecraft.world.level.saveddata.maps.WorldMap$b");
                Class<?> packetClass = Class.forName("net.minecraft.network.protocol.Packet");
                Class<?> craftPlayerClass = MCVersion.craftBukkitClass("entity.CraftPlayer");

                getHandleMethod = craftPlayerClass.getMethod("getHandle");
                sendPacketMethod = Reflection.findMethod(connectionClass, void.class, packetClass);
                connectionF = Reflection.findField(playerClass, connectionClass);
                mapPatchCo = patchClass.getConstructor(int.class, int.class, int.class, int.class, byte[].class);
                mapPacketCo = mapPacketClass.getConstructor(int.class, byte.class, boolean.class, Collection.class, patchClass);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void sendPacket(Player player, List<MapPacket> packets) {
            try {
                Object connection = connectionF.get(getHandleMethod.invoke(player));
                List<?> icons = new ArrayList<>();
                for (MapPacket packet : packets) {
                    Object pkt = mapPacketCo.newInstance(
                            packet.mapId,
                            (byte) 4,
                            false,
                            icons,
                            mapPatchCo.newInstance(packet.sX, packet.sY, packet.fX, packet.fY, packet.color)
                    );
                    sendPacketMethod.invoke(connection, pkt);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static class v1_14_R1 implements PacketSendInterface {
        private static Constructor<?> mapPacketCo;
        private static Method getHandleMethod;
        private static Method sendPacketMethod;
        private static Field connectionF;

        static {
            try {
                Class<?> c = MCVersion.nmsClass("PacketPlayOutMap");
                mapPacketCo = c.getConstructor(int.class, byte.class, boolean.class, boolean.class, Collection.class, byte[].class, int.class, int.class, int.class, int.class);
                sendPacketMethod = MCVersion.nmsClass("PlayerConnection").getMethod("sendPacket", MCVersion.nmsClass("Packet"));
                connectionF = MCVersion.nmsClass("EntityPlayer").getField("playerConnection");
                getHandleMethod = MCVersion.craftBukkitClass("entity.CraftPlayer").getMethod("getHandle");
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void sendPacket(Player player, List<MapPacket> packets) {
            try {
                Object connection = connectionF.get(getHandleMethod.invoke(player));
                List<?> icons = new ArrayList<>();
                for (MapPacket packet : packets) {
                    Object pkt = mapPacketCo.newInstance(
                            packet.mapId, (byte) 4, false, false, icons,
                            packet.color, packet.sX, packet.sY, packet.fX, packet.fY
                    );
                    sendPacketMethod.invoke(connection, pkt);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static class LessThanV1_14_R1 implements PacketSendInterface {
        private static Constructor<?> mapPacketCo;
        private static Method getHandleMethod;
        private static Method sendPacketMethod;
        private static Field connectionF;

        static {
            try {
                Class<?> c = MCVersion.nmsClass("PacketPlayOutMap");
                mapPacketCo = c.getConstructor(int.class, byte.class, boolean.class, Collection.class, byte[].class, int.class, int.class, int.class, int.class);
                sendPacketMethod = MCVersion.nmsClass("PlayerConnection").getMethod("sendPacket", MCVersion.nmsClass("Packet"));
                connectionF = MCVersion.nmsClass("EntityPlayer").getField("playerConnection");
                getHandleMethod = MCVersion.craftBukkitClass("entity.CraftPlayer").getMethod("getHandle");
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @Override
        public void sendPacket(Player player, List<MapPacket> packets) {
            try {
                Object connection = connectionF.get(getHandleMethod.invoke(player));
                List<?> icons = new ArrayList<>();
                for (MapPacket packet : packets) {
                    Object pkt = mapPacketCo.newInstance(
                            packet.mapId, (byte) 4, false, icons,
                            packet.color, packet.sX, packet.sY, packet.fX, packet.fY
                    );
                    sendPacketMethod.invoke(connection, pkt);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
