package com.tex.sheepreplay.recorder;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.GameEvent;
import com.tex.sheepreplay.model.ReplaySession;
/** 方块变化数据包录制监听器 */
public class BlockChangePacketListener {
    private final SheepReplay plugin;
    /** 构造方法，初始化插件引用 */
    public BlockChangePacketListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 注册方块变化包监听 */
    public void register() {
        final SheepReplay sheepReplay = plugin;
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(sheepReplay, ListenerPriority.NORMAL, PacketType.Play.Server.BLOCK_CHANGE) {
            /** 处理方块变化包并生成事件 */
            @Override
            public void onPacketSending(PacketEvent event) {
                if (!sheepReplay.getRecordingManager().isRecording()) {
                    return;
                }
                try {
                    int x, y, z;
                    int blockId;
                    byte blockMeta;
                    if (event.getPacket().getBlockPositionModifier().size() > 0) {
                        com.comphenix.protocol.wrappers.BlockPosition pos = event.getPacket().getBlockPositionModifier().read(0);
                        x = pos.getX();
                        y = pos.getY();
                        z = pos.getZ();
                    } else {
                        x = event.getPacket().getIntegers().read(0);
                        y = event.getPacket().getIntegers().read(1);
                        z = event.getPacket().getIntegers().read(2);
                    }
                    if (event.getPacket().getIntegers().size() > 3) {
                        blockId = event.getPacket().getIntegers().read(3);
                        blockMeta = event.getPacket().getBytes().read(0);
                    } else {
                        return;
                    }
                    org.bukkit.block.Block worldBlock = event.getPlayer().getWorld().getBlockAt(x, y, z);
                    int oldBlockId = worldBlock.getTypeId();
                    byte oldBlockMeta = worldBlock.getData();
                    if (blockId == 0 && oldBlockId != 0) {
                        GameEvent breakEvent = GameEvent.blockBreak(
                                x, y, z,
                                oldBlockId, oldBlockMeta,
                                null, "[系统]",
                                System.currentTimeMillis()
                        );
                        addEventToAllSessions(breakEvent);
                    } else if (blockId != 0 && oldBlockId == 0) {
                        GameEvent placeEvent = GameEvent.blockPlace(
                                x, y, z,
                                blockId, blockMeta,
                                0, 0,
                                null, "[系统]",
                                System.currentTimeMillis()
                        );
                        addEventToAllSessions(placeEvent);
                    } else if (blockId != oldBlockId) {
                        GameEvent breakEvent = GameEvent.blockBreak(
                                x, y, z,
                                oldBlockId, oldBlockMeta,
                                null, "[系统]",
                                System.currentTimeMillis()
                        );
                        addEventToAllSessions(breakEvent);
                        GameEvent placeEvent = GameEvent.blockPlace(
                                x, y, z,
                                blockId, blockMeta,
                                0, 0,
                                null, "[系统]",
                                System.currentTimeMillis()
                        );
                        addEventToAllSessions(placeEvent);
                    } else if (blockMeta != oldBlockMeta) {
                        GameEvent stateEvent = GameEvent.blockStateChange(
                                x, y, z,
                                blockId, blockMeta,
                                oldBlockId, oldBlockMeta,
                                System.currentTimeMillis()
                        );
                        addEventToAllSessions(stateEvent);
                    }
                } catch (Exception e) {
                    sheepReplay.getLogger().warning("记录方块变化失败: " + e.getMessage());
                }
            }
            /** 向所有活跃会话添加事件 */
            private void addEventToAllSessions(GameEvent event) {
                java.util.List<ReplaySession> sessions = new java.util.ArrayList<>();
                sessions.addAll(sheepReplay.getRecordingManager().getActiveRecordings().values());
                for (org.bukkit.World world : sheepReplay.getServer().getWorlds()) {
                    ReplaySession worldSession = sheepReplay.getRecordingManager().getActiveSession(world.getName());
                    if (worldSession != null) {
                        sessions.add(worldSession);
                    }
                }
                for (ReplaySession session : sessions) {
                    if (!session.isRecording()) {
                        continue;
                    }
                    addEventToSession(session, event);
                }
            }
            /** 向指定会话添加事件 */
            private void addEventToSession(ReplaySession session, GameEvent event) {
                int totalTicks = session.getTotalTicks();
                int tickListSize = session.getTickDataList().size();
                int currentTick = totalTicks > 0 ? totalTicks - 1 : 0;
                if (currentTick >= 0 && currentTick < tickListSize) {
                    session.getTickDataList().get(currentTick).addEvent(event);
                }
            }
        });
    }
}