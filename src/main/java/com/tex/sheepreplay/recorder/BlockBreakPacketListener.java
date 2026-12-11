package com.tex.sheepreplay.recorder;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.GameEvent;
import com.tex.sheepreplay.model.ReplaySession;
/** 方块破坏动画数据包监听器 */
public class BlockBreakPacketListener {
    private final SheepReplay plugin;
    /** 构造方法，初始化插件引用 */
    public BlockBreakPacketListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 注册方块破坏动画包监听 */
    public void register() {
        final SheepReplay SheepReplay = plugin;
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(SheepReplay, ListenerPriority.NORMAL, PacketType.Play.Server.BLOCK_BREAK_ANIMATION) {
            /** 处理方块破坏动画包 */
            @Override
            public void onPacketSending(PacketEvent event) {
                if (!SheepReplay.getRecordingManager().isRecording()) {
                    return;
                }
                try {
                    int x, y, z, progress;
                    if (event.getPacket().getBlockPositionModifier().size() > 0) {
                        com.comphenix.protocol.wrappers.BlockPosition pos = event.getPacket().getBlockPositionModifier().read(0);
                        x = pos.getX();
                        y = pos.getY();
                        z = pos.getZ();
                        if (event.getPacket().getIntegers().size() >= 2) {
                            progress = event.getPacket().getIntegers().read(1);
                        } else {
                            progress = event.getPacket().getBytes().read(0);
                        }
                    } else {
                        x = event.getPacket().getIntegers().read(1);
                        y = event.getPacket().getIntegers().read(2);
                        z = event.getPacket().getIntegers().read(3);
                        if (event.getPacket().getBytes().size() > 0) {
                            progress = event.getPacket().getBytes().read(0);
                        } else {
                            progress = event.getPacket().getIntegers().read(4);
                        }
                    }
                    GameEvent gameEvent = GameEvent.blockBreakAnimation(
                            x, y, z, 0, 0, progress, System.currentTimeMillis()
                    );
                    for (ReplaySession session : getAllActiveSessions()) {
                        if (!session.isRecording()) {
                            continue;
                        }
                        int totalTicks = session.getTotalTicks();
                        int tickListSize = session.getTickDataList().size();
                        int currentTick = totalTicks > 0 ? totalTicks - 1 : 0;
                        if (currentTick >= 0 && currentTick < tickListSize) {
                            session.getTickDataList().get(currentTick).addEvent(gameEvent);
                        } else {
                            SheepReplay.getLogger().warning(String.format("[方块破坏记录] 无法添加事件！当前tick: %d 超出范围 [0, %d)",
                                    currentTick, tickListSize));
                        }
                    }
                } catch (Exception e) {
                    SheepReplay.getLogger().warning("记录方块破坏动画失败: " + e.getMessage());
                }
            }
            /** 获取所有活跃录制会话 */
            private java.util.List<ReplaySession> getAllActiveSessions() {
                java.util.List<ReplaySession> sessions = new java.util.ArrayList<>();
                sessions.addAll(SheepReplay.getRecordingManager().getActiveRecordings().values());
                for (org.bukkit.World world : SheepReplay.getServer().getWorlds()) {
                    ReplaySession worldSession = SheepReplay.getRecordingManager().getActiveSession(world.getName());
                    if (worldSession != null) {
                        sessions.add(worldSession);
                    }
                }
                return sessions;
            }
        });
    }
}