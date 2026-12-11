package com.tex.sheepreplay.recorder;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.tex.sheepreplay.SheepReplay;
import com.tex.sheepreplay.model.ParticleData;
import com.tex.sheepreplay.model.ReplaySession;

/** 粒子与实体状态数据包录制监听器 */
public class ParticlePacketListener {
    private final SheepReplay plugin;
    /** 构造方法，初始化插件引用 */
    public ParticlePacketListener(SheepReplay plugin) {
        this.plugin = plugin;
    }
    /** 注册粒子与实体状态包监听 */
    public void register() {
        final SheepReplay sheepReplay = plugin;
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(sheepReplay, ListenerPriority.NORMAL, PacketType.Play.Server.WORLD_PARTICLES) {
            /** 处理世界粒子数据包 */
            @Override
            public void onPacketSending(PacketEvent event) {
                if (!sheepReplay.getRecordingManager().isRecording()) {
                    return;
                }
                try {
                    String particleType;
                    try {
                        com.comphenix.protocol.wrappers.EnumWrappers.Particle ep = event.getPacket().getParticles().read(0);
                        particleType = ep.name();
                    } catch (Exception e1) {
                        try {
                            int particleId = event.getPacket().getIntegers().read(0);
                            String[] particleNames = {
                                "EXPLOSION_NORMAL", "EXPLOSION_LARGE", "EXPLOSION_HUGE",
                                "FIREWORKS_SPARK", "WATER_BUBBLE", "WATER_SPLASH",
                                "WATER_WAKE", "SUSPENDED", "SUSPENDED_DEPTH",
                                "CRIT", "MAGIC_CRIT", "SMOKE_NORMAL", "SMOKE_LARGE",
                                "SPELL", "INSTANT_SPELL", "MOB_SPELL", "MOB_SPELL_AMBIENT",
                                "WITCH_MAGIC", "DRAGON_BREATH", "END_ROD",
                                "DUST", "SWEEP_ATTACK", "FALLING_DUST",
                                "NOTE", "PORTAL", "ENCHANTMENT_TABLE", "FLAME",
                                "LAVA", "FOOTSTEP", "CLOUD", "REDSTONE",
                                "SNOWBALL", "SNOW_SHOVEL", "SLIME", "HEART",
                                "BARRIER", "ITEM_CRACK", "BLOCK_CRACK", "BLOCK_DUST",
                                "WATER_DROP", "ITEM_TAKE", "MOB_APPEARANCE",
                                "DRIPPING_WATER", "DRIPPING_LAVA", "ANGRY_VILLAGER",
                                "HAPPY_VILLAGER", "MYCELIUM", "DRAGON_EGG",
                                "VILLAGER_ANGRY", "VILLAGER_HAPPY", "PARTICLE_SHOOT",
                                "DROPLET", "TAKE", "MOBSPAWNER_FLAMES"
                            };
                            if (particleId >= 0 && particleId < particleNames.length) {
                                particleType = particleNames[particleId];
                            } else {
                                particleType = "PARTICLE_" + particleId;
                            }
                        } catch (Exception e2) {
                            particleType = "UNKNOWN";
                        }
                    }
                    java.util.List<Float> floats = event.getPacket().getFloat().getValues();
                    float x = floats.size() > 0 ? floats.get(0) : 0f;
                    float y = floats.size() > 1 ? floats.get(1) : 0f;
                    float z = floats.size() > 2 ? floats.get(2) : 0f;
                    float offsetX = floats.size() > 3 ? floats.get(3) : 0f;
                    float offsetY = floats.size() > 4 ? floats.get(4) : 0f;
                    float offsetZ = floats.size() > 5 ? floats.get(5) : 0f;
                    float speed = floats.size() > 6 ? floats.get(6) : 0f;
                    java.util.List<Integer> integers = event.getPacket().getIntegers().getValues();
                    int count = integers.size() > 0 ? integers.get(0) : 0;
                    String dataString = null;
                    try {
                        if (event.getPacket().getIntegerArrays().size() > 0) {
                            int[] data = event.getPacket().getIntegerArrays().read(0);
                            if (data != null && data.length > 0) {
                                StringBuilder sb = new StringBuilder();
                                for (int i = 0; i < data.length; i++) {
                                    if (i > 0) sb.append("_");
                                    sb.append(data[i]);
                                }
                                dataString = sb.toString();
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    ParticleData particleData = new ParticleData();
                    particleData.setParticleType(particleType);
                    particleData.setX(x);
                    particleData.setY(y);
                    particleData.setZ(z);
                    particleData.setOffsetX(offsetX);
                    particleData.setOffsetY(offsetY);
                    particleData.setOffsetZ(offsetZ);
                    particleData.setSpeed(speed);
                    particleData.setCount(count);
                    if (dataString != null) {
                        particleData.setDataString(dataString);
                    }
                    for (ReplaySession session : getAllActiveSessions(sheepReplay)) {
                        if (!session.isRecording()) {
                            continue;
                        }
                        int currentTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
                        if (currentTick >= 0 && currentTick < session.getTickDataList().size()) {
                            session.getTickDataList().get(currentTick).addParticle(particleData);
                        }
                    }
                } catch (Exception e) {
                    sheepReplay.getLogger().warning("录制粒子失败: " + e.getMessage());
                }
            }
        });
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(sheepReplay, ListenerPriority.NORMAL, PacketType.Play.Server.ENTITY_STATUS) {
            /** 处理实体状态粒子包 */
            @Override
            public void onPacketSending(PacketEvent event) {
                if (!sheepReplay.getRecordingManager().isRecording()) {
                    return;
                }
                try {
                    int entityId = event.getPacket().getIntegers().read(0);
                    int status = event.getPacket().getBytes().read(0) & 0xFF;
                    String particleType;
                    int count;
                    if (status == 4) {
                        particleType = "CRIT";
                        count = 10;
                    } else if (status == 5) {
                        particleType = "CRIT";
                        count = 8;
                    } else if (status == 2) {
                        particleType = "CRIT";
                        count = 5;
                    } else if (status == 1) {
                        particleType = "CRIT";
                        count = 3;
                    } else {
                        return;
                    }
                    org.bukkit.entity.Entity entity = null;
                    for (org.bukkit.World world : sheepReplay.getServer().getWorlds()) {
                        for (org.bukkit.entity.Entity e : world.getEntities()) {
                            if (e.getEntityId() == entityId) {
                                entity = e;
                                break;
                            }
                        }
                        if (entity != null) {
                            break;
                        }
                    }
                    if (entity == null) {
                        return;
                    }
                    org.bukkit.Location loc = entity.getLocation();
                    ParticleData particleData = new ParticleData();
                    particleData.setParticleType(particleType);
                    particleData.setX(loc.getX());
                    particleData.setY(loc.getY() + 1.0);
                    particleData.setZ(loc.getZ());
                    particleData.setOffsetX(0.3f);
                    particleData.setOffsetY(0.3f);
                    particleData.setOffsetZ(0.3f);
                    particleData.setSpeed(0.2f);
                    particleData.setCount(count);
                    for (ReplaySession session : getAllActiveSessions(sheepReplay)) {
                        if (!session.isRecording()) {
                            continue;
                        }
                        int currentTick = session.getTotalTicks() > 0 ? session.getTotalTicks() - 1 : 0;
                        if (currentTick >= 0 && currentTick < session.getTickDataList().size()) {
                            session.getTickDataList().get(currentTick).addParticle(particleData);
                        }
                    }
                } catch (Exception e) {
                    sheepReplay.getLogger().warning("记录实体状态粒子失败: " + e.getMessage());
                }
            }
        });
    }
    /** 获取所有活跃录制会话 */
    private java.util.List<ReplaySession> getAllActiveSessions(SheepReplay sheepReplay) {
        java.util.List<ReplaySession> sessions = new java.util.ArrayList<>();
        sessions.addAll(sheepReplay.getRecordingManager().getActiveRecordings().values());
        for (org.bukkit.World world : sheepReplay.getServer().getWorlds()) {
            ReplaySession worldSession = sheepReplay.getRecordingManager().getActiveSession(world.getName());
            if (worldSession != null) {
                sessions.add(worldSession);
            }
        }
        return sessions;
    }
}
