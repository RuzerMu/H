package com.example.lettersurvival;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class ChallengeManager {

    public enum MatchMode {
        ANY_WORD,
        STARTS_WITH
    }

    public enum Difficulty {
        EASY("Easy", ChatColor.GREEN),
        MEDIUM("Medium", ChatColor.YELLOW),
        HARD("Hard", ChatColor.RED),
        EXTREME("Extreme", ChatColor.DARK_PURPLE);

        final String label;
        final ChatColor color;

        Difficulty(String label, ChatColor color) {
            this.label = label;
            this.color = color;
        }
    }

    private static class SavedBlock {
        final World world;
        final int x;
        final int y;
        final int z;
        final BlockData data;

        SavedBlock(World world, int x, int y, int z, BlockData data) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.data = data;
        }
    }

    private final LetterSurvivalPlugin plugin;
    private final Random random = new Random();

    private boolean running = false;
    private boolean roundActive = false;
    private BukkitTask activeTask;

    private final List<SavedBlock> savedBlocks = new ArrayList<>();

    private int spinDurationTicks;
    private int spinIntervalTicks;
    private int restoreAfterSeconds;
    private int delayBetweenRoundsSeconds;
    private int horizontalRadius;
    private int clearHeightAbove;
    private boolean removeBedrock;
    private MatchMode matchMode;
    private List<Character> availableLetters;
    private Set<String> enabledWorlds;

    private final Map<Character, Difficulty> letterDifficultyMap = new HashMap<>();
    private final Map<Difficulty, Integer> difficultyTimeMap = new HashMap<>();

    public ChallengeManager(LetterSurvivalPlugin plugin) {
        this.plugin = plugin;
        reloadSettings();
    }

    public void reloadSettings() {
        this.spinDurationTicks = Math.max(10, plugin.getConfig().getInt("spin-duration-ticks", 40));
        this.spinIntervalTicks = Math.max(1, plugin.getConfig().getInt("spin-interval-ticks", 2));
        this.restoreAfterSeconds = Math.max(1, plugin.getConfig().getInt("restore-after-seconds", 10));
        this.delayBetweenRoundsSeconds = Math.max(1, plugin.getConfig().getInt("delay-between-rounds-seconds", 300));
        this.horizontalRadius = Math.max(1, plugin.getConfig().getInt("horizontal-radius", 10));
        this.clearHeightAbove = Math.max(0, plugin.getConfig().getInt("clear-height-above", 10));
        this.removeBedrock = plugin.getConfig().getBoolean("remove-bedrock", true);

        String modeStr = plugin.getConfig().getString("match-mode", "STARTS_WITH").toUpperCase();
        try {
            this.matchMode = MatchMode.valueOf(modeStr);
        } catch (IllegalArgumentException e) {
            this.matchMode = MatchMode.STARTS_WITH;
        }

        difficultyTimeMap.clear();
        difficultyTimeMap.put(Difficulty.EASY, Math.max(5, plugin.getConfig().getInt("difficulty-times.easy", 10)));
        difficultyTimeMap.put(Difficulty.MEDIUM, Math.max(5, plugin.getConfig().getInt("difficulty-times.medium", 20)));
        difficultyTimeMap.put(Difficulty.HARD, Math.max(5, plugin.getConfig().getInt("difficulty-times.hard", 30)));
        difficultyTimeMap.put(Difficulty.EXTREME, Math.max(5, plugin.getConfig().getInt("difficulty-times.extreme", 40)));

        letterDifficultyMap.clear();
        loadTier("letter-tiers.easy", Difficulty.EASY);
        loadTier("letter-tiers.medium", Difficulty.MEDIUM);
        loadTier("letter-tiers.hard", Difficulty.HARD);
        loadTier("letter-tiers.extreme", Difficulty.EXTREME);

        Set<Character> excluded = new HashSet<>();
        for (String s : plugin.getConfig().getStringList("exclude-letters")) {
            if (s != null && !s.isEmpty()) {
                excluded.add(Character.toUpperCase(s.charAt(0)));
            }
        }

        this.availableLetters = new ArrayList<>();
        for (char c = 'A'; c <= 'Z'; c++) {
            if (!excluded.contains(c)) {
                availableLetters.add(c);
            }
        }
        if (availableLetters.isEmpty()) {
            for (char c = 'A'; c <= 'Z'; c++) {
                availableLetters.add(c);
            }
        }

        this.enabledWorlds = new HashSet<>(plugin.getConfig().getStringList("enabled-worlds"));
    }

    private void loadTier(String path, Difficulty difficulty) {
        for (String s : plugin.getConfig().getStringList(path)) {
            if (s != null && !s.isEmpty()) {
                letterDifficultyMap.put(Character.toUpperCase(s.charAt(0)), difficulty);
            }
        }
    }

    public boolean isRunning() {
        return running;
    }

    public void startLoop() {
        stopLoop();
        running = true;
        startSpinPhase();
    }

    public void stopLoop() {
        running = false;
        roundActive = false;
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
        restoreSavedBlocks(false);
    }

    public void triggerSingleRound() {
        if (roundActive) {
            return;
        }
        startSpinPhase();
    }

    private void startSpinPhase() {
        roundActive = true;
        final int totalSteps = Math.max(1, spinDurationTicks / spinIntervalTicks);

        activeTask = new BukkitRunnable() {
            int step = 0;
            char currentLetter = pickRandomLetter();

            @Override
            public void run() {
                if (!roundActive) {
                    cancel();
                    return;
                }

                currentLetter = pickRandomLetter();
                String title = ChatColor.WHITE + "" + ChatColor.BOLD + currentLetter;
                String subtitle = ChatColor.WHITE + "Spinning...";

                for (Player player : getEligiblePlayers()) {
                    player.sendTitle(title, subtitle, 0, 10, 0);
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.3f);
                }

                step++;
                if (step >= totalSteps) {
                    cancel();
                    startCountdownPhase(currentLetter);
                }
            }
        }.runTaskTimer(plugin, 0L, spinIntervalTicks);
    }

    private void startCountdownPhase(char targetLetter) {
        Difficulty diff = letterDifficultyMap.getOrDefault(targetLetter, Difficulty.MEDIUM);
        int searchSeconds = difficultyTimeMap.getOrDefault(diff, 20);

        activeTask = new BukkitRunnable() {
            int secondsLeft = searchSeconds;

            @Override
            public void run() {
                if (!roundActive) {
                    cancel();
                    return;
                }

                if (secondsLeft > 0) {
                    String formattedTime = formatTime(secondsLeft);
                    String actionBar = ChatColor.WHITE + "" + ChatColor.BOLD + targetLetter
                            + ChatColor.GRAY + " [" + diff.color + diff.label + ChatColor.GRAY + "] | "
                            + ChatColor.GOLD + "Gone in " + formattedTime;

                    boolean showTitle = (secondsLeft == searchSeconds)
                            || (secondsLeft <= 10)
                            || (secondsLeft % 30 == 0);

                    for (Player player : getEligiblePlayers()) {
                        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(actionBar));
                        if (showTitle) {
                            player.sendTitle(
                                    ChatColor.WHITE + "" + ChatColor.BOLD + targetLetter,
                                    diff.color + diff.label + ChatColor.GOLD + " - Gone in " + formattedTime,
                                    0, 25, 5
                            );
                            float pitch = secondsLeft <= 3 ? 1.5f : 1.0f;
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, pitch);
                        }
                    }
                    secondsLeft--;
                } else {
                    cancel();
                    executeVoidPhase(targetLetter);
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    private void executeVoidPhase(char targetLetter) {
        clearNonMatchingToVoid(targetLetter);

        for (Player player : getEligiblePlayers()) {
            player.sendTitle(
                    ChatColor.WHITE + "" + ChatColor.BOLD + "Gone!",
                    ChatColor.RED + "Restoring in " + restoreAfterSeconds + "s",
                    0, 40, 10
            );
            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.7f);
        }

        // Restore all blocks after restore-after-seconds (default 10s)
        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                restoreSavedBlocks(true);
                roundActive = false;
                scheduleNextRoundIfRunning();
            }
        }.runTaskLater(plugin, restoreAfterSeconds * 20L);
    }

    private void clearNonMatchingToVoid(char targetLetter) {
        savedBlocks.clear();
        Set<String> visitedCoords = new HashSet<>();

        for (Player player : getEligiblePlayers()) {
            World world = player.getWorld();
            Location loc = player.getLocation();

            int centerX = loc.getBlockX();
            int centerY = loc.getBlockY();
            int centerZ = loc.getBlockZ();

            int minX = centerX - horizontalRadius;
            int maxX = centerX + horizontalRadius;
            int minZ = centerZ - horizontalRadius;
            int maxZ = centerZ + horizontalRadius;
            int minY = world.getMinHeight();
            int maxY = Math.min(world.getMaxHeight() - 1, centerY + clearHeightAbove);

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                        continue;
                    }
                    for (int y = minY; y <= maxY; y++) {
                        String key = coordKey(world, x, y, z);
                        if (!visitedCoords.add(key)) {
                            continue;
                        }

                        Block block = world.getBlockAt(x, y, z);
                        Material type = block.getType();
                        if (isAir(type)) {
                            continue;
                        }
                        if (!removeBedrock && type == Material.BEDROCK) {
                            continue;
                        }
                        if (matchesLetter(type, targetLetter)) {
                            continue;
                        }

                        savedBlocks.add(new SavedBlock(world, x, y, z, block.getBlockData().clone()));
                        block.setType(Material.AIR, false);
                    }
                }
            }
        }
    }

    private void restoreSavedBlocks(boolean notify) {
        if (!savedBlocks.isEmpty()) {
            for (SavedBlock saved : savedBlocks) {
                Block block = saved.world.getBlockAt(saved.x, saved.y, saved.z);
                if (isAir(block.getType())) {
                    block.setBlockData(saved.data, false);
                }
            }
            savedBlocks.clear();
        }

        if (notify) {
            for (Player player : getEligiblePlayers()) {
                player.sendTitle(ChatColor.GREEN + "Restored!", "", 0, 30, 10);
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
            }
        }
    }

    private void scheduleNextRoundIfRunning() {
        if (!running) {
            return;
        }
        String waitTime = formatTime(delayBetweenRoundsSeconds);
        for (Player player : getEligiblePlayers()) {
            player.sendMessage(ChatColor.YELLOW + "Next LetterSurvival spin in " + waitTime + ".");
        }

        activeTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (running) {
                    startSpinPhase();
                }
            }
        }.runTaskLater(plugin, delayBetweenRoundsSeconds * 20L);
    }

    private boolean matchesLetter(Material material, char letter) {
        char upper = Character.toUpperCase(letter);
        String name = material.name();

        if (matchMode == MatchMode.STARTS_WITH) {
            return !name.isEmpty() && name.charAt(0) == upper;
        }

        String[] parts = name.split("_");
        for (String part : parts) {
            if (!part.isEmpty() && part.charAt(0) == upper) {
                return true;
            }
        }
        return false;
    }

    private boolean isAir(Material type) {
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    private String coordKey(World world, int x, int y, int z) {
        return world.getName() + ":" + x + ":" + y + ":" + z;
    }

    private String formatTime(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        if (mins > 0) {
            return String.format("%dm %02ds", mins, secs);
        }
        return secs + "s";
    }

    private char pickRandomLetter() {
        return availableLetters.get(random.nextInt(availableLetters.size()));
    }

    private List<Player> getEligiblePlayers() {
        List<Player> list = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (enabledWorlds.isEmpty() || enabledWorlds.contains(player.getWorld().getName())) {
                list.add(player);
            }
        }
        return list;
    }
}
