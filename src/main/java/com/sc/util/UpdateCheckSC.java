package com.sc.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sc.SiliconAgeMod;
import com.sc.config.SCConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Checks once per session on a daemon thread whether a newer Silicon Age (NeoForge 1.21.1) release is out.
 * Supports both GitHub Releases API (default: Silicon-Age-NeoForge-1.21.1) and site version.json format.
 * Notifies players in chat on the client (UpdateClientSC) and operators on DedicatedServer login.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class UpdateCheckSC {

    public static final String DEFAULT_URL =
            "https://api.github.com/repos/cani2223322-ux/Silicon-Age-NeoForge-1.21.1/releases?per_page=5";
    public static final String RELEASES_PAGE =
            "https://github.com/cani2223322-ux/Silicon-Age-NeoForge-1.21.1/releases";
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_BYTES = 131072;

    public static final class Info {
        public String version = "";
        public String channel = "beta";
        public String url = "";
        public String page = "";
        public String[] ru = new String[0];
        public String[] en = new String[0];
    }

    private static volatile Info latest;
    private static volatile boolean started;
    private static volatile boolean done;

    private UpdateCheckSC() {}

    public static String currentVersion() {
        try {
            return ModList.get()
                    .getModContainerById(SiliconAgeMod.MODID)
                    .map(c -> c.getModInfo().getVersion().toString())
                    .orElse("0.1.0");
        } catch (Throwable ignored) {
            return "0.1.0";
        }
    }

    /** Starts the single background update check for this session (no-op if disabled or already started). */
    public static synchronized void start(boolean enabled, String url, String channel) {
        if (!enabled || started) {
            return;
        }
        started = true;
        final String targetUrl = (url == null || url.isBlank()) ? DEFAULT_URL : url.trim();
        final String targetChannel = (channel == null || channel.isBlank()) ? "beta" : channel.trim();
        final String curVer = currentVersion();

        Thread t = new Thread(() -> {
            try {
                latest = parse(fetch(targetUrl), targetChannel);
                Info n = newer(curVer, targetChannel);
                if (n != null) {
                    SiliconAgeMod.LOGGER.info(
                            "Silicon Age {} is out (this is {}): {}", n.version, curVer, n.url);
                }
            } catch (Throwable ignored) {
                latest = null; // offline or unreachable: stay silent
            } finally {
                done = true;
            }
        }, "Silicon Age update check");
        t.setDaemon(true);
        t.start();
    }

    public static void startClient() {
        start(SCConfig.updateCheck(), SCConfig.updateUrl(), SCConfig.updateChannel());
    }

    public static boolean done() {
        return done;
    }

    /** Returns the newer release info if it is newer than the current jar and matches channel; null otherwise. */
    public static Info newer() {
        return newer(currentVersion(), SCConfig.updateChannel());
    }

    public static Info newer(String curVer, String channel) {
        Info i = latest;
        if (i == null || compare(i.version, curVer) <= 0) {
            return null;
        }
        if ("stable".equalsIgnoreCase(channel) && !"stable".equalsIgnoreCase(i.channel)) {
            return null;
        }
        return i;
    }

    private static String fetch(String address) throws Exception {
        URLConnection c = URI.create(address).toURL().openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setRequestProperty("User-Agent", "SiliconAge-NeoForge/" + currentVersion());
        c.setRequestProperty("Accept", "application/vnd.github+json, application/json");
        if (c instanceof HttpURLConnection http) {
            http.setInstanceFollowRedirects(true);
            int code = http.getResponseCode();
            if (code < 200 || code >= 300) {
                http.disconnect();
                throw new IllegalStateException("HTTP " + code);
            }
        }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < MAX_BYTES) {
                int toWrite = Math.min(n, MAX_BYTES - out.size());
                out.write(buf, 0, toWrite);
            }
            return out.toString(StandardCharsets.UTF_8);
        } finally {
            if (c instanceof HttpURLConnection http) {
                http.disconnect();
            }
        }
    }

    /** Parses either site version.json OR GitHub Releases API JSON (array or single release object). Pure (unit-tested). */
    public static Info parse(String json, String channel) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (root.isJsonArray()) {
                return parseGithubReleaseArray(root.getAsJsonArray(), channel);
            }
            if (!root.isJsonObject()) {
                return null;
            }
            JsonObject o = root.getAsJsonObject();
            if (o.has("tag_name")) {
                return parseGithubReleaseObject(o);
            }
            return parseSiteVersionJson(o);
        } catch (Exception e) {
            return null;
        }
    }

    private static Info parseSiteVersionJson(JsonObject o) {
        Info i = new Info();
        i.version = str(o, "version");
        if (i.version.isEmpty()) return null;
        i.channel = str(o, "channel").isEmpty() ? "beta" : str(o, "channel");
        i.url = str(o, "url");
        i.page = str(o, "page");
        if (o.has("changes") && o.get("changes").isJsonObject()) {
            JsonObject ch = o.getAsJsonObject("changes");
            i.ru = lines(ch, "ru");
            i.en = lines(ch, "en");
        }
        return i;
    }

    private static Info parseGithubReleaseArray(JsonArray arr, String channel) {
        boolean stableOnly = "stable".equalsIgnoreCase(channel);
        Info best = null;
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (bool(o, "draft")) continue;
            boolean pre = bool(o, "prerelease");
            if (stableOnly && pre) continue;
            Info candidate = parseGithubReleaseObject(o);
            if (candidate == null) continue;
            if (best == null || compare(candidate.version, best.version) > 0) {
                best = candidate;
            }
        }
        return best;
    }

    private static Info parseGithubReleaseObject(JsonObject o) {
        if (bool(o, "draft")) return null;
        String tag = str(o, "tag_name");
        if (tag.isEmpty()) return null;
        Info i = new Info();
        i.version = tag.replaceFirst("^[vV]", "");
        boolean pre = bool(o, "prerelease")
                || i.version.toLowerCase().contains("beta")
                || i.version.toLowerCase().contains("alpha");
        i.channel = pre ? "beta" : "stable";
        String htmlUrl = str(o, "html_url");
        i.url = htmlUrl.isEmpty() ? RELEASES_PAGE : htmlUrl;
        i.page = "";
        return i;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().trim() : "";
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }

    private static String[] lines(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) return new String[0];
        JsonArray a = o.getAsJsonArray(key);
        int n = Math.min(3, a.size());
        String[] out = new String[n];
        for (int k = 0; k < n; k++) {
            out[k] = a.get(k).getAsString();
        }
        return out;
    }

    /** Version order by major.minor.patch: "0.1.10-beta" > "0.1.9"; numeric prefix wins, suffix ignored. */
    public static int compare(String a, String b) {
        int[] x = nums(a), y = nums(b);
        for (int k = 0; k < 3; k++) {
            if (x[k] != y[k]) {
                return x[k] < y[k] ? -1 : 1;
            }
        }
        return 0;
    }

    private static int[] nums(String v) {
        int[] out = new int[3];
        String[] p = (v == null ? "" : v.trim().replaceFirst("^[vV]", "")).split("[.\\-]");
        for (int k = 0; k < 3 && k < p.length; k++) {
            try {
                out[k] = Integer.parseInt(p[k]);
            } catch (NumberFormatException e) {
                out[k] = 0;
            }
        }
        return out;
    }

    /** Builds chat component: "[Silicon Age] Доступна новая версия X (у вас Y). [Скачать] [Что нового]" */
    public static Component message(Info i) {
        return message(i, currentVersion());
    }

    public static Component message(Info i, String curVer) {
        MutableComponent m = Component.literal("[Silicon Age] ")
                .withStyle(ChatFormatting.LIGHT_PURPLE);
        m.append(Component.translatable("sc.update.available", i.version, curVer)
                .withStyle(ChatFormatting.YELLOW));
        if (!i.url.isEmpty()) {
            m.append(Component.literal(" "));
            m.append(link("sc.update.download", i.url));
        }
        if (!i.page.isEmpty()) {
            m.append(Component.literal(" "));
            m.append(link("sc.update.changes", i.page));
        }
        return m;
    }

    public static MutableComponent link(String key, String url) {
        Style style = Style.EMPTY
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));
        return Component.translatable(key).withStyle(style);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        if (server instanceof DedicatedServer && SCConfig.serverUpdateCheck()) {
            start(true, DEFAULT_URL, "beta");
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        MinecraftServer server = sp.getServer();
        if (server == null || !server.isDedicatedServer() || !sp.hasPermissions(2)) return;
        Info i = newer(currentVersion(), "beta");
        if (i != null) {
            sp.sendSystemMessage(message(i));
        }
    }
}
