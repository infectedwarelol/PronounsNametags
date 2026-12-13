package dev.jules.pronounsnametags.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public abstract class Gui implements InventoryHolder {

    private final int size;
    private final Component title;

    private Inventory inventory;

    protected Gui(int rows, Component title) {
        this.size = Math.clamp(rows, 1, 6) * 9;
        this.title = title;
    }

    @Override
    public final @NotNull Inventory getInventory() {
        if (inventory == null) {
            inventory = Bukkit.createInventory(this, size, title);
        }
        return inventory;
    }

    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
    }

    public void onDrag(InventoryDragEvent event) {
        event.setCancelled(true);
    }

    public void open(HumanEntity viewer) {
        viewer.openInventory(getInventory());
    }
}
