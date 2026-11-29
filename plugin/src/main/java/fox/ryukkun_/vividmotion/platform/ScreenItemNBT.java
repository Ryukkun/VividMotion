package fox.ryukkun_.vividmotion.platform;

import de.tr7zw.changeme.nbtapi.NBT;
import de.tr7zw.changeme.nbtapi.iface.ReadWriteNBT;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

public class ScreenItemNBT {
    private static final String ROOT_KEY = "VividMotion";
    private static final String SCREEN_NAME_KEY = "ScreenName";
    private static final String ITEM_TYPE_KEY = "Item";

    public final ReadWriteNBT nbt;

    public ScreenItemNBT(ItemStack itemStack) {
        this.nbt = NBT.itemStackToNBT(itemStack);
    }

    public ItemStack toItemStack() {
        return NBT.itemStackFromNBT(nbt);
    }

    private static ReadWriteNBT customDataCompound(ReadWriteNBT nbt) {
        if (MCVersion.isNewerThan(MCVersion.v1_20_5)) {
            return nbt.getOrCreateCompound("components")
                    .getOrCreateCompound("minecraft:custom_data")
                    .getOrCreateCompound(ROOT_KEY);
        }
        return nbt.getOrCreateCompound("tag").getOrCreateCompound(ROOT_KEY);
    }

    public void setScreenName(String name) {
        customDataCompound(nbt).setString(SCREEN_NAME_KEY, name);
    }

    public static String getScreenName(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType() == Material.AIR) {
            return "";
        }
        return customDataCompound(NBT.itemStackToNBT(itemStack)).getString(SCREEN_NAME_KEY);
    }

    public void setScreenItemType(ItemType itemType) {
        customDataCompound(nbt).setByte(ITEM_TYPE_KEY, itemType.getId());
    }

    public static Byte getScreenItemType(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType() == Material.AIR) {
            return null;
        }
        return customDataCompound(NBT.itemStackToNBT(itemStack)).getByte(ITEM_TYPE_KEY);
    }

    public void setMapId(int id) {
        setMapId(nbt, id);
    }

    public static void setMapId(ReadWriteNBT nbt, int id) {
        if (MCVersion.isNewerThan(MCVersion.v1_20_5)) {
            nbt.getOrCreateCompound("components").setInteger("minecraft:map_id", id);
        } else if (MCVersion.isNewerThan(MCVersion.v1_13_R1)) {
            nbt.getOrCreateCompound("tag").setInteger("map", id);
        } else {
            nbt.setShort("Damage", (short) id);
        }
    }

    public static Integer getMapId(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType() != Material.MAP) {
            return null;
        }
        ReadWriteNBT nbt = NBT.itemStackToNBT(itemStack);
        if (MCVersion.isNewerThan(MCVersion.v1_20_5)) {
            return nbt.getOrCreateCompound("components").getInteger("minecraft:map_id");
        } else if (MCVersion.isNewerThan(MCVersion.v1_13_R1)) {
            return nbt.getOrCreateCompound("tag").getInteger("map");
        } else {
            return (int) nbt.getShort("Damage");
        }
    }

    public static boolean isScreenPlacer(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType() != Material.ITEM_FRAME) {
            return false;
        }
        return Byte.valueOf(ItemType.SCREEN_PLACER.getId()).equals(getScreenItemType(itemStack));
    }

    public static boolean isScreenMap(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType() != Material.MAP) {
            return false;
        }
        return Byte.valueOf(ItemType.SCREEN_MAP.getId()).equals(getScreenItemType(itemStack));
    }

    /** Creates the placement ItemFrame item unified under the "Screen" naming. */
    public static ItemStack createScreenPlacerItem(String screenName) {
        ItemStack item = new ItemStack(Material.ITEM_FRAME);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.GRAY + "Screen: " + ChatColor.WHITE + ChatColor.BOLD + screenName);
            meta.setLore(Arrays.asList(
                    ChatColor.GREEN + "右クリック: " + ChatColor.GRAY + "スクリーンを設置",
                    ChatColor.RED + "左クリック: " + ChatColor.GRAY + "スクリーンを一括撤去"
            ));
            meta.addEnchant(Enchantment.ARROW_DAMAGE, 0, false);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        ScreenItemNBT nbt = new ScreenItemNBT(item);
        nbt.setScreenItemType(ItemType.SCREEN_PLACER);
        nbt.setScreenName(screenName);
        return nbt.toItemStack();
    }

    public enum ItemType {
        SCREEN_PLACER((byte) 1),
        SCREEN_MAP((byte) 2);

        private final byte id;

        ItemType(byte id) {
            this.id = id;
        }

        public byte getId() {
            return id;
        }
    }
}
