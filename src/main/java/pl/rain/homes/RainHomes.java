package pl.rain.homes;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class RainHomes extends JavaPlugin implements Listener {
    private static final int[] HOME_SLOTS = {20, 21, 22, 23, 24};
    private File dataFile;
    private YamlConfiguration data;
    private final Map<UUID, TeleportTask> teleports = new HashMap<>();
    private final Map<UUID, PendingInput> pendingInputs = new HashMap<>();

    private enum MenuType { HOMES, EDIT }
    private enum InputType { RENAME, ICON }

    private static final class MenuHolder implements InventoryHolder {
        private final MenuType type;
        private final String home;
        private Inventory inventory;
        private MenuHolder(MenuType type, String home) { this.type = type; this.home = home; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private record PendingInput(InputType type, String home) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "homes.yml");
        if (!dataFile.exists()) {
            try { getDataFolder().mkdirs(); dataFile.createNewFile(); }
            catch (IOException e) { getLogger().severe("Nie mozna utworzyc homes.yml: " + e.getMessage()); }
        }
        data = YamlConfiguration.loadConfiguration(dataFile);
        Bukkit.getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("home")).setExecutor((sender, command, label, args) -> {
            if (sender instanceof Player player) openHomes(player);
            else sender.sendMessage("Tej komendy moze uzyc tylko gracz.");
            return true;
        });
        Objects.requireNonNull(getCommand("homes")).setExecutor((sender, command, label, args) -> {
            if (sender instanceof Player player) openHomes(player);
            else sender.sendMessage("Tej komendy moze uzyc tylko gracz.");
            return true;
        });
        getLogger().info("RainHomes wlaczony.");
    }

    @Override
    public void onDisable() {
        for (TeleportTask task : new ArrayList<>(teleports.values())) task.cancelWithMessage(false);
        saveData();
    }

    private String base(Player player) { return "players." + player.getUniqueId(); }
    private ConfigurationSection homes(Player player) {
        ConfigurationSection section = data.getConfigurationSection(base(player));
        return section == null ? data.createSection(base(player)) : section;
    }
    private Set<String> homeNames(Player player) { return new TreeSet<>(String.CASE_INSENSITIVE_ORDER) {{ addAll(homes(player).getKeys(false)); }}; }
    private int maxHomes() { return Math.max(1, getConfig().getInt("settings.max-homes", 5)); }

    private void openHomes(Player player) {
        MenuHolder holder = new MenuHolder(MenuType.HOMES, null);
        Inventory inv = Bukkit.createInventory(holder, 45, Component.text("§b✦ §fWybierz swój teleport"));
        holder.inventory = inv;
        fill(inv);
        ConfigurationSection section = homes(player);
        for (int i = 0; i < HOME_SLOTS.length; i++) {
            String name = i < homeNames(player).size() ? new ArrayList<>(homeNames(player)).get(i) : null;
            if (name == null) {
                inv.setItem(HOME_SLOTS[i], item(Material.WHITE_BED, "§fWolny slot", List.of("§7Lewy klik: §austaw dom", "§7Limit: §e" + maxHomes() + " domów")));
            } else {
                Material icon = Material.matchMaterial(section.getString(name + ".icon", "WHITE_BED"));
                if (icon == null || !icon.isItem()) icon = Material.WHITE_BED;
                inv.setItem(HOME_SLOTS[i], item(icon, "§a" + name, List.of("§7Lewy klik: §ateleportuj", "§7Prawy klik: §eedytuj dom")));
            }
        }
        player.openInventory(inv);
        if (homeNames(player).isEmpty()) msg(player, "no-homes");
    }

    private void openEdit(Player player, String home) {
        MenuHolder holder = new MenuHolder(MenuType.EDIT, home);
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("§bEdytuj: §f" + home));
        holder.inventory = inv;
        fill(inv);
        inv.setItem(11, item(Material.NAME_TAG, "§eZmień nazwę", List.of("§7Kliknij, aby wpisać nową nazwę na czacie.")));
        inv.setItem(13, item(Material.ITEM_FRAME, "§bZmień ikonę", List.of("§7Wpisz nazwę bloku/przedmiotu", "§7np. DIAMOND_BLOCK.")));
        inv.setItem(15, item(Material.BARRIER, "§cUsuń dom", List.of("§7Trwale usuwa ten dom.")));
        inv.setItem(22, item(Material.ARROW, "§7Powrót", List.of()));
        player.openInventory(inv);
    }

    private void fill(Inventory inv) {
        ItemStack pane = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (holder.type == MenuType.HOMES) {
            for (int i = 0; i < HOME_SLOTS.length; i++) {
                if (HOME_SLOTS[i] != slot) continue;
                List<String> names = new ArrayList<>(homeNames(player));
                if (i < names.size()) {
                    String name = names.get(i);
                    if (event.isRightClick()) openEdit(player, name);
                    else if (event.isLeftClick()) beginTeleport(player, name);
                } else if (event.isLeftClick() && names.size() < maxHomes()) {
                    String name = nextHomeName(player);
                    ConfigurationSection section = homes(player).createSection(name);
                    section.set("location", player.getLocation());
                    section.set("icon", "WHITE_BED");
                    saveData();
                    msg(player, "created", "%home%", name);
                    openHomes(player);
                } else if (names.size() >= maxHomes()) msg(player, "limit", "%limit%", String.valueOf(maxHomes()));
                return;
            }
        } else {
            if (slot == 22) { openHomes(player); return; }
            if (slot == 11) {
                pendingInputs.put(player.getUniqueId(), new PendingInput(InputType.RENAME, holder.home));
                player.closeInventory(); msg(player, "prompt-rename"); return;
            }
            if (slot == 13) {
                pendingInputs.put(player.getUniqueId(), new PendingInput(InputType.ICON, holder.home));
                player.closeInventory(); msg(player, "prompt-icon"); return;
            }
            if (slot == 15) {
                homes(player).set(holder.home, null);
                saveData(); player.closeInventory(); msg(player, "deleted", "%home%", holder.home); openHomes(player);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        PendingInput pending = pendingInputs.remove(event.getPlayer().getUniqueId());
        if (pending == null) return;
        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(this, () -> {
            Player player = event.getPlayer();
            if (input.equalsIgnoreCase("cancel")) { player.sendMessage(color("&cAnulowano.")); openHomes(player); return; }
            if (pending.type() == InputType.RENAME) {
                if (input.isBlank() || input.length() > 24 || input.contains(".")) {
                    msg(player, "invalid-name"); pendingInputs.put(player.getUniqueId(), pending); return;
                }
                ConfigurationSection section = homes(player);
                if (!section.contains(pending.home())) return;
                if (section.contains(input) && !input.equalsIgnoreCase(pending.home())) {
                    player.sendMessage(color("&cMasz juz dom o takiej nazwie.")); pendingInputs.put(player.getUniqueId(), pending); return;
                }
                Object value = section.get(pending.home());
                section.set(pending.home(), null);
                section.set(input + ".location", ((ConfigurationSection) value).get("location"));
                section.set(input + ".icon", ((ConfigurationSection) value).getString("icon", "WHITE_BED"));
                saveData(); msg(player, "renamed", "%home%", input); openHomes(player);
            } else {
                Material material = Material.matchMaterial(input.toUpperCase(Locale.ROOT));
                if (material == null || !material.isItem()) {
                    msg(player, "invalid-item"); pendingInputs.put(player.getUniqueId(), pending); return;
                }
                homes(player).set(pending.home() + ".icon", material.name());
                saveData(); msg(player, "icon-changed"); openHomes(player);
            }
        });
    }

    private String nextHomeName(Player player) {
        int n = 1;
        while (homes(player).contains("home" + n)) n++;
        return "home" + n;
    }

    private void beginTeleport(Player player, String name) {
        Location target = homes(player).getLocation(name + ".location");
        if (target == null || target.getWorld() == null) {
            player.sendMessage(color("&cLokalizacja domu jest nieprawidlowa.")); return;
        }
        if (teleports.containsKey(player.getUniqueId())) teleports.get(player.getUniqueId()).cancelWithMessage(false);
        int seconds = Math.max(1, getConfig().getInt("settings.teleport-delay-seconds", 5));
        msg(player, "teleport-start", "%home%", name);
        TeleportTask task = new TeleportTask(player, target, name, seconds);
        teleports.put(player.getUniqueId(), task);
        task.runTaskTimer(this, 20L, 20L);
    }

    private final class TeleportTask extends BukkitRunnable {
        private final Player player;
        private final Location target;
        private final String home;
        private int remaining;
        private final Location start;
        private TeleportTask(Player player, Location target, String home, int seconds) {
            this.player = player; this.target = target.clone(); this.home = home; this.remaining = seconds; this.start = player.getLocation().clone();
        }
        @Override public void run() {
            if (!player.isOnline()) { cancelWithMessage(false); return; }
            if (--remaining <= 0) {
                teleports.remove(player.getUniqueId());
                cancel();
                player.teleportAsync(target).thenAccept(ok -> Bukkit.getScheduler().runTask(RainHomes.this, () -> {
                    if (ok && player.isOnline()) msg(player, "teleport-done", "%home%", home);
                }));
            }
        }
        private void cancelWithMessage(boolean notify) {
            teleports.remove(player.getUniqueId());
            cancel();
            if (notify && player.isOnline()) msg(player, "teleport-cancelled");
        }
        private boolean movedTo(Location now) {
            return now.getWorld() != start.getWorld() || now.getBlockX() != start.getBlockX() || now.getBlockY() != start.getBlockY() || now.getBlockZ() != start.getBlockZ();
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        TeleportTask task = teleports.get(event.getPlayer().getUniqueId());
        if (task != null && getConfig().getBoolean("settings.cancel-teleport-on-move", true) && task.movedTo(event.getTo())) task.cancelWithMessage(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        TeleportTask task = teleports.get(player.getUniqueId());
        if (task != null && getConfig().getBoolean("settings.cancel-teleport-on-damage", true)) task.cancelWithMessage(true);
    }

    private void msg(Player player, String key) { player.sendMessage(color(getConfig().getString("messages.prefix", "") + getConfig().getString("messages." + key, ""))); }
    private void msg(Player player, String key, String placeholder, String value) {
        String text = getConfig().getString("messages." + key, "").replace(placeholder, value);
        player.sendMessage(color(getConfig().getString("messages.prefix", "") + text));
    }
    private String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }

    private void saveData() {
        try { data.save(dataFile); }
        catch (IOException e) { getLogger().severe("Nie mozna zapisac homes.yml: " + e.getMessage()); }
    }
}
