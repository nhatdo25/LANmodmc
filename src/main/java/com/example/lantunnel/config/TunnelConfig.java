package com.example.lantunnel.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

public class TunnelConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("lantunnel.json").toFile();

    public String relayHost = "play.maychucuaban.vn";
    public int relayPort = 25575;
    public boolean defaultAllowCracked = true;
    public boolean autoCopyIpOnStart = true;

    public static TunnelConfig load() {
        if (CONFIG_FILE.exists()) {
            try (FileReader reader = new FileReader(CONFIG_FILE)) {
                TunnelConfig cfg = GSON.fromJson(reader, TunnelConfig.class);
                if (cfg != null) return cfg;
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        TunnelConfig defaultCfg = new TunnelConfig();
        defaultCfg.save();
        return defaultCfg;
    }

    public void save() {
        try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
            GSON.toJson(this, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
