package com.tex.sheepreplay.integration;
import org.bukkit.World;
import org.bukkit.entity.Player;
import java.util.List;
public interface GameProvider {
    String getGameName();
    World getGameWorld();
    List<Player> getPlayers();
    boolean isGameActive();
}