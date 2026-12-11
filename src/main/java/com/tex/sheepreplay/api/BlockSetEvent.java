package com.tex.sheepreplay.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class BlockSetEvent extends Event {

    private static final HandlerList handlers = new HandlerList();

    private final int x;
    private final int y;
    private final int z;
    private final int blockId;
    private final byte blockData;
    private final int oldBlockId;
    private final byte oldBlockData;
    private final Player player;

    public BlockSetEvent(int x, int y, int z, int blockId, byte blockData,
                         int oldBlockId, byte oldBlockData, Player player) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.blockId = blockId;
        this.blockData = blockData;
        this.oldBlockId = oldBlockId;
        this.oldBlockData = oldBlockData;
        this.player = player;
    }

    public BlockSetEvent(int x, int y, int z, int blockId, byte blockData) {
        this(x, y, z, blockId, blockData, 0, (byte) 0, null);
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getBlockId() {
        return blockId;
    }

    public byte getBlockData() {
        return blockData;
    }

    public int getOldBlockId() {
        return oldBlockId;
    }

    public byte getOldBlockData() {
        return oldBlockData;
    }

    public Player getPlayer() {
        return player;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}
