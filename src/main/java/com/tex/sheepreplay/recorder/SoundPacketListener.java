package com.tex.sheepreplay.recorder;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ReplaySession;
import com.tex.sheepreplay.model.SoundData;
public class SoundPacketListener {
    private final SheepReplay plugin;
    public SoundPacketListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    public void register() {
        final SheepReplay SheepReplay = plugin;
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(SheepReplay, ListenerPriority.NORMAL, PacketType.Play.Server.NAMED_SOUND_EFFECT) {
            @Override
            public void onPacketSending(PacketEvent event) {
                if (!SheepReplay.getRecordingManager().isRecording()) {
                    return;
                }
                ReplaySession activeSession = SheepReplay.getRecordingManager().getActiveSession();
                if (activeSession == null) {
                    return;
                }
                try {
                    String soundName = event.getPacket().getStrings().read(0);
                    int x = event.getPacket().getIntegers().read(0);
                    int y = event.getPacket().getIntegers().read(1);
                    int z = event.getPacket().getIntegers().read(2);
                    float volume = event.getPacket().getFloat().read(0);
                    float pitch = event.getPacket().getFloat().read(1);
                    double posX = x / 8.0;
                    double posY = y / 8.0;
                    double posZ = z / 8.0;
                    java.util.List<ReplaySession> sessions = new java.util.ArrayList<>();
                    sessions.addAll(SheepReplay.getRecordingManager().getActiveRecordings().values());
                    for (org.bukkit.World world : SheepReplay.getServer().getWorlds()) {
                        ReplaySession worldSession = SheepReplay.getRecordingManager().getActiveSession(world.getName());
                        if (worldSession != null) {
                            sessions.add(worldSession);
                        }
                    }
                    for (ReplaySession session : sessions) {
                        if (!session.isRecording()) {
                            continue;
                        }
                        SoundData soundData = new SoundData(soundName, posX, posY, posZ, volume, pitch);
                        int lastTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
                        if (lastTick >= 0 && lastTick < session.getTickDataList().size()) {
                            session.getTickDataList().get(lastTick).addSound(soundData);
                        }
                    }
                } catch (Exception e) {
                    SheepReplay.getLogger().fine("录制声音失败: " + e.getMessage());
                }
            }
        });
    }
}