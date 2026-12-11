package com.tex.sheepreplay.util;
import java.util.regex.Pattern;
/** 管理插件共享的文件路径常量 */
public class SharedPaths {
    public static final String PLUGIN_DIR = "SheepReplay";
    public static final String ROOT = "/opt/mcsmanager/daemon/data/InstanceData/8445d391aecf42c9aed73d1ced67d7e5/plugins/" + PLUGIN_DIR + "/";
    public static final String REPLAY_DIR = ROOT + "replays/";
    public static final String PENDING_DIR = ROOT + "pending/";
    public static final String GLOBAL_CONFIG = ROOT + "global-config.yml";
    public static final String LANG_DATA = ROOT + "lang-data.yml";
    private static final Pattern PLUGIN_DIR_CASE = Pattern.compile(
            "(?i)([\\\\/])plugins([\\\\/])" + PLUGIN_DIR.toLowerCase() + "([\\\\/]|$)");
    /** 规范化路径中插件目录的大小写 */
    public static String normalizeCase(String path) {
        if (path == null || path.isEmpty()) {
            return path;
        }
        return PLUGIN_DIR_CASE.matcher(path).replaceAll("$1plugins$2" + PLUGIN_DIR + "$3");
    }
}
