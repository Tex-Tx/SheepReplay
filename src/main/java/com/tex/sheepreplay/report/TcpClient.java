package com.tex.sheepreplay.report;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import org.bukkit.Bukkit;
import com.tex.sheepreplay.SheepReplay;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringReader;
import java.net.Socket;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
/** TCP客户端，连接BC服务器 */
public class TcpClient {
    private final SheepReplay plugin;
    private final String serverId;
    private final String host;
    private final int port;
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private Thread listenerThread;
    private Thread heartbeatThread;
    private volatile boolean connected = false;
    private volatile long lastHeartbeatTime = 0;
    private final ConcurrentLinkedQueue<String> messageQueue = new ConcurrentLinkedQueue<>();
    private Consumer<JsonObject> messageHandler;
    /** 构造方法，读取TCP配置 */
    public TcpClient(SheepReplay plugin, Consumer<JsonObject> messageHandler) {
        this.plugin = plugin;
        this.messageHandler = messageHandler;
        this.serverId = plugin.getPluginConfig().getTcpServerId();
        this.host = plugin.getPluginConfig().getTcpHost();
        this.port = plugin.getPluginConfig().getTcpPort();
    }
    /** 异步连接BC服务器 */
    public void connect() {
        if (serverId == null || serverId.isEmpty()) {
            plugin.getLogger().warning("[举报录制] 警告: tcp.server-id 未配置! 请配置与反作弊一致的本服务器名字");
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            while (plugin.isEnabled()) {
                try {
                    plugin.getLogger().info("[举报录制] 正在连接BC服务器: " + host + ":" + port);
                    this.socket = new Socket(host, port);
                    this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                    this.writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                    JsonObject registerMsg = new JsonObject();
                    registerMsg.addProperty("type", "register");
                    registerMsg.addProperty("serverId", serverId);
                    registerMsg.addProperty("timestamp", System.currentTimeMillis());
                    writer.println(registerMsg.toString());
                    this.connected = true;
                    this.lastHeartbeatTime = System.currentTimeMillis();
                    plugin.getLogger().info("[举报录制] 成功连接到BC服务器 (本服名: " + serverId + ")");
                    startListenerThread();
                    startHeartbeatThread();
                    flushMessageQueue();
                } catch (Exception e) {
                    plugin.getLogger().warning("[举报录制] 连接BC服务器失败: " + e.getMessage());
                    try {
                        Thread.sleep(5000L);
                        continue;
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
                break;
            }
        });
    }
    /** 启动消息监听线程 */
    private void startListenerThread() {
        this.listenerThread = new Thread(() -> {
            try {
                String line;
                while (connected && (line = reader.readLine()) != null) {
                    try {
                        if (line.length() > 0) {
                            plugin.getLogger().info("[举报录制] 收到BC消息: " + line.substring(0, Math.min(200, line.length())));
                        }
                        JsonReader jsonReader = new JsonReader(new StringReader(line));
                        jsonReader.setLenient(true);
                        JsonObject message = new JsonParser().parse(jsonReader).getAsJsonObject();
                        String type = message.has("type") ? message.get("type").getAsString() : "";
                        if ("pong".equals(type)) {
                            this.lastHeartbeatTime = System.currentTimeMillis();
                            continue;
                        }
                        if (this.messageHandler == null) continue;
                        Bukkit.getScheduler().runTask(plugin, () -> this.messageHandler.accept(message));
                    } catch (Exception e) {
                        plugin.getLogger().warning("[举报录制] 解析消息失败: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                if (!connected) return;
                plugin.getLogger().warning("[举报录制] 连接断开: " + e.getMessage());
                handleDisconnect();
            }
        });
        this.listenerThread.setName("Replay-TCP-Client-Listener");
        this.listenerThread.start();
    }
    /** 启动心跳保活线程 */
    private void startHeartbeatThread() {
        this.heartbeatThread = new Thread(() -> {
            while (connected) {
                try {
                    Thread.sleep(10000L);
                    if (System.currentTimeMillis() - this.lastHeartbeatTime > 30000L) {
                        plugin.getLogger().warning("[举报录制] 心跳超时，重新连接");
                        this.handleDisconnect();
                        break;
                    }
                    JsonObject pingMsg = new JsonObject();
                    pingMsg.addProperty("type", "ping");
                    pingMsg.addProperty("serverId", serverId);
                    pingMsg.addProperty("timestamp", System.currentTimeMillis());
                    if (this.writer == null) continue;
                    this.writer.println(pingMsg.toString());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    plugin.getLogger().warning("[举报录制] 发送心跳失败: " + e.getMessage());
                }
            }
        });
        this.heartbeatThread.setName("Replay-TCP-Client-Heartbeat");
        this.heartbeatThread.start();
    }
    /** 发送消息或入队缓存 */
    public void sendMessage(String json) {
        if (json.length() > 0) {
            plugin.getLogger().info("[举报录制] 发送消息到BC: " + json.substring(0, Math.min(200, json.length())));
        }
        if (connected && writer != null) {
            try {
                writer.println(json);
            } catch (Exception e) {
                plugin.getLogger().warning("[举报录制] 发送消息失败，加入缓存队列: " + e.getMessage());
                messageQueue.offer(json);
            }
        } else {
            messageQueue.offer(json);
        }
    }
    /** 异步清空缓存消息队列 */
    private void flushMessageQueue() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            while (!messageQueue.isEmpty()) {
                String message = messageQueue.poll();
                if (message == null || writer == null) continue;
                try {
                    writer.println(message);
                } catch (Exception e) {
                    plugin.getLogger().warning("[举报录制] 发送缓存消息失败: " + e.getMessage());
                    messageQueue.offer(message);
                    break;
                }
            }
        });
    }
    /** 处理断连并自动重连 */
    private void handleDisconnect() {
        this.connected = false;
        try {
            if (this.listenerThread != null) this.listenerThread.interrupt();
            if (this.heartbeatThread != null) this.heartbeatThread.interrupt();
            if (this.reader != null) this.reader.close();
            if (this.writer != null) this.writer.close();
            if (this.socket != null) this.socket.close();
        } catch (IOException ignored) {
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (plugin.isEnabled()) {
                this.connect();
            }
        }, 100L);
    }
    /** 是否已连接 */
    public boolean isConnected() {
        return this.connected;
    }
    /** 主动断开连接 */
    public void disconnect() {
        this.connected = false;
        this.handleDisconnect();
    }
}
