package com.example.lettersurvival;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class LetterSurvivalPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    private ChallengeManager challengeManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.challengeManager = new ChallengeManager(this);

        if (getCommand("lettersurvival") != null) {
            getCommand("lettersurvival").setExecutor(this);
            getCommand("lettersurvival").setTabCompleter(this);
        }

        getLogger().info("LetterSurvival v2.0.0 (Paper 1.21.11 Void Edition) enabled! Use /ls start to begin.");
    }

    @Override
    public void onDisable() {
        if (challengeManager != null) {
            challengeManager.stopLoop();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lettersurvival.admin")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission to use this command.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(ChatColor.GOLD + "Usage: /" + label + " <start|stop|spin|reload>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "start":
                if (challengeManager.isRunning()) {
                    sender.sendMessage(ChatColor.YELLOW + "LetterSurvival is already running!");
                } else {
                    challengeManager.startLoop();
                    Bukkit.broadcastMessage(ChatColor.GREEN + "LetterSurvival (Void Edition) started!");
                }
                break;

            case "stop":
                if (!challengeManager.isRunning()) {
                    sender.sendMessage(ChatColor.YELLOW + "LetterSurvival is not running.");
                } else {
                    challengeManager.stopLoop();
                    Bukkit.broadcastMessage(ChatColor.RED + "LetterSurvival stopped.");
                }
                break;

            case "spin":
                challengeManager.triggerSingleRound();
                sender.sendMessage(ChatColor.AQUA + "Triggered a single LetterSurvival round.");
                break;

            case "reload":
                reloadConfig();
                challengeManager.reloadSettings();
                sender.sendMessage(ChatColor.GREEN + "LetterSurvival configuration reloaded.");
                break;

            default:
                sender.sendMessage(ChatColor.GOLD + "Usage: /" + label + " <start|stop|spin|reload>");
                break;
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("lettersurvival.admin")) {
            List<String> subcommands = Arrays.asList("start", "stop", "spin", "reload");
            String prefix = args[0].toLowerCase();
            return subcommands.stream()
                    .filter(s -> s.startsWith(prefix))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }
}
