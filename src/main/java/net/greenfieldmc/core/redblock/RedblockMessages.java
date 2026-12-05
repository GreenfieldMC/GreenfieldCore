package net.greenfieldmc.core.redblock;

import com.njdaeger.pdk.utils.TriFunction;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblock;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import static net.greenfieldmc.core.ComponentUtils.moduleMessage;

public class RedblockMessages {

    public static final TextComponent MODULE = moduleMessage("RedBlock");

    // Error messages
    public static final Function<String, String> ERROR_REDBLOCK_NOT_FOUND = (type) -> "No " + type + " RedBlock found.";
    public static final BiFunction<String, Integer, String> ERROR_REDBLOCK_NOT_FOUND_RADIUS = (type, radius) -> "No " + type + " RedBlock found within a radius of " + radius + " blocks.";
    public static final BiFunction<String, String, String> ERROR_REDBLOCK_NOT_FOUND_KEY = (type, id) -> "No " + type + " RedBlock found with key " + id + ".";
    public static final TextComponent ERROR_NO_RESULTS_TO_DISPLAY = Component.text("There are no results to display.", NamedTextColor.RED);

    public static final Function<String, String> ERROR_REDBLOCK_NOT_GENERATED = (errorMessage) -> "Could not generate RedBlock: " + errorMessage;
    public static final Function<String, String> ERROR_WORLD_NOT_MAPPED = (worldName) -> "World " + worldName + " is not mapped to a RedBlock project.";
    public static final Function<String, String> ERROR_PROJECT_WORLD_NOT_LOADED = (redblockKey) -> "No loaded world is mapped to the project of RedBlock " + redblockKey + ".";
    public static final BiFunction<String, List<String>, String> ERROR_EDIT_PARTIALLY_SAVED = (redblockKey, errors) -> "Some changes to RedBlock " + redblockKey + " could not be saved: " + String.join("; ", errors);
    public static final String ERROR_GOTO_CONFLICTING_FLAGS = "You cannot use -key and -nearest flags simultaneously.";
    public static final Function<String, String> ERROR_REDBLOCK_NOT_PLACED = (redblockKey) -> "Failed to place RedBlock " + redblockKey + " in the world.";
    public static final Function<String, String> ERROR_REDBLOCK_NOT_REMOVED = (redblockKey) -> "Failed to remove RedBlock " + redblockKey + " from the world.";
    public static final Function<String, String> ERROR_REDBLOCK_NO_ASSIGNEES = (redblockKey) -> "Nobody is assigned to RedBlock " + redblockKey + ".";
    public static final String ERROR_OUTBOX_DISABLED = "Outbox notifications are disabled.";
    // All other messages
    public static final Function<String, TextComponent> REDBLOCK_CREATED_NEW = id -> MODULE.append(Component.text("Created RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_DENIED_NEW = id -> MODULE.append(Component.text("Denied RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_APPROVED_NEW = id -> MODULE.append(Component.text("Approved RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_COMPLETED_NEW = id -> MODULE.append(Component.text("Completed RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_DELETED_NEW = id -> MODULE.append(Component.text("Deleted RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_EDITED_NEW = id -> MODULE.append(Component.text("Edited RedBlock " + id, NamedTextColor.GRAY));
    public static final Function<String, TextComponent> REDBLOCK_GOTO_NEW = id -> MODULE.append(Component.text("Teleported to RedBlock " + id, NamedTextColor.GRAY));
    public static final BiFunction<String, Integer, TextComponent> REDBLOCK_NOTIFIED_NEW = (id, count) -> MODULE.append(Component.text("Notified " + count + (count == 1 ? " user" : " users") + " assigned to RedBlock " + id + " on Discord", NamedTextColor.GRAY));
    public static final Function<Integer, TextComponent> REDBLOCK_USERS_NOTIFIED_NEW = count -> MODULE.append(Component.text("Sent " + count + (count == 1 ? " user" : " users") + " their incomplete RedBlocks on Discord", NamedTextColor.GRAY));

    public static final Function<Integer, TextComponent> REDBLOCK_JOIN_NOTIFICATION = count -> MODULE.append(Component.text("You have ", NamedTextColor.GRAY))
            .append(Component.text(count, NamedTextColor.LIGHT_PURPLE))
            .append(Component.text(" RedBlocks assigned to you. ", NamedTextColor.GRAY))
            .append(Component.text("\n[Click this to view them]", NamedTextColor.LIGHT_PURPLE, TextDecoration.UNDERLINED).clickEvent(ClickEvent.runCommand("/rbl -mine -status incomplete")));

    // Redblock sign messages
    public static final TextComponent[] SIGN_CLICK_THIS_IF_COMPLETED = new TextComponent[] {
            null,
            Component.text("[CLICK THIS]", NamedTextColor.DARK_BLUE, TextDecoration.BOLD, TextDecoration.UNDERLINED),
            Component.text("[IF COMPLETED]", NamedTextColor.DARK_BLUE, TextDecoration.BOLD, TextDecoration.UNDERLINED),
            null
    };
    public static final TextComponent[] SIGN_CLICK_TO_APPROVE_OR_DENY = new TextComponent[] {
            Component.text("Left click this to", NamedTextColor.GRAY),
            Component.text("[APPROVE]", NamedTextColor.GREEN, TextDecoration.BOLD, TextDecoration.UNDERLINED),
            Component.text("Right click this to", NamedTextColor.GRAY),
            Component.text("[DENY]", NamedTextColor.RED, TextDecoration.BOLD, TextDecoration.UNDERLINED)
    };
}
