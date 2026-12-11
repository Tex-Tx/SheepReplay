package com.tex.sheepreplay.model;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.Color;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
/** 背包物品数据 */
public class InventoryItemData {
    private int typeId;           
    private int data;             
    private int amount;           
    private short durability;     
    private Map<String, Integer> enchantments; 
    private String displayName;   
    private List<String> lore;    
    private Integer leatherColor;
    /** 构造背包物品数据 */
    public InventoryItemData() {
        this.enchantments = new HashMap<>();
        this.lore = new ArrayList<>();
    }
    /** 从物品堆转换 */
    public static InventoryItemData fromItemStack(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return null;
        }
        InventoryItemData data = new InventoryItemData();
        data.setTypeId(item.getTypeId());
        data.setData(item.getData().getData());
        data.setAmount(item.getAmount());
        data.setDurability(item.getDurability());
        if (item.hasItemMeta() && item.getItemMeta().hasEnchants()) {
            for (Map.Entry<Enchantment, Integer> entry : item.getItemMeta().getEnchants().entrySet()) {
                data.addEnchantment(entry.getKey().getName(), entry.getValue());
            }
        }
        if (item.hasItemMeta()) {
            ItemMeta meta = item.getItemMeta();
            if (meta.hasDisplayName()) {
                data.setDisplayName(meta.getDisplayName());
            }
            if (meta.hasLore()) {
                data.setLore(meta.getLore());
            }
            if (meta instanceof LeatherArmorMeta) {
                LeatherArmorMeta leatherMeta = (LeatherArmorMeta) meta;
                Color color = leatherMeta.getColor();
                data.setLeatherColor((color.getRed() << 16) | (color.getGreen() << 8) | color.getBlue());
            }
        }
        return data;
    }
    /** 转为物品堆 */
    @SuppressWarnings("deprecation")
    public ItemStack toItemStack() {
        if (typeId == 0) {
            return null;
        }
        Material material = Material.getMaterial(typeId);
        if (material == null) {
            return null;
        }
        ItemStack item = new ItemStack(material, amount, durability);
        if (data > 0) {
            item.getData().setData((byte) data);
        }
        if (!enchantments.isEmpty()) {
            ItemMeta meta = item.getItemMeta();
            for (Map.Entry<String, Integer> entry : enchantments.entrySet()) {
                Enchantment ench = Enchantment.getByName(entry.getKey());
                if (ench != null) {
                    meta.addEnchant(ench, entry.getValue(), true);
                }
            }
            item.setItemMeta(meta);
        }
        if (displayName != null || (lore != null && !lore.isEmpty()) || leatherColor != null) {
            ItemMeta meta = item.getItemMeta();
            if (displayName != null) {
                meta.setDisplayName(displayName);
            }
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(lore);
            }
            if (leatherColor != null && meta instanceof LeatherArmorMeta) {
                LeatherArmorMeta leatherMeta = (LeatherArmorMeta) meta;
                int rgb = leatherColor;
                leatherMeta.setColor(Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF));
            }
            item.setItemMeta(meta);
        }
        return item;
    }
    /** 获取类型ID */
    public int getTypeId() {
        return typeId;
    }
    /** 设置类型ID */
    public void setTypeId(int typeId) {
        this.typeId = typeId;
    }
    /** 获取数据值 */
    public int getData() {
        return data;
    }
    /** 设置数据值 */
    public void setData(int data) {
        this.data = data;
    }
    /** 获取数量 */
    public int getAmount() {
        return amount;
    }
    /** 设置数量 */
    public void setAmount(int amount) {
        this.amount = amount;
    }
    /** 获取耐久度 */
    public short getDurability() {
        return durability;
    }
    /** 设置耐久度 */
    public void setDurability(short durability) {
        this.durability = durability;
    }
    /** 获取附魔表 */
    public Map<String, Integer> getEnchantments() {
        return enchantments;
    }
    /** 设置附魔表 */
    public void setEnchantments(Map<String, Integer> enchantments) {
        this.enchantments = enchantments;
    }
    /** 添加附魔 */
    public void addEnchantment(String name, int level) {
        this.enchantments.put(name, level);
    }
    /** 获取显示名称 */
    public String getDisplayName() {
        return displayName;
    }
    /** 设置显示名称 */
    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
    /** 获取Lore列表 */
    public List<String> getLore() {
        return lore;
    }
    /** 设置Lore列表 */
    public void setLore(List<String> lore) {
        this.lore = lore;
    }
    /** 获取皮革颜色 */
    public Integer getLeatherColor() {
        return leatherColor;
    }
    /** 设置皮革颜色 */
    public void setLeatherColor(Integer leatherColor) {
        this.leatherColor = leatherColor;
    }
}