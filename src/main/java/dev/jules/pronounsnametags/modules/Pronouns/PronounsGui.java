package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.gui.Gui;
import dev.jules.pronounsnametags.utils.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class PronounsGui extends Gui {

    private static final List<Integer> DEFAULT_CONTENT_SLOTS = List.of(
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43);

    private final Pronouns module;
    private final Player viewer;
    private final NamespacedKey buttonKey;
    private final List<Integer> contentSlots;
    private final List<Map<Integer, PronounOption>> pages;
    private final int previousSlot;
    private final int nextSlot;
    private final int removeSlot;
    private final int closeSlot;
    private final int infoSlot;
    private final int customSlot;

    private int page;

    PronounsGui(Pronouns module, Player viewer) {
        super(rows(module.config()), Text.parse(module.plugin().theme(
                module.config().getString("gui.title", "&#C084FC&lChoose your pronouns"))));
        this.module = module;
        this.viewer = viewer;
        this.buttonKey = new NamespacedKey(module.plugin(), "gui-button");
        FileConfiguration config = module.config();
        int size = getInventory().getSize();
        this.previousSlot = slot(config, "gui.slots.previous", 45, size);
        this.nextSlot = slot(config, "gui.slots.next", 53, size);
        this.removeSlot = slot(config, "gui.slots.remove", 47, size);
        this.closeSlot = slot(config, "gui.slots.close", 49, size);
        this.infoSlot = slot(config, "gui.slots.info", 51, size);
        this.customSlot = slot(config, "gui.slots.custom", 50, size);
        this.contentSlots = contentSlots(config, size);
        this.pages = layout(module.visibleOptions(viewer));
        render();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        Inventory clicked = event.getClickedInventory();
        if (clicked == null || clicked.getHolder(false) != this || !(event.getWhoClicked() instanceof Player player)
                || !module.isRunning() || !module.tryClick(player.getUniqueId())) {
            return;
        }
        int slot = event.getSlot();
        PronounOption option = pages.get(page).get(slot);
        if (option != null) {
            choose(player, option);
        } else if (slot == removeSlot) {
            remove(player);
        } else if (slot == customSlot && canUseCustom(player)) {
            custom(player);
        } else if (slot == closeSlot) {
            module.scheduler().runForLater(player, player::closeInventory, 1L);
        } else if (slot == previousSlot && page > 0) {
            page--;
            module.playSound(player, "sounds.page");
            render();
        } else if (slot == nextSlot && page + 1 < pages.size()) {
            page++;
            module.playSound(player, "sounds.page");
            render();
        }
    }

    private void choose(Player player, PronounOption option) {
        PronounOption current = module.selected(player.getUniqueId());
        if (current != null && current.id().equals(option.id())) {
            module.send(player, "messages.already-selected",
                    "%prefix% %primary%You already use %color%%pronouns%%primary%.",
                    "%color%", option.legacyColor(), "%pronouns%", option.display());
            return;
        }
        if (!option.visibleTo(player)) {
            return;
        }
        module.select(player.getUniqueId(), option);
        module.send(player, "messages.selected", "%prefix% %primary%Your pronouns are now %color%%pronouns%%primary%.",
                "%color%", option.legacyColor(), "%pronouns%", option.display());
        module.playSound(player, "sounds.select");
        render();
    }

    private void remove(Player player) {
        if (module.selected(player.getUniqueId()) == null) {
            module.send(player, "messages.nothing-to-remove", "%prefix% &cYou have no pronouns selected.");
            module.playSound(player, "sounds.denied");
            return;
        }
        module.select(player.getUniqueId(), null);
        module.send(player, "messages.removed", "%prefix% %primary%Your pronouns were removed.");
        module.playSound(player, "sounds.remove");
        render();
    }

    private boolean canUseCustom(Player player) {
        return module.customEnabled() && player.hasPermission("pronounsnametags.custom");
    }

    private void custom(Player player) {
        module.scheduler().runForLater(player, () -> {
            player.closeInventory();
            module.promptCustom(player);
        }, 1L);
    }

    private void render() {
        Inventory inventory = getInventory();
        inventory.clear();
        FileConfiguration config = module.config();
        PronounOption selected = module.selected(viewer.getUniqueId());
        for (Map.Entry<Integer, PronounOption> entry : pages.get(page).entrySet()) {
            inventory.setItem(entry.getKey(), optionItem(config, entry.getValue(), selected));
        }
        String pageText = Integer.toString(page + 1);
        String pagesText = Integer.toString(pages.size());
        if (page > 0) {
            place(previousSlot, button(config, "gui.items.previous", Material.ARROW, "&fPrevious page",
                    "previous", pageText, pagesText));
        }
        if (page + 1 < pages.size()) {
            place(nextSlot, button(config, "gui.items.next", Material.ARROW, "&fNext page", "next",
                    pageText, pagesText));
        }
        place(removeSlot, selected == null
                ? button(config, "gui.items.remove-disabled", Material.GRAY_DYE, "&8Remove pronouns", "remove",
                pageText, pagesText)
                : button(config, "gui.items.remove", Material.BARRIER, "&cRemove pronouns", "remove",
                pageText, pagesText));
        place(closeSlot, button(config, "gui.items.close", Material.DARK_OAK_DOOR, "&cClose", "close",
                pageText, pagesText));
        place(infoSlot, infoItem(config, selected));
        if (canUseCustom(viewer)) {
            place(customSlot, button(config, "gui.items.custom", Material.NAME_TAG, "&#C084FC&lCustom pronouns",
                    "custom", pageText, pagesText));
        }
        ConfigurationSection filler = config.getConfigurationSection("gui.items.filler");
        if (filler != null && filler.getBoolean("enabled", true)) {
            ItemStack fillerItem = button(config, "gui.items.filler", Material.GRAY_STAINED_GLASS_PANE, " ",
                    "filler", pageText, pagesText);
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (inventory.getItem(slot) == null) {
                    inventory.setItem(slot, fillerItem.clone());
                }
            }
        }
    }

    private void place(int slot, ItemStack item) {
        if (slot >= 0 && slot < getInventory().getSize() && !contentSlots.contains(slot)) {
            getInventory().setItem(slot, item);
        }
    }

    private ItemStack optionItem(FileConfiguration config, PronounOption option, PronounOption selected) {
        boolean active = selected != null && selected.id().equals(option.id());
        ItemStack item = module.heads().head(option);
        String marker = active ? config.getString("gui.items.option.selected-marker", " &8- &aSelected") : "";
        String name = config.getString("gui.items.option.name", "%color%&l%pronouns%%marker%");
        String status = active
                ? config.getString("gui.items.option.status-selected", "&aThese are your pronouns.")
                : config.getString("gui.items.option.status-unselected", "&eClick to select");
        List<String> template = config.getStringList("gui.items.option.lore");
        if (template.isEmpty()) {
            template = List.of("%lore%", "", "%status%");
        }
        List<String> lore = new ArrayList<>();
        for (String line : template) {
            if (line.contains("%lore%")) {
                for (String optionLine : option.lore()) {
                    lore.add(line.replace("%lore%", optionLine));
                }
                continue;
            }
            lore.add(line.replace("%status%", status));
        }
        String resolvedName = name.replace("%color%", option.legacyColor())
                .replace("%pronouns%", option.display()).replace("%marker%", marker);
        item.editMeta(meta -> {
            meta.displayName(Text.display(module.plugin().theme(resolvedName)));
            meta.lore(Text.lore(themed(lore)));
            meta.setEnchantmentGlintOverride(active ? Boolean.TRUE : null);
            meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, "option:" + option.id());
        });
        return item;
    }

    private ItemStack infoItem(FileConfiguration config, PronounOption selected) {
        String current = selected == null
                ? config.getString("gui.items.info.none", "&7None")
                : selected.legacyColor() + selected.display();
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        String name = config.getString("gui.items.info.name", "&fYour pronouns");
        List<String> lore = new ArrayList<>();
        for (String line : config.getStringList("gui.items.info.lore")) {
            lore.add(line.replace("%current%", current).replace("%player%", viewer.getName()));
        }
        item.editMeta(SkullMeta.class, meta -> {
            meta.setOwningPlayer(viewer);
            meta.displayName(Text.display(module.plugin().theme(name)));
            meta.lore(Text.lore(themed(lore)));
            meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, "info");
        });
        return item;
    }

    private ItemStack button(FileConfiguration config, String path, Material fallbackMaterial, String fallbackName,
                             String id, String pageText, String pagesText) {
        Material material = Material.matchMaterial(config.getString(path + ".material", fallbackMaterial.name()));
        if (material == null || !material.isItem() || material.isAir()) {
            material = fallbackMaterial;
        }
        ItemStack item = new ItemStack(material);
        String name = config.getString(path + ".name", fallbackName);
        List<String> lore = new ArrayList<>();
        for (String line : config.getStringList(path + ".lore")) {
            lore.add(line.replace("%page%", pageText).replace("%pages%", pagesText));
        }
        item.editMeta(meta -> {
            meta.displayName(Text.display(module.plugin().theme(name)));
            meta.lore(Text.lore(themed(lore)));
            meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, id);
        });
        return item;
    }

    private List<String> themed(List<String> lines) {
        List<String> themed = new ArrayList<>(lines.size());
        for (String line : lines) {
            themed.add(module.plugin().theme(line));
        }
        return themed;
    }

    private List<Map<Integer, PronounOption>> layout(List<PronounOption> visible) {
        List<Map<Integer, PronounOption>> laidOut = new ArrayList<>();
        Map<Integer, PronounOption> first = new HashMap<>();
        laidOut.add(first);
        List<PronounOption> flowing = new ArrayList<>();
        for (PronounOption option : visible) {
            if (contentSlots.contains(option.slot()) && !first.containsKey(option.slot())) {
                first.put(option.slot(), option);
            } else {
                flowing.add(option);
            }
        }
        int pageIndex = 0;
        int slotIndex = 0;
        for (PronounOption option : flowing) {
            while (true) {
                if (pageIndex == laidOut.size()) {
                    laidOut.add(new HashMap<>());
                }
                Map<Integer, PronounOption> current = laidOut.get(pageIndex);
                if (slotIndex >= contentSlots.size()) {
                    pageIndex++;
                    slotIndex = 0;
                    continue;
                }
                int slot = contentSlots.get(slotIndex++);
                if (!current.containsKey(slot)) {
                    current.put(slot, option);
                    break;
                }
            }
        }
        return laidOut;
    }

    private static int rows(FileConfiguration config) {
        return Math.clamp(config.getInt("gui.rows", 6), 2, 6);
    }

    private static int slot(FileConfiguration config, String path, int fallback, int size) {
        int value = config.getInt(path, fallback);
        return value >= 0 && value < size ? value : -1;
    }

    private static List<Integer> contentSlots(FileConfiguration config, int size) {
        List<Integer> configured = config.getIntegerList("gui.content-slots");
        Set<Integer> valid = new LinkedHashSet<>();
        for (Integer slot : configured.isEmpty() ? DEFAULT_CONTENT_SLOTS : configured) {
            if (slot != null && slot >= 0 && slot < size) {
                valid.add(slot);
            }
        }
        if (valid.isEmpty()) {
            for (int slot = 0; slot < size - 9; slot++) {
                valid.add(slot);
            }
        }
        return List.copyOf(valid);
    }
}
