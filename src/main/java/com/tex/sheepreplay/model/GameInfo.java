package com.tex.sheepreplay.model;
/** 游戏信息数据 */
public class GameInfo {
    private final String code;
    private final String displayName;
    private final String englishName;
    private final String itemName;
    /** 构造游戏信息 */
    public GameInfo(String code, String displayName, String englishName, String itemName) {
        this.code = code;
        this.displayName = displayName;
        this.englishName = englishName;
        this.itemName = itemName;
    }
    /** 获取游戏代码 */
    public String getCode() {
        return code;
    }
    /** 获取显示名称 */
    public String getDisplayName() {
        return displayName;
    }
    /** 获取英文名称 */
    public String getEnglishName() {
        return englishName;
    }
    /** 获取物品名称 */
    public String getItemName() {
        return itemName;
    }
    /** 判断信息是否有效 */
    public boolean isValid() {
        return code != null && !code.isEmpty();
    }
}
