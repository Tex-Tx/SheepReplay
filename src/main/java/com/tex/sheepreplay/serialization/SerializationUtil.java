package com.tex.sheepreplay.serialization;
import com.tex.sheepreplay.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.CRC32;
/** 回放数据序列化与反序列化工具类 */
public class SerializationUtil {
    private static final byte[] MAGIC_NUMBER = {'H', 'Y', 'T', 'R'};
    private static final int FILE_VERSION = 25;
    /** 序列化会话到文件 */
    public static void serialize(ReplaySession session, String filePath) throws IOException {
        FileOutputStream fos = new FileOutputStream(filePath);
        BufferedOutputStream bos = new BufferedOutputStream(fos);
        serializeDirectToStream(session, bos);
        bos.close();
    }
    /** 流式序列化会话到输出流 */
    public static void serializeDirectToStream(ReplaySession session, OutputStream outputStream) throws IOException {
        GZIPOutputStream gzos = new GZIPOutputStream(outputStream);
        CRC32OutputStream crcOut = new CRC32OutputStream(gzos);
        DataOutputStream dos = new DataOutputStream(crcOut);
        int ticksSaved = 0;
        try {
            writeHeader(dos);
            writeMetadata(session.getMetadata(), dos);
            writeWorldSnapshot(session.getWorldSnapshot(), dos);
            List<TickData> tickDataList = session.getTickDataList();
            dos.writeInt(tickDataList.size());
            for (int i = 0; i < tickDataList.size(); i++) {
                try {
                    writeTickData(tickDataList.get(i), dos);
                    ticksSaved++;
                } catch (OutOfMemoryError e) {
                    System.err.println("[SheepReplay] Memory error during serialization at tick " + i + "/" + tickDataList.size());
                    System.err.println("[SheepReplay] Partial save will be created");
                    break;
                }
            }
            writeParticipants(session.getParticipantNames(), dos);
            // v24：额外世界快照位于参与者之后，与读取端顺序一致
            writeExtraWorldSnapshots(session, dos);
            dos.flush();
            long checksum = crcOut.getCRC32Value();
            byte[] checksumBytes = new byte[8];
            for (int i = 7; i >= 0; i--) {
                checksumBytes[i] = (byte) (checksum & 0xFF);
                checksum >>>= 8;
            }
            gzos.write(checksumBytes);
            gzos.finish();
            if (ticksSaved < tickDataList.size()) {
                System.err.println("[SheepReplay] Partial save completed: " + ticksSaved + "/" + tickDataList.size() + " ticks saved");
            }
        } finally {
            dos.close();
        }
    }
    /** 写入单条tick数据 */
    private static void writeTickData(TickData tickData, DataOutputStream dos) throws IOException {
        dos.writeInt(tickData.getTick());
        dos.writeLong(tickData.getTimestamp());
        // v24：tick末尾追加录制世界名(多世界连续录制)
        writeString(dos, tickData.getWorldName());
        List<PlayerSnapshot> snapshots = tickData.getPlayerSnapshots();
        dos.writeInt(snapshots.size());
        for (PlayerSnapshot snapshot : snapshots) {
            writePlayerSnapshot(snapshot, dos);
        }
        List<GameEvent> events = tickData.getEvents();
        dos.writeInt(events.size());
        for (GameEvent event : events) {
            writeGameEvent(event, dos);
        }
        List<ProjectileData> projectiles = tickData.getProjectiles();
        dos.writeInt(projectiles.size());
        for (ProjectileData proj : projectiles) {
            writeProjectileData(proj, dos);
        }
        List<ParticleData> particles = tickData.getParticles();
        dos.writeInt(particles.size());
        for (ParticleData part : particles) {
            writeParticleData(part, dos);
        }
        List<SoundData> sounds = tickData.getSounds();
        dos.writeInt(sounds.size());
        for (SoundData sound : sounds) {
            writeSoundData(sound, dos);
        }
        List<EntityData> entities = tickData.getEntities();
        dos.writeInt(entities.size());
        for (EntityData entity : entities) {
            writeEntityData(entity, dos);
        }
        List<ScoreboardData> scoreboardData = tickData.getScoreboardDataList();
        dos.writeInt(scoreboardData.size());
        for (ScoreboardData scoreboard : scoreboardData) {
            writeScoreboardData(scoreboard, dos);
        }
        List<AttackDistanceData> attackDistances = tickData.getAttackDistances();
        dos.writeInt(attackDistances.size());
        for (AttackDistanceData attack : attackDistances) {
            writeAttackDistanceData(attack, dos);
        }
    }
    /** 序列化会话到指定流 */
    public static void serializeToStream(ReplaySession session, OutputStream outputStream) throws IOException {
        serializeDirectToStream(session, outputStream);
    }
    /** 带CRC32校验的过滤输出流 */
    private static class CRC32OutputStream extends FilterOutputStream {
        private CRC32 crc32 = new CRC32();
        /** 构造方法，包装底层输出流 */
        public CRC32OutputStream(OutputStream out) {
            super(out);
        }
        /** 写入单字节并更新校验 */
        @Override
        public void write(int b) throws IOException {
            crc32.update(b);
            out.write(b);
        }
        /** 写入字节数组并更新校验 */
        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            crc32.update(b, off, len);
            out.write(b, off, len);
        }
        /** 获取CRC32校验值 */
        public long getCRC32Value() {
            return crc32.getValue();
        }
    }
    /** 序列化会话到字节数组流 */
    public static void serializeToByteArray(ReplaySession session, ByteArrayOutputStream outputStream) throws IOException {
        serializeToStream(session, outputStream);
    }
    /** 从文件反序列化会话 */
    public static ReplaySession deserialize(String filePath) throws IOException {
        FileInputStream fis = new FileInputStream(filePath);
        BufferedInputStream bis = new BufferedInputStream(fis);
        ReplaySession session = deserializeFromStream(bis);
        bis.close();
        return session;
    }
    /** 从文件读取回放元数据 */
    public static ReplayMetadata deserializeMetadata(String filePath) throws IOException {
        FileInputStream fis = new FileInputStream(filePath);
        BufferedInputStream bis = new BufferedInputStream(fis);
        try {
            GZIPInputStream gzis = new GZIPInputStream(bis);
            DataInputStream dis = new DataInputStream(gzis);
            int version = readHeader(dis);
            ReplayMetadata metadata = readMetadata(dis, version);
            dis.close();
            return metadata;
        } finally {
            bis.close();
        }
    }
    /** 写入tick分块到文件（独立gzip成员，内容仅为tick原始字节，最终保存时可直接拼接） */
    public static void writeTickBlock(List<TickData> ticks, File file) throws IOException {
        try (GZIPOutputStream gzos = new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(file)));
             DataOutputStream dos = new DataOutputStream(gzos)) {
            for (TickData tick : ticks) {
                writeTickData(tick, dos);
            }
        }
    }
    /** 由录制期落盘的分块文件拼装最终回放文件（边录边写的快速保存路径）。
     *  文件结构为多段连续gzip成员（读取端GZIPInputStream自动拼接）：
     *  头部段{magic+版本+元数据+主世界快照+tick总数} + 各tick分块(直接字节拷贝,零解压) + 尾部段{参与者+额外世界快照+整体CRC校验} */
    public static void serializeAssembled(ReplaySession session, File blockDir, int blockCount, String targetPath) throws IOException {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        File tmpFile = new File(targetPath + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmpFile);
             BufferedOutputStream bos = new BufferedOutputStream(fos, 256 * 1024)) {
            // 头部段
            GZIPOutputStream gzHead = new GZIPOutputStream(bos);
            DataOutputStream dosHead = new DataOutputStream(crcWrap(gzHead, crc));
            writeHeader(dosHead);
            writeMetadata(session.getMetadata(), dosHead);
            writeWorldSnapshot(session.getWorldSnapshot(), dosHead);
            dosHead.writeInt(session.getTickDataList().size());
            dosHead.flush();
            gzHead.finish();
            // tick分块段：压缩字节直接拷贝；同时解压一遍仅用于计算整体CRC（与读取端校验一致）
            byte[] buffer = new byte[64 * 1024];
            for (int i = 0; i < blockCount; i++) {
                File part = new File(blockDir, session.getName() + ".part." + i);
                if (!part.exists()) {
                    throw new IOException("缺少录制分块: " + part.getName());
                }
                try (InputStream in = new BufferedInputStream(new FileInputStream(part))) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        bos.write(buffer, 0, n);
                    }
                }
                try (GZIPInputStream gin = new GZIPInputStream(new BufferedInputStream(new FileInputStream(part)))) {
                    int n;
                    while ((n = gin.read(buffer)) != -1) {
                        crc.update(buffer, 0, n);
                    }
                }
            }
            // 尾部段
            GZIPOutputStream gzTail = new GZIPOutputStream(bos);
            DataOutputStream dosTail = new DataOutputStream(crcWrap(gzTail, crc));
            writeParticipants(session.getParticipantNames(), dosTail);
            writeExtraWorldSnapshots(session, dosTail);
            dosTail.flush();
            long checksum = crc.getValue();
            byte[] checksumBytes = new byte[8];
            for (int i = 7; i >= 0; i--) {
                checksumBytes[i] = (byte) (checksum & 0xFF);
                checksum >>>= 8;
            }
            gzTail.write(checksumBytes);
            gzTail.finish();
            bos.flush();
        } catch (IOException e) {
            tmpFile.delete();
            throw e;
        }
        File target = new File(targetPath);
        if (target.exists() && !target.delete()) {
            tmpFile.delete();
            throw new IOException("无法替换旧回放文件: " + target.getName());
        }
        if (!tmpFile.renameTo(target)) {
            tmpFile.delete();
            throw new IOException("回放文件重命名失败: " + target.getName());
        }
    }
    /** 输出流包装：数据写入底层gzip成员的同时更新整体CRC */
    private static OutputStream crcWrap(OutputStream out, java.util.zip.CRC32 crc) {
        return new FilterOutputStream(out) {
            @Override
            public void write(int b) throws IOException {
                crc.update(b);
                out.write(b);
            }
            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                crc.update(b, off, len);
                out.write(b, off, len);
            }
        };
    }
    /** 从输入流反序列化会话 */
    public static ReplaySession deserializeFromStream(InputStream inputStream) throws IOException {
        GZIPInputStream gzis = new GZIPInputStream(inputStream);
        DataInputStream dis = new DataInputStream(gzis);
        try {
            ByteArrayOutputStream dataStream = new ByteArrayOutputStream(64 * 1024); 
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = dis.read(buffer)) != -1) {
                dataStream.write(buffer, 0, bytesRead);
            }
            byte[] allData = dataStream.toByteArray();
            if (allData.length < 8) {
                throw new IOException("File too short");
            }
            long storedChecksum = bytesToLong(allData, allData.length - 8);
            byte[] dataWithoutChecksum = new byte[allData.length - 8];
            System.arraycopy(allData, 0, dataWithoutChecksum, 0, dataWithoutChecksum.length);
            CRC32 crc32 = new CRC32();
            crc32.update(dataWithoutChecksum);
            long calculatedChecksum = crc32.getValue();
            if (storedChecksum != calculatedChecksum) {
                throw new IOException("Checksum mismatch: stored=" + storedChecksum + ", calculated=" + calculatedChecksum);
            }
            DataInputStream dataDis = new DataInputStream(new ByteArrayInputStream(dataWithoutChecksum));
            int version = readHeader(dataDis);
            ReplayMetadata metadata = readMetadata(dataDis, version);
            WorldSnapshot worldSnapshot = readWorldSnapshot(dataDis, version);
            List<TickData> tickDataList = readTickDataList(dataDis, version);
            Map<UUID, String> participants = readParticipants(dataDis);
            ReplaySession session = new ReplaySession(metadata.getName(), metadata.getCreatorId());
            session.setMetadata(metadata);
            session.setWorldSnapshot(worldSnapshot);
            // v24：读取多世界额外快照(经典决斗跨竞技场连续录制)
            if (version >= 24) {
                int extraCount = dataDis.readInt();
                for (int i = 0; i < extraCount; i++) {
                    String worldName = readString(dataDis);
                    WorldSnapshot snap = readWorldSnapshot(dataDis, version);
                    if (worldName != null && snap != null) {
                        session.addWorldSnapshot(worldName, snap);
                    }
                }
            }
            session.setTickDataList(tickDataList);
            session.setParticipantNames(participants);
            if (metadata.getParticipantIds() == null || metadata.getParticipantIds().isEmpty()) {
                if (participants != null && !participants.isEmpty()) {
                    metadata.setParticipantIds(new java.util.HashSet<>(participants.keySet()));
                }
            }
            session.setStartTime(metadata.getStartTime());
            session.setEndTime(metadata.getEndTime());
            session.setTotalTicks(metadata.getTickCount());
            return session;
        } finally {
            dis.close();
        }
    }
    /** 从字节数组流反序列化会话 */
    public static ReplaySession deserializeFromByteArray(ByteArrayInputStream inputStream) throws IOException {
        return deserializeFromStream(inputStream);
    }
    /** 字节数组转长整型 */
    private static long bytesToLong(byte[] bytes, int offset) {
        long result = 0;
        for (int i = 0; i < 8; i++) {
            result = (result << 8) | (bytes[offset + i] & 0xFF);
        }
        return result;
    }
    /** 写入文件头魔数与版本 */
    private static void writeHeader(DataOutputStream dos) throws IOException {
        dos.write(MAGIC_NUMBER);
        dos.writeInt(FILE_VERSION);
    }
    /** 读取并校验文件头 */
    private static int readHeader(DataInputStream dis) throws IOException {
        byte[] magic = new byte[MAGIC_NUMBER.length];
        dis.readFully(magic);
        for (int i = 0; i < MAGIC_NUMBER.length; i++) {
            if (magic[i] != MAGIC_NUMBER[i]) {
                throw new IOException("Invalid magic number");
            }
        }
        int version = dis.readInt();
        if (version > FILE_VERSION) {
            throw new IOException("Unsupported file version: " + version + " (plugin is too old)");
        }
        return version;
    }
    /** 写入回放元数据 */
    private static void writeMetadata(ReplayMetadata metadata, DataOutputStream dos) throws IOException {
        writeString(dos, metadata.getName());
        writeUUID(dos, metadata.getCreatorId());
        writeString(dos, metadata.getCreatorName());
        dos.writeLong(metadata.getStartTime());
        dos.writeLong(metadata.getEndTime());
        writeString(dos, metadata.getWorldName());
        dos.writeInt(metadata.getVersion());
        dos.writeInt(metadata.getParticipantCount());
        java.util.Set<UUID> participantIds = metadata.getParticipantIds();
        if (participantIds != null && !participantIds.isEmpty()) {
            dos.writeInt(participantIds.size());
            for (UUID id : participantIds) {
                writeUUID(dos, id);
            }
        } else {
            dos.writeInt(0);
        }
        writeString(dos, metadata.getGameMode());
        writeString(dos, metadata.getServerVersion());
        writeString(dos, metadata.getMapName());
        dos.writeInt(metadata.getTickCount());
        dos.writeFloat(metadata.getAverageTPS());
        writeString(dos, metadata.getDisplayName());
        if (FILE_VERSION >= 14) {
            writeString(dos, metadata.getModeName());
            if (FILE_VERSION >= 19) {
                writeString(dos, metadata.getKitName());
                writeString(dos, metadata.getBotName());
                writeString(dos, metadata.getBotDifficulty());
            }
            dos.writeBoolean(metadata.isNormalEnd());
        }
        writeEditSegments(dos, metadata.getEditSegments());
        if (FILE_VERSION >= 22) {
            // v22：末尾追加胜者名（你画我猜等多人玩法在 GUI lore 展示，竞技场可空）
            writeString(dos, metadata.getWinnerName());
        }
        if (FILE_VERSION >= 25) {
            // v25：末尾追加对阵信息（"胜者 vs 败者"，仅用于回放列表 lore 展示谁打谁）
            writeString(dos, metadata.getVersusName());
        }
    }
    /** 读取回放元数据 */
    private static ReplayMetadata readMetadata(DataInputStream dis, int fileVersion) throws IOException {
        ReplayMetadata metadata = new ReplayMetadata();
        metadata.setName(readString(dis));
        metadata.setCreatorId(readUUID(dis));
        metadata.setCreatorName(readString(dis));
        metadata.setStartTime(dis.readLong());
        metadata.setEndTime(dis.readLong());
        metadata.setWorldName(readString(dis));
        metadata.setVersion(dis.readInt());
        metadata.setParticipantCount(dis.readInt());
        if (fileVersion >= 8) {
            int participantIdCount = dis.readInt();
            if (participantIdCount > 0) {
                java.util.Set<UUID> participantIds = new java.util.HashSet<>();
                for (int i = 0; i < participantIdCount; i++) {
                    participantIds.add(readUUID(dis));
                }
                metadata.setParticipantIds(participantIds);
            }
        }
        metadata.setGameMode(readString(dis));
        metadata.setServerVersion(readString(dis));
        metadata.setMapName(readString(dis));
        metadata.setTickCount(dis.readInt());
        metadata.setAverageTPS(dis.readFloat());
        metadata.setDisplayName(readString(dis));
        if (fileVersion >= 14) {
            metadata.setModeName(readString(dis));
            if (fileVersion >= 19) {
                metadata.setKitName(readString(dis));
                metadata.setBotName(readString(dis));
                metadata.setBotDifficulty(readString(dis));
            }
            metadata.setNormalEnd(dis.readBoolean());
        }
        if (fileVersion >= 18) {
            metadata.setEditSegments(readEditSegments(dis));
        }
        if (fileVersion >= 22) {
            // v22：末尾对应读取胜者名
            metadata.setWinnerName(readString(dis));
        }
        if (fileVersion >= 25) {
            // v25：末尾对应读取对阵信息
            metadata.setVersusName(readString(dis));
        }
        return metadata;
    }
    /** 写入编辑片段列表 */
    private static void writeEditSegments(DataOutputStream dos, java.util.List<EditSegment> segments) throws IOException {
        if (segments == null || segments.isEmpty()) {
            dos.writeInt(0);
            return;
        }
        dos.writeInt(segments.size());
        for (EditSegment seg : segments) {
            dos.writeInt(seg.getStartTick());
            dos.writeInt(seg.getEndTick());
            dos.writeDouble(seg.getSpeed());
            dos.writeInt(seg.getLabel());
        }
    }
    /** 读取编辑片段列表 */
    private static java.util.List<EditSegment> readEditSegments(DataInputStream dis) throws IOException {
        int count = dis.readInt();
        if (count <= 0) {
            return null;
        }
        java.util.List<EditSegment> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            EditSegment seg = new EditSegment();
            seg.setStartTick(dis.readInt());
            seg.setEndTick(dis.readInt());
            seg.setSpeed(dis.readDouble());
            seg.setLabel(dis.readInt());
            list.add(seg);
        }
        return list;
    }
    /** 写入世界快照数据 */
    private static void writeWorldSnapshot(WorldSnapshot snapshot, DataOutputStream dos) throws IOException {
        writeString(dos, snapshot.getWorldPath());
        dos.writeInt(snapshot.getMinX());
        dos.writeInt(snapshot.getMinZ());
        dos.writeInt(snapshot.getMaxX());
        dos.writeInt(snapshot.getMaxZ());
        dos.writeInt(snapshot.getHeight());
        Map<Long, List<BlockData>> chunkData = snapshot.getChunkData();
        dos.writeInt(chunkData.size());
        for (Map.Entry<Long, List<BlockData>> entry : chunkData.entrySet()) {
            dos.writeLong(entry.getKey());
            List<BlockData> blocks = entry.getValue();
            dos.writeInt(blocks.size());
            for (BlockData block : blocks) {
                dos.writeInt(block.getX());
                dos.writeInt(block.getY());
                dos.writeInt(block.getZ());
                dos.writeInt(block.getBlockId());
                dos.writeInt(block.getMetadata());
            }
        }
        // v24：快照末尾追加录制世界名(多世界连续录制时用于按世界索引)
        writeString(dos, snapshot.getWorldName());
    }
    /** 写入多世界额外快照(v24)：主快照之外按世界名索引的快照表 */
    private static void writeExtraWorldSnapshots(ReplaySession session, DataOutputStream dos) throws IOException {
        Map<String, WorldSnapshot> extra = new HashMap<>();
        WorldSnapshot mainSnap = session.getWorldSnapshot();
        for (Map.Entry<String, WorldSnapshot> e : session.getWorldSnapshots().entrySet()) {
            if (e.getValue() != mainSnap && e.getValue() != null) {
                extra.put(e.getKey(), e.getValue());
            }
        }
        dos.writeInt(extra.size());
        for (Map.Entry<String, WorldSnapshot> e : extra.entrySet()) {
            writeString(dos, e.getKey());
            writeWorldSnapshot(e.getValue(), dos);
        }
    }
    /** 读取世界快照数据 */
    private static WorldSnapshot readWorldSnapshot(DataInputStream dis) throws IOException {
        WorldSnapshot snapshot = new WorldSnapshot();
        snapshot.setWorldPath(readString(dis));
        snapshot.setMinX(dis.readInt());
        snapshot.setMinZ(dis.readInt());
        snapshot.setMaxX(dis.readInt());
        snapshot.setMaxZ(dis.readInt());
        snapshot.setHeight(dis.readInt());
        int chunkCount = dis.readInt();
        Map<Long, List<BlockData>> chunkData = new HashMap<>();
        for (int i = 0; i < chunkCount; i++) {
            long chunkKey = dis.readLong();
            int blockCount = dis.readInt();
            List<BlockData> blocks = new ArrayList<>(blockCount);
            for (int j = 0; j < blockCount; j++) {
                BlockData block = new BlockData();
                block.setX(dis.readInt());
                block.setY(dis.readInt());
                block.setZ(dis.readInt());
                block.setBlockId(dis.readInt());
                block.setMetadata(dis.readInt());
                blocks.add(block);
            }
            chunkData.put(chunkKey, blocks);
        }
        snapshot.setChunkData(chunkData);
        return snapshot;
    }
    /** 读取世界快照数据(带版本：v24 末尾含录制世界名) */
    private static WorldSnapshot readWorldSnapshot(DataInputStream dis, int fileVersion) throws IOException {
        WorldSnapshot snapshot = readWorldSnapshot(dis);
        if (fileVersion >= 24) {
            snapshot.setWorldName(readString(dis));
        }
        return snapshot;
    }
    /** 读取tick数据列表 */
    private static List<TickData> readTickDataList(DataInputStream dis, int version) throws IOException {
        int count = dis.readInt();
        List<TickData> tickDataList = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tickDataList.add(readTickData(dis, version));
        }
        return tickDataList;
    }
    /** 读取单条tick数据 */
    private static TickData readTickData(DataInputStream dis, int version) throws IOException {
        TickData tickData = new TickData();
        tickData.setTick(dis.readInt());
        tickData.setTimestamp(dis.readLong());
        if (version >= 24) {
            tickData.setWorldName(readString(dis));
        }
        int snapshotCount = dis.readInt();
        List<PlayerSnapshot> snapshots = new ArrayList<>(snapshotCount);
        for (int j = 0; j < snapshotCount; j++) {
            snapshots.add(readPlayerSnapshot(dis, version));
        }
        tickData.setPlayerSnapshots(snapshots);
        int eventCount = dis.readInt();
        List<GameEvent> events = new ArrayList<>(eventCount);
        for (int j = 0; j < eventCount; j++) {
            events.add(readGameEvent(dis, version));
        }
        tickData.setEvents(events);
        int projectileCount = dis.readInt();
        List<ProjectileData> projectiles = new ArrayList<>(projectileCount);
        for (int j = 0; j < projectileCount; j++) {
            projectiles.add(readProjectileData(dis, version));
        }
        tickData.setProjectiles(projectiles);
        int particleCount = dis.readInt();
        List<ParticleData> particles = new ArrayList<>(particleCount);
        for (int j = 0; j < particleCount; j++) {
            particles.add(readParticleData(dis, version));
        }
        tickData.setParticles(particles);
        int soundCount = dis.readInt();
        List<SoundData> sounds = new ArrayList<>(soundCount);
        for (int j = 0; j < soundCount; j++) {
            sounds.add(readSoundData(dis));
        }
        tickData.setSounds(sounds);
        int entityCount = dis.readInt();
        List<EntityData> entities = new ArrayList<>(entityCount);
        for (int j = 0; j < entityCount; j++) {
            entities.add(readEntityData(dis, version));
        }
        tickData.setEntities(entities);
        int scoreboardCount = dis.readInt();
        List<ScoreboardData> scoreboardDataList = new ArrayList<>(scoreboardCount);
        for (int j = 0; j < scoreboardCount; j++) {
            scoreboardDataList.add(readScoreboardData(dis));
        }
        tickData.setScoreboardDataList(scoreboardDataList);
        if (version >= 10) {
            int attackCount = dis.readInt();
            List<AttackDistanceData> attackDistances = new ArrayList<>(attackCount);
            for (int j = 0; j < attackCount; j++) {
                attackDistances.add(readAttackDistanceData(dis));
            }
            tickData.setAttackDistances(attackDistances);
        }
        return tickData;
    }
    /** 写入玩家快照数据 */
    private static void writePlayerSnapshot(PlayerSnapshot snapshot, DataOutputStream dos) throws IOException {
        writeUUID(dos, snapshot.getPlayerId());
        writeString(dos, snapshot.getPlayerName());
        dos.writeDouble(snapshot.getX());
        dos.writeDouble(snapshot.getY());
        dos.writeDouble(snapshot.getZ());
        dos.writeFloat(snapshot.getYaw());
        dos.writeFloat(snapshot.getPitch());
        dos.writeFloat(snapshot.getHeadYaw());
        dos.writeInt(snapshot.getHealth());
        dos.writeInt(snapshot.getMaxHealth());
        dos.writeInt(snapshot.getHunger());
        dos.writeFloat(snapshot.getSaturation());
        dos.writeFloat(snapshot.getExhaustion());
        dos.writeInt(snapshot.getArmorPoints());
        dos.writeInt(snapshot.getExperienceLevel());
        dos.writeFloat(snapshot.getExperienceProgress());
        dos.writeInt(snapshot.getHeldItemSlot());
        int[] armor = snapshot.getArmor();
        int[] armorMetadata = snapshot.getArmorMetadata();
        for (int i = 0; i < 4; i++) {
            dos.writeInt(armor[i]);
            dos.writeInt(armorMetadata[i]);
        }
        dos.writeInt(snapshot.getHeldItemId());
        dos.writeInt(snapshot.getHeldItemMetadata());
        dos.writeInt(snapshot.getHeldItemAmount());
        dos.writeBoolean(snapshot.isOnGround());
        dos.writeBoolean(snapshot.isSprinting());
        dos.writeBoolean(snapshot.isSneaking());
        dos.writeBoolean(snapshot.isFlying());
        dos.writeBoolean(snapshot.isUsingItem());
        dos.writeInt(snapshot.getArrowCount());
        writeString(dos, snapshot.getSkinTexture());
        writeString(dos, snapshot.getSkinSignature());
        java.util.List<PotionEffectData> effects = snapshot.getPotionEffects();
        dos.writeInt(effects.size());
        for (PotionEffectData effect : effects) {
            dos.writeInt(effect.getEffectId());
            dos.writeInt(effect.getAmplifier());
            dos.writeInt(effect.getDuration());
            dos.writeBoolean(effect.isAmbient());
            dos.writeBoolean(effect.hasParticles());
        }
        dos.writeBoolean(snapshot.isSpectator());
        dos.writeBoolean(snapshot.isSwinging());
        dos.writeBoolean(snapshot.isDamaged());
        UUID vehicleId = snapshot.getVehicleId();
        dos.writeBoolean(vehicleId != null);
        if (vehicleId != null) {
            writeUUID(dos, vehicleId);
            writeString(dos, snapshot.getVehicleType());
            dos.writeInt(snapshot.getVehicleEntityId());
            dos.writeDouble(snapshot.getVehicleX());
            dos.writeDouble(snapshot.getVehicleY());
            dos.writeDouble(snapshot.getVehicleZ());
            dos.writeFloat(snapshot.getVehicleYaw());
            dos.writeFloat(snapshot.getVehiclePitch());
        }
        java.util.List<InventoryItemData> inventory = snapshot.getInventory();
        dos.writeInt(inventory != null ? inventory.size() : 0);
        if (inventory != null) {
            for (InventoryItemData item : inventory) {
                writeInventoryItemData(item, dos);
            }
        }
        java.util.Map<String, String[]> props = snapshot.getProfileProperties();
        dos.writeInt(props != null ? props.size() : 0);
        if (props != null) {
            for (Map.Entry<String, String[]> entry : props.entrySet()) {
                writeString(dos, entry.getKey());
                String[] data = entry.getValue();
                writeString(dos, data != null && data.length > 0 ? data[0] : null);
                writeString(dos, data != null && data.length > 1 ? data[1] : null);
            }
        }
        // 放于末尾，便于旧版本文件向后兼容跳过
        dos.writeBoolean(snapshot.isOnFire());
        // v24：玩家快照末尾追加所在录制世界名(多世界连续录制)
        writeString(dos, snapshot.getWorldName());
    }
    /** 读取玩家快照数据 */
    private static PlayerSnapshot readPlayerSnapshot(DataInputStream dis, int version) throws IOException {
        PlayerSnapshot snapshot = new PlayerSnapshot();
        snapshot.setPlayerId(readUUID(dis));
        snapshot.setPlayerName(readString(dis));
        snapshot.setX(dis.readDouble());
        snapshot.setY(dis.readDouble());
        snapshot.setZ(dis.readDouble());
        snapshot.setYaw(dis.readFloat());
        snapshot.setPitch(dis.readFloat());
        snapshot.setHeadYaw(dis.readFloat());
        snapshot.setHealth(dis.readInt());
        snapshot.setMaxHealth(dis.readInt());
        snapshot.setHunger(dis.readInt());
        snapshot.setSaturation(dis.readFloat());
        snapshot.setExhaustion(dis.readFloat());
        snapshot.setArmorPoints(dis.readInt());
        snapshot.setExperienceLevel(dis.readInt());
        snapshot.setExperienceProgress(dis.readFloat());
        snapshot.setHeldItemSlot(dis.readInt());
        int[] armor = new int[4];
        int[] armorMetadata = new int[4];
        for (int i = 0; i < 4; i++) {
            armor[i] = dis.readInt();
            armorMetadata[i] = dis.readInt();
        }
        snapshot.setArmor(armor);
        snapshot.setArmorMetadata(armorMetadata);
        snapshot.setHeldItemId(dis.readInt());
        snapshot.setHeldItemMetadata(dis.readInt());
        snapshot.setHeldItemAmount(dis.readInt());
        snapshot.setOnGround(dis.readBoolean());
        snapshot.setSprinting(dis.readBoolean());
        snapshot.setSneaking(dis.readBoolean());
        snapshot.setFlying(dis.readBoolean());
        snapshot.setUsingItem(dis.readBoolean());
        snapshot.setArrowCount(dis.readInt());
        snapshot.setSkinTexture(readString(dis));
        snapshot.setSkinSignature(readString(dis));
        int effectsSize = dis.readInt();
        java.util.List<PotionEffectData> effects = new java.util.ArrayList<>();
        for (int i = 0; i < effectsSize; i++) {
            PotionEffectData effect = new PotionEffectData();
            effect.setEffectId(dis.readInt());
            effect.setAmplifier(dis.readInt());
            effect.setDuration(dis.readInt());
            effect.setAmbient(dis.readBoolean());
            effect.setParticles(dis.readBoolean());
            effects.add(effect);
        }
        snapshot.setPotionEffects(effects);
        if (version >= 12) {
            snapshot.setSpectator(dis.readBoolean());
            snapshot.setSwinging(dis.readBoolean());
            snapshot.setDamaged(dis.readBoolean());
            boolean hasVehicle = dis.readBoolean();
            if (hasVehicle) {
                snapshot.setVehicleId(readUUID(dis));
                snapshot.setVehicleType(readString(dis));
                snapshot.setVehicleEntityId(dis.readInt());
                snapshot.setVehicleX(dis.readDouble());
                snapshot.setVehicleY(dis.readDouble());
                snapshot.setVehicleZ(dis.readDouble());
                snapshot.setVehicleYaw(dis.readFloat());
                snapshot.setVehiclePitch(dis.readFloat());
            }
            int inventorySize = dis.readInt();
            java.util.List<InventoryItemData> inventory = new java.util.ArrayList<>(inventorySize);
            for (int i = 0; i < inventorySize; i++) {
                InventoryItemData item = readInventoryItemData(dis);
                inventory.add(item);
            }
            snapshot.setInventory(inventory);
            int propsCount = dis.readInt();
            java.util.Map<String, String[]> props = new java.util.HashMap<>(propsCount);
            for (int i = 0; i < propsCount; i++) {
                String key = readString(dis);
                String value = readString(dis);
                String signature = readString(dis);
                if (key != null && value != null) {
                    props.put(key, new String[]{value, signature});
                }
            }
            snapshot.setProfileProperties(props);
        }
        if (version >= 20) {
            snapshot.setOnFire(dis.readBoolean());
        }
        if (version >= 24) {
            snapshot.setWorldName(readString(dis));
        }
        return snapshot;
    }
    /** 写入物品栏物品数据 */
    private static void writeInventoryItemData(InventoryItemData item, DataOutputStream dos) throws IOException {
        if (item == null) {
            dos.writeBoolean(false); 
            return;
        }
        dos.writeBoolean(true); 
        dos.writeInt(item.getTypeId());
        dos.writeInt(item.getData());
        dos.writeInt(item.getAmount());
        dos.writeShort(item.getDurability());
        Map<String, Integer> enchants = item.getEnchantments();
        dos.writeInt(enchants != null ? enchants.size() : 0);
        if (enchants != null) {
            for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
                writeString(dos, entry.getKey());
                dos.writeInt(entry.getValue());
            }
        }
        writeString(dos, item.getDisplayName());
        List<String> lore = item.getLore();
        dos.writeInt(lore != null ? lore.size() : 0);
        if (lore != null) {
            for (String s : lore) {
                writeString(dos, s);
            }
        }
        Integer color = item.getLeatherColor();
        dos.writeBoolean(color != null);
        if (color != null) {
            dos.writeInt(color);
        }
    }
    /** 读取物品栏物品数据 */
    private static InventoryItemData readInventoryItemData(DataInputStream dis) throws IOException {
        boolean hasItem = dis.readBoolean();
        if (!hasItem) {
            return null;
        }
        InventoryItemData item = new InventoryItemData();
        item.setTypeId(dis.readInt());
        item.setData(dis.readInt());
        item.setAmount(dis.readInt());
        item.setDurability(dis.readShort());
        int enchantCount = dis.readInt();
        for (int i = 0; i < enchantCount; i++) {
            String name = readString(dis);
            int level = dis.readInt();
            if (name != null) {
                item.addEnchantment(name, level);
            }
        }
        item.setDisplayName(readString(dis));
        int loreCount = dis.readInt();
        List<String> lore = new ArrayList<>(loreCount);
        for (int i = 0; i < loreCount; i++) {
            String s = readString(dis);
            if (s != null) {
                lore.add(s);
            }
        }
        item.setLore(lore);
        boolean hasColor = dis.readBoolean();
        if (hasColor) {
            item.setLeatherColor(dis.readInt());
        }
        return item;
    }
    /** 写入投射物数据 */
    private static void writeProjectileData(ProjectileData data, DataOutputStream dos) throws IOException {
        writeUUID(dos, data.getEntityId());
        writeUUID(dos, data.getShooterId());
        writeString(dos, data.getEntityType());
        dos.writeDouble(data.getX());
        dos.writeDouble(data.getY());
        dos.writeDouble(data.getZ());
        dos.writeDouble(data.getVelocityX());
        dos.writeDouble(data.getVelocityY());
        dos.writeDouble(data.getVelocityZ());
        dos.writeBoolean(data.isOnGround());
        dos.writeFloat(data.getYaw());
        dos.writeFloat(data.getPitch());
        dos.writeInt(data.getPotionColor());
        dos.writeInt(data.getPotionItemDamage());
    }
    /** 读取投射物数据 */
    private static ProjectileData readProjectileData(DataInputStream dis, int version) throws IOException {
        ProjectileData data = new ProjectileData();
        data.setEntityId(readUUID(dis));
        data.setShooterId(readUUID(dis));
        data.setEntityType(readString(dis));
        data.setX(dis.readDouble());
        data.setY(dis.readDouble());
        data.setZ(dis.readDouble());
        data.setVelocityX(dis.readDouble());
        data.setVelocityY(dis.readDouble());
        data.setVelocityZ(dis.readDouble());
        data.setOnGround(dis.readBoolean());
        data.setYaw(dis.readFloat());
        data.setPitch(dis.readFloat());
        if (version >= 21) {
            data.setPotionColor(dis.readInt());
            data.setPotionItemDamage(dis.readInt());
        }
        return data;
    }
    /** 写入粒子数据 */
    private static void writeParticleData(ParticleData data, DataOutputStream dos) throws IOException {
        writeString(dos, data.getParticleType());
        dos.writeDouble(data.getX());
        dos.writeDouble(data.getY());
        dos.writeDouble(data.getZ());
        dos.writeFloat(data.getOffsetX());
        dos.writeFloat(data.getOffsetY());
        dos.writeFloat(data.getOffsetZ());
        dos.writeFloat(data.getSpeed());
        dos.writeInt(data.getCount());
        writeString(dos, data.getDataString());
    }
    /** 读取粒子数据 */
    private static ParticleData readParticleData(DataInputStream dis, int version) throws IOException {
        ParticleData data = new ParticleData();
        data.setParticleType(readString(dis));
        data.setX(dis.readDouble());
        data.setY(dis.readDouble());
        data.setZ(dis.readDouble());
        data.setOffsetX(dis.readFloat());
        data.setOffsetY(dis.readFloat());
        data.setOffsetZ(dis.readFloat());
        data.setSpeed(dis.readFloat());
        data.setCount(dis.readInt());
        if (version >= 16) {
            data.setDataString(readString(dis));
        }
        return data;
    }
    /** 写入声音数据 */
    private static void writeSoundData(SoundData data, DataOutputStream dos) throws IOException {
        writeString(dos, data.getSoundName());
        dos.writeDouble(data.getX());
        dos.writeDouble(data.getY());
        dos.writeDouble(data.getZ());
        dos.writeFloat(data.getVolume());
        dos.writeFloat(data.getPitch());
    }
    /** 读取声音数据 */
    private static SoundData readSoundData(DataInputStream dis) throws IOException {
        SoundData data = new SoundData();
        data.setSoundName(readString(dis));
        data.setX(dis.readDouble());
        data.setY(dis.readDouble());
        data.setZ(dis.readDouble());
        data.setVolume(dis.readFloat());
        data.setPitch(dis.readFloat());
        return data;
    }
    /** 写入实体数据 */
    private static void writeEntityData(EntityData data, DataOutputStream dos) throws IOException {
        writeUUID(dos, data.getEntityId());
        writeString(dos, data.getEntityType());
        dos.writeDouble(data.getX());
        dos.writeDouble(data.getY());
        dos.writeDouble(data.getZ());
        dos.writeFloat(data.getYaw());
        dos.writeFloat(data.getPitch());
        dos.writeBoolean(data.isOnGround());
        dos.writeDouble(data.getVelocityX());
        dos.writeDouble(data.getVelocityY());
        dos.writeDouble(data.getVelocityZ());
        dos.writeInt(data.getEntityIntId());
        dos.writeInt(data.getFuseTicks());
        int[] ids = data.getEquipmentIds();
        int[] meta = data.getEquipmentMetadata();
        for (int i = 0; i < 5; i++) {
            dos.writeInt(ids != null && i < ids.length ? ids[i] : 0);
        }
        for (int i = 0; i < 5; i++) {
            dos.writeInt(meta != null && i < meta.length ? meta[i] : 0);
        }
        writeString(dos, data.getCustomName());
        dos.writeInt(data.getFrameItemId());
        dos.writeInt(data.getFrameItemData());
        dos.writeInt(data.getPaintingArt());
    }
    /** 读取实体数据 */
    private static EntityData readEntityData(DataInputStream dis, int version) throws IOException {
        EntityData data = new EntityData();
        data.setEntityId(readUUID(dis));
        data.setEntityType(readString(dis));
        data.setX(dis.readDouble());
        data.setY(dis.readDouble());
        data.setZ(dis.readDouble());
        data.setYaw(dis.readFloat());
        data.setPitch(dis.readFloat());
        data.setOnGround(dis.readBoolean());
        data.setVelocityX(dis.readDouble());
        data.setVelocityY(dis.readDouble());
        data.setVelocityZ(dis.readDouble());
        if (version >= 16) {
            data.setEntityIntId(dis.readInt());
            data.setFuseTicks(dis.readInt());
            int[] ids = new int[5];
            for (int i = 0; i < 5; i++) {
                ids[i] = dis.readInt();
            }
            int[] meta = new int[5];
            for (int i = 0; i < 5; i++) {
                meta[i] = dis.readInt();
            }
            data.setEquipmentIds(ids);
            data.setEquipmentMetadata(meta);
            data.setCustomName(readString(dis));
            data.setFrameItemId(dis.readInt());
            data.setFrameItemData(dis.readInt());
            data.setPaintingArt(dis.readInt());
        }
        return data;
    }
    /** 写入计分板数据 */
    private static void writeScoreboardData(ScoreboardData data, DataOutputStream dos) throws IOException {
        dos.writeInt(data.getTeamScores().size());
        for (Map.Entry<String, Integer> entry : data.getTeamScores().entrySet()) {
            writeString(dos, entry.getKey());
            dos.writeInt(entry.getValue());
        }
        dos.writeInt(data.getPlayerTeams().size());
        for (Map.Entry<UUID, String> entry : data.getPlayerTeams().entrySet()) {
            writeUUID(dos, entry.getKey());
            writeString(dos, entry.getValue());
        }
        dos.writeInt(data.getPlayerKills().size());
        for (Map.Entry<UUID, Integer> entry : data.getPlayerKills().entrySet()) {
            writeUUID(dos, entry.getKey());
            dos.writeInt(entry.getValue());
        }
        dos.writeInt(data.getPlayerDeaths().size());
        for (Map.Entry<UUID, Integer> entry : data.getPlayerDeaths().entrySet()) {
            writeUUID(dos, entry.getKey());
            dos.writeInt(entry.getValue());
        }
        dos.writeInt(data.getTeamPrefixes().size());
        for (Map.Entry<String, String> entry : data.getTeamPrefixes().entrySet()) {
            writeString(dos, entry.getKey());
            writeString(dos, entry.getValue());
        }
        dos.writeInt(data.getTeamColors().size());
        for (Map.Entry<String, String> entry : data.getTeamColors().entrySet()) {
            writeString(dos, entry.getKey());
            writeString(dos, entry.getValue());
        }
    }
    /** 读取计分板数据 */
    private static ScoreboardData readScoreboardData(DataInputStream dis) throws IOException {
        ScoreboardData data = new ScoreboardData();
        int teamScoresSize = dis.readInt();
        for (int i = 0; i < teamScoresSize; i++) {
            String key = readString(dis);
            int value = dis.readInt();
            data.getTeamScores().put(key, value);
        }
        int playerTeamsSize = dis.readInt();
        for (int i = 0; i < playerTeamsSize; i++) {
            UUID key = readUUID(dis);
            String value = readString(dis);
            data.getPlayerTeams().put(key, value);
        }
        int playerKillsSize = dis.readInt();
        for (int i = 0; i < playerKillsSize; i++) {
            UUID key = readUUID(dis);
            int value = dis.readInt();
            data.getPlayerKills().put(key, value);
        }
        int playerDeathsSize = dis.readInt();
        for (int i = 0; i < playerDeathsSize; i++) {
            UUID key = readUUID(dis);
            int value = dis.readInt();
            data.getPlayerDeaths().put(key, value);
        }
        int teamPrefixesSize = dis.readInt();
        for (int i = 0; i < teamPrefixesSize; i++) {
            String key = readString(dis);
            String value = readString(dis);
            data.getTeamPrefixes().put(key, value);
        }
        int teamColorsSize = dis.readInt();
        for (int i = 0; i < teamColorsSize; i++) {
            String key = readString(dis);
            String value = readString(dis);
            data.getTeamColors().put(key, value);
        }
        return data;
    }
    /** 写入游戏事件数据 */
    private static void writeGameEvent(GameEvent event, DataOutputStream dos) throws IOException {
        dos.writeInt(event.getType().getId());
        dos.writeLong(event.getTimestamp());
        writeUUID(dos, event.getPlayerId());
        writeString(dos, event.getPlayerName());
        dos.writeInt(event.getBlockX());
        dos.writeInt(event.getBlockY());
        dos.writeInt(event.getBlockZ());
        dos.writeInt(event.getBlockId());
        dos.writeInt(event.getBlockMetadata());
        dos.writeInt(event.getOldBlockId());
        dos.writeInt(event.getOldBlockMetadata());
        writeString(dos, event.getMessage());
        writeString(dos, event.getSenderName());
        writeUUID(dos, event.getTargetId());
        writeString(dos, event.getTargetName());
        dos.writeDouble(event.getDamage());
        dos.writeDouble(event.getX());
        dos.writeDouble(event.getY());
        dos.writeDouble(event.getZ());
        dos.writeInt(event.getEntityType());
        writeUUID(dos, event.getEntityId());
        dos.writeInt(event.getItemId());
        dos.writeInt(event.getItemAmount());
        dos.writeInt(event.getItemData());
        dos.writeDouble(event.getVelocityX());
        dos.writeDouble(event.getVelocityY());
        dos.writeDouble(event.getVelocityZ());
        int[] explosionBlocks = event.getExplosionBlocks();
        if (explosionBlocks == null) {
            dos.writeInt(-1);
        } else {
            dos.writeInt(explosionBlocks.length);
            for (int val : explosionBlocks) {
                dos.writeInt(val);
            }
        }
        dos.writeFloat(event.getExplosionRadius());
        dos.writeInt(event.getBreakProgress());
        writeString(dos, event.getDeathMessage());
        writeString(dos, event.getTeamName());
        writeString(dos, event.getTeamPrefix());
        writeString(dos, event.getTeamColor());
        writeString(dos, event.getWinnerResult());
        writeString(dos, event.getLoserResult());
    }
    /** 读取游戏事件数据 */
    private static GameEvent readGameEvent(DataInputStream dis, int version) throws IOException {
        GameEvent event = new GameEvent();
        event.setType(GameEvent.EventType.fromId(dis.readInt()));
        event.setTimestamp(dis.readLong());
        event.setPlayerId(readUUID(dis));
        event.setPlayerName(readString(dis));
        event.setBlockX(dis.readInt());
        event.setBlockY(dis.readInt());
        event.setBlockZ(dis.readInt());
        event.setBlockId(dis.readInt());
        event.setBlockMetadata(dis.readInt());
        if (version >= 15) {
            event.setOldBlockId(dis.readInt());
            event.setOldBlockMetadata(dis.readInt());
        }
        event.setMessage(readString(dis));
        event.setSenderName(readString(dis));
        event.setTargetId(readUUID(dis));
        event.setTargetName(readString(dis));
        event.setDamage(dis.readDouble());
        event.setX(dis.readDouble());
        event.setY(dis.readDouble());
        event.setZ(dis.readDouble());
        event.setEntityType(dis.readInt());
        event.setEntityId(readUUID(dis));
        event.setItemId(dis.readInt());
        event.setItemAmount(dis.readInt());
        event.setItemData(dis.readInt());
        event.setVelocityX(dis.readDouble());
        event.setVelocityY(dis.readDouble());
        event.setVelocityZ(dis.readDouble());
        int blocksLen = dis.readInt();
        if (blocksLen == -1) {
            event.setExplosionBlocks(null);
        } else {
            int[] blocks = new int[blocksLen];
            for (int i = 0; i < blocksLen; i++) {
                blocks[i] = dis.readInt();
            }
            event.setExplosionBlocks(blocks);
        }
        event.setExplosionRadius(dis.readFloat());
        if (version >= 9) {
            event.setBreakProgress(dis.readInt());
        }
        if (version >= 13) {
            event.setDeathMessage(readString(dis));
        }
        if (version >= 17) {
            event.setTeamName(readString(dis));
            event.setTeamPrefix(readString(dis));
            event.setTeamColor(readString(dis));
        }
        if (version >= 23) {
            event.setWinnerResult(readString(dis));
            event.setLoserResult(readString(dis));
        }
        return event;
    }
    /** 写入参与者列表 */
    private static void writeParticipants(Map<UUID, String> participants, DataOutputStream dos) throws IOException {
        dos.writeInt(participants.size());
        for (Map.Entry<UUID, String> entry : participants.entrySet()) {
            writeUUID(dos, entry.getKey());
            writeString(dos, entry.getValue());
        }
    }
    /** 读取参与者列表 */
    private static Map<UUID, String> readParticipants(DataInputStream dis) throws IOException {
        int count = dis.readInt();
        Map<UUID, String> participants = new HashMap<>(count);
        for (int i = 0; i < count; i++) {
            UUID uuid = readUUID(dis);
            String name = readString(dis);
            participants.put(uuid, name);
        }
        return participants;
    }
    /** 写入UTF字符串 */
    private static void writeString(DataOutputStream dos, String str) throws IOException {
        if (str == null) {
            dos.writeInt(-1);
            return;
        }
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        dos.writeInt(bytes.length);
        dos.write(bytes);
    }
    /** 读取UTF字符串 */
    private static String readString(DataInputStream dis) throws IOException {
        int length = dis.readInt();
        if (length == -1) {
            return null;
        }
        if (length < 0 || length > 65536) {
            throw new IOException("Invalid string length: " + length + " - file may be corrupted or outdated");
        }
        byte[] bytes = new byte[length];
        dis.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
    /** 写入UUID */
    private static void writeUUID(DataOutputStream dos, UUID uuid) throws IOException {
        if (uuid == null) {
            dos.writeBoolean(false);
            return;
        }
        dos.writeBoolean(true);
        dos.writeLong(uuid.getMostSignificantBits());
        dos.writeLong(uuid.getLeastSignificantBits());
    }
    /** 读取UUID */
    private static UUID readUUID(DataInputStream dis) throws IOException {
        boolean hasValue = dis.readBoolean();
        if (!hasValue) {
            return null;
        }
        long msb = dis.readLong();
        long lsb = dis.readLong();
        return new UUID(msb, lsb);
    }
    /** 写入攻击距离数据 */
    private static void writeAttackDistanceData(AttackDistanceData data, DataOutputStream dos) throws IOException {
        writeUUID(dos, data.getAttackerUUID());
        writeUUID(dos, data.getVictimUUID());
        writeString(dos, data.getAttackerName());
        writeString(dos, data.getVictimName());
        dos.writeInt(data.getTick());
        dos.writeLong(data.getTimestamp());
        dos.writeDouble(data.getEyeDistance());
        dos.writeDouble(data.getHitboxDistance());
        dos.writeDouble(data.getFootDistance());
        dos.writeDouble(data.getReachDistance());
        dos.writeDouble(data.getCompensatedDistance());
        writeString(dos, data.getWeapon());
        dos.writeBoolean(data.isSprinting());
        dos.writeBoolean(data.isSneaking());
        dos.writeInt(data.getAttackCount());
        dos.writeInt(data.getAttackerPing());
        dos.writeInt(data.getVictimPing());
        dos.writeDouble(data.getAttackerSpeed());
        dos.writeDouble(data.getVictimSpeed());
        dos.writeDouble(data.getVictimVelocityX());
        dos.writeDouble(data.getVictimVelocityY());
        dos.writeDouble(data.getVictimVelocityZ());
    }
    /** 读取攻击距离数据 */
    private static AttackDistanceData readAttackDistanceData(DataInputStream dis) throws IOException {
        AttackDistanceData data = new AttackDistanceData();
        data.setAttackerUUID(readUUID(dis));
        data.setVictimUUID(readUUID(dis));
        data.setAttackerName(readString(dis));
        data.setVictimName(readString(dis));
        data.setTick(dis.readInt());
        data.setTimestamp(dis.readLong());
        data.setEyeDistance(dis.readDouble());
        data.setHitboxDistance(dis.readDouble());
        data.setFootDistance(dis.readDouble());
        data.setReachDistance(dis.readDouble());
        data.setCompensatedDistance(dis.readDouble());
        data.setWeapon(readString(dis));
        data.setSprinting(dis.readBoolean());
        data.setSneaking(dis.readBoolean());
        data.setAttackCount(dis.readInt());
        data.setAttackerPing(dis.readInt());
        data.setVictimPing(dis.readInt());
        data.setAttackerSpeed(dis.readDouble());
        data.setVictimSpeed(dis.readDouble());
        data.setVictimVelocityX(dis.readDouble());
        data.setVictimVelocityY(dis.readDouble());
        data.setVictimVelocityZ(dis.readDouble());
        return data;
    }
}