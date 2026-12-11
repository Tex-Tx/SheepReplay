package com.tex.sheepreplay.integration;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import java.util.ArrayList;
import java.util.List;
public class StandaloneProvider implements GameProvider {
    @Override
    public String getGameName() {
        return null;
    }
    @Override
    public World getGameWorld() {
        return null;
    }
    @Override
    public List<Player> getPlayers() {
        return new ArrayList<>(Bukkit.getOnlinePlayers());
    }
    @Override
    public boolean isGameActive() {
        return false;
    }
}