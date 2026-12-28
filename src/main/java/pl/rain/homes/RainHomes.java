package pl.rain.homes;

import io.papermc.paper.event.packet.UncheckedSignChangeEvent;
import io.papermc.paper.math.Position;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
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
    private static final int[] PICKER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43
    };

    private File dataFile;
    private org.bukkit.configuration.file.YamlConfiguration data;
    private final Map<UUID, TeleportTask> teleports = new HashMap<>();
    private final Map<UUID, PendingRename> pendingRenames = new HashMap<>();
    private final Map<UUID, PickerState> pickerStates = new HashMap<>();

    private enum MenuType { HOMES, EDIT, ICONS }
    private static final class MenuHolder implements InventoryHolder {
        private final MenuType type;
        private final String homeKey;
        private final int page;
        private Inventory inventory;
        private MenuHolder(MenuType type, String homeKey, int page) {
            this.type = type; this.homeKey = homeKey; this.page = page;
        }
        @Override public Inventory getInventory() { return inventory; }
    }
    private record PendingRename(String homeKey, Location fakeSign) {}
    private record PickerState(String homeKey, int page) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "homes.yml");
        if (!dataFile.exists()) {
            try { getDataFolder().mkdirs(); dataFile.createNewFile(); }
            catch (IOException e) { getLogger().severe("Nie mozna utworzyc homes.yml: " + e.getMessage()); }
        }
        data = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(dataFile);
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
        getLogger().info("RainHomes 1.1.0 wlaczony.");
    }

    @Override
    public void onDisable() {
        for (TeleportTask task : new ArrayList<>(teleports.values())) task.cancelWithMessage(false);
        saveData();
    }

    private String base(Player player) { return "players." + player.getUniqueId(); }
    private String homePath(Player player, String key) { return base(player) + "." + key; }
    private boolean hasHome(Player player, String key) {
        return data.contains(homePath(player, key) + ".location");
    }
    private String homeName(Player player, String key) {
        return data.getString(homePath(player, key) + ".name", key.replace("home", "Dom "));
    }
    private int maxHomes() { return Math.min(5, Math.max(1, getConfig().getInt("settings.max-homes", 5))); }

    private void openHomes(Player player) {
        MenuHolder holder = new MenuHolder(MenuType.HOMES, null, 0);
        Inventory inv = Bukkit.createInventory(holder, 45, Component.text("✦  WYBIERZ SWÓJ TELEPORT  ✦"));
        holder.inventory = inv;
        paintMainMenu(inv);
        for (int i = 0; i < HOME_SLOTS.length; i++) {
            String key = "home" + (i + 1);
            if (hasHome(player, key)) {
                Material icon = Material.matchMaterial(data.getString(homePath(player, key) + ".icon", "WHITE_BED"));
                if (icon == null || !icon.isItem()) icon = Material.WHITE_BED;
                inv.setItem(HOME_SLOTS[i], item(icon,
                        "§b✦ §f" + homeName(player, key),
                        List.of("§8━━━━━━━━━━━━━━━━", "§aLEWY KLIK §7» §fTeleportuj do domu",
                                "§ePRAWY KLIK §7» §fUstawienia domu", "§8Slot §7#" + (i + 1))));
            } else {
                inv.setItem(HOME_SLOTS[i], item(Material.WHITE_BED,
                        "§7✧ §fWolny slot §8#" + (i + 1),
                        List.of("§8━━━━━━━━━━━━━━━━", "§aLEWY KLIK §7» §fUtwórz tutaj dom",
                                "§7Dom zapisze Twoją aktualną pozycję.", "§8Nie musisz zajmować wcześniejszych slotów.")));
            }
        }
        inv.setItem(40, item(Material.NETHER_STAR, "§b✦ §fRAIN HOMES",
                List.of("§7Twoje prywatne punkty teleportacji", "§7Zajęte sloty: §b" + countHomes(player) + "§8/§b" + maxHomes())));
        player.openInventory(inv);
    }

    private void paintMainMenu(Inventory inv) {
        for (int i = 0; i < 45; i++) {
            boolean edge = i < 9 || i >= 36 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, item(edge ? Material.CYAN_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                    "§r ", List.of()));
        }
        inv.setItem(4, item(Material.AMETHYST_SHARD, "§b✦ §fRAIN HOMES §b✦",
                List.of("§7Wybierz jeden z pięciu slotów poniżej.")));
        inv.setItem(36, item(Material.LIGHT_BLUE_STAINED_GLASS_PANE, "§r ", List.of()));
        inv.setItem(44, item(Material.LIGHT_BLUE_STAINED_GLASS_PANE, "§r ", List.of()));
    }

    private void openEdit(Player player, String key) {
        MenuHolder holder = new MenuHolder(MenuType.EDIT, key, 0);
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("✦  EDYCJA: " + homeName(player, key)));
        holder.inventory = inv;
        for (int i = 0; i < 27; i++) inv.setItem(i, item(
                i < 9 || i >= 18 || i % 9 == 0 || i % 9 == 8 ? Material.CYAN_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                "§r ", List.of()));
        inv.setItem(11, item(Material.OAK_SIGN, "§e✎ §fZmień nazwę",
                List.of("§7Otworzy się edytor tabliczki", "§7Minecrafta — wpisz nazwę i zatwierdź.")));
        inv.setItem(13, item(Material.ITEM_FRAME, "§b▣ §fZmień ikonę",
                List.of("§7Otworzy się katalog bloków", "§7i przedmiotów Minecrafta.")));
        inv.setItem(15, item(Material.TNT, "§c✖ §fUsuń dom",
                List.of("§7Usuwa ten punkt teleportacji.")));
        inv.setItem(22, item(Material.ARROW, "§7← Powrót", List.of("§7Wróć do listy domów.")));
        player.openInventory(inv);
    }

    private void openIconPicker(Player player, String key, int page) {
        List<Material> materials = Arrays.stream(Material.values())
                .filter(Material::isItem).filter(m -> !m.isAir())
                .sorted(Comparator.comparing(Material::name)).toList();
        int maxPage = Math.max(0, (materials.size() - 1) / PICKER_SLOTS.length);
        int safePage = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder(MenuType.ICONS, key, safePage);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("▣  WYBIERZ IKONĘ  •  " + (safePage + 1) + "/" + (maxPage + 1)));
        holder.inventory = inv;
        for (int i = 0; i < 54; i++) {
            boolean edge = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, item(edge ? Material.CYAN_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE, "§r ", List.of()));
        }
        int start = safePage * PICKER_SLOTS.length;
        for (int i = 0; i < PICKER_SLOTS.length && start + i < materials.size(); i++) {
            Material material = materials.get(start + i);
            inv.setItem(PICKER_SLOTS[i], item(material, "§b" + pretty(material.name()),
                    List.of("§7Kliknij, aby ustawić tę ikonę.", "§8" + material.name())));
        }
        inv.setItem(45, item(Material.ARROW, "§e← Poprzednia strona", List.of()));
        inv.setItem(49, item(Material.BARRIER, "§cPowrót", List.of("§7Wróć do edycji domu.")));
        inv.setItem(53, item(Material.ARROW, "§eNastępna strona →", List.of()));
        inv.setItem(4, item(Material.COMPASS, "§bKatalog przedmiotów",
                List.of("§7Wszystkie dostępne bloki i przedmioty", "§7Minecrafta na kolejnych stronach.")));
        player.openInventory(inv);
    }

    private String pretty(String input) {
        String[] parts = input.toLowerCase(Locale.ROOT).split("_");
        StringJoiner joiner = new StringJoiner(" ");
        for (String part : parts) joiner.add(part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1));
        return joiner.toString();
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
                String key = "home" + (i + 1);
                if (hasHome(player, key)) {
                    if (event.isRightClick()) openEdit(player, key);
                    else if (event.isLeftClick()) beginTeleport(player, key);
                } else if (event.isLeftClick()) {
                    if (i + 1 > maxHomes()) {
                        msg(player, "limit", "%limit%", String.valueOf(maxHomes()));
                        return;
                    }
                    String path = homePath(player, key);
                    data.set(path + ".location", player.getLocation());
                    data.set(path + ".icon", "WHITE_BED");
                    data.set(path + ".name", "Dom " + (i + 1));
                    saveData();
                    msg(player, "created", "%home%", homeName(player, key));
                    openHomes(player);
                }
                return;
            }
        } else if (holder.type == MenuType.EDIT) {
            if (slot == 22) { openHomes(player); return; }
            if (slot == 11) { openRenameSign(player, holder.homeKey); return; }
            if (slot == 13) { openIconPicker(player, holder.homeKey, 0); return; }
            if (slot == 15) {
                data.set(homePath(player, holder.homeKey), null);
                saveData();
                msg(player, "deleted", "%home%", holder.homeKey);
                openHomes(player);
            }
        } else if (holder.type == MenuType.ICONS) {
            if (slot == 49) { openEdit(player, holder.homeKey); return; }
            if (slot == 45) { openIconPicker(player, holder.homeKey, holder.page - 1); return; }
            if (slot == 53) { openIconPicker(player, holder.homeKey, holder.page + 1); return; }
            for (int i = 0; i < PICKER_SLOTS.length; i++) {
                if (PICKER_SLOTS[i] != slot) continue;
                ItemStack selected = event.getCurrentItem();
                if (selected == null || selected.getType().isAir()) return;
                data.set(homePath(player, holder.homeKey) + ".icon", selected.getType().name());
                saveData();
                msg(player, "icon-changed");
                openEdit(player, holder.homeKey);
                return;
            }
        }
    }

    private void openRenameSign(Player player, String key) {
        Location sign = player.getLocation().getBlock().getLocation().add(0, 2, 0);
        pendingRenames.put(player.getUniqueId(), new PendingRename(key, sign));
        player.closeInventory();
        player.sendBlockChange(sign, Material.OAK_SIGN.createBlockData());
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && pendingRenames.containsKey(player.getUniqueId())) {
                player.openVirtualSign(Position.block(sign.getBlockX(), sign.getBlockY(), sign.getBlockZ()),
                        org.bukkit.block.sign.Side.FRONT);
            }
        }, 2L);
    }

    @EventHandler
    public void onVirtualSign(UncheckedSignChangeEvent event) {
        Player player = event.getPlayer();
        PendingRename pending = pendingRenames.get(player.getUniqueId());
        if (pending == null) return;
        Location expected = pending.fakeSign();
        var edited = event.getEditedBlockPosition();
        if (edited.blockX() != expected.getBlockX() || edited.blockY() != expected.getBlockY()
                || edited.blockZ() != expected.getBlockZ()) return;
        pendingRenames.remove(player.getUniqueId());
        event.setCancelled(true);
        String raw = event.lines().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .map(String::trim).filter(s -> !s.isEmpty())
                .reduce((a, b) -> a + " " + b).orElse("").trim();
        Location fakeSign = pending.fakeSign();
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline()) player.sendBlockChange(fakeSign, fakeSign.getBlock().getBlockData());
            if (raw.isBlank() || raw.length() > 32 || raw.contains(".")) {
                msg(player, "invalid-name");
                openEdit(player, pending.homeKey());
                return;
            }
            data.set(homePath(player, pending.homeKey()) + ".name", raw);
            saveData();
            msg(player, "renamed", "%home%", raw);
            openHomes(player);
        });
    }

    private void beginTeleport(Player player, String key) {
        Location target = data.getLocation(homePath(player, key) + ".location");
        if (target == null || target.getWorld() == null) {
            player.sendMessage(color("&cLokalizacja domu jest nieprawidłowa."));
            return;
        }
        TeleportTask old = teleports.remove(player.getUniqueId());
        if (old != null) old.cancelWithMessage(false);
        int seconds = Math.max(1, getConfig().getInt("settings.teleport-delay-seconds", 5));
        msg(player, "teleport-start", "%home%", homeName(player, key));
        TeleportTask task = new TeleportTask(player, target, key, seconds);
        teleports.put(player.getUniqueId(), task);
        task.runTaskTimer(this, 20L, 20L);
    }

    private final class TeleportTask extends BukkitRunnable {
        private final Player player;
        private final Location target;
        private final String key;
        private final Location start;
        private int remaining;
        private TeleportTask(Player player, Location target, String key, int seconds) {
            this.player = player; this.target = target.clone(); this.key = key;
            this.start = player.getLocation().clone(); this.remaining = seconds;
        }
        @Override public void run() {
            if (!player.isOnline()) { cancelWithMessage(false); return; }
            if (--remaining <= 0) {
                teleports.remove(player.getUniqueId());
                cancel();
                player.teleportAsync(target).thenAccept(ok -> Bukkit.getScheduler().runTask(RainHomes.this, () -> {
                    if (ok && player.isOnline()) msg(player, "teleport-done", "%home%", homeName(player, key));
                }));
            }
        }
        private void cancelWithMessage(boolean notify) {
            teleports.remove(player.getUniqueId());
            cancel();
            if (notify && player.isOnline()) msg(player, "teleport-cancelled");
        }
        private boolean movedTo(Location now) {
            return now.getWorld() != start.getWorld()
                    || Math.abs(now.getX() - start.getX()) > 0.01
                    || Math.abs(now.getY() - start.getY()) > 0.01
                    || Math.abs(now.getZ() - start.getZ()) > 0.01;
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        TeleportTask task = teleports.get(event.getPlayer().getUniqueId());
        if (task != null && getConfig().getBoolean("settings.cancel-teleport-on-move", true)
                && event.getTo() != null && task.movedTo(event.getTo())) task.cancelWithMessage(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        TeleportTask task = teleports.get(player.getUniqueId());
        if (task != null && getConfig().getBoolean("settings.cancel-teleport-on-damage", true))
            task.cancelWithMessage(true);
    }

    private int countHomes(Player player) {
        int count = 0;
        for (int i = 1; i <= 5; i++) if (hasHome(player, "home" + i)) count++;
        return count;
    }

    private void msg(Player player, String key) {
        player.sendMessage(color(getConfig().getString("messages.prefix", "")
                + getConfig().getString("messages." + key, "")));
    }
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
