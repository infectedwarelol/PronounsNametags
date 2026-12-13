package dev.jules.pronounsnametags.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.ArrayList;
import java.util.List;

public final class Text {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String NEW_LINE_TOKEN = "%nl%";
    private static final String NEW_LINE = "\n";

    private Text() {
    }

    public static Component parse(String input, String... replacements) {
        if (isBlank(input)) {
            return Component.empty();
        }
        String value = input;
        for (int index = 0; index + 1 < replacements.length; index += 2) {
            String replacement = replacements[index + 1] == null ? "" : replacements[index + 1];
            value = value.replace(replacements[index], MINI_MESSAGE.escapeTags(replacement));
        }
        if (value.contains(NEW_LINE_TOKEN)) {
            value = value.replace(NEW_LINE_TOKEN, NEW_LINE);
        }
        return MINI_MESSAGE.deserialize(LegacyColors.toMiniMessage(value));
    }

    public static Component format(String template, TagResolver... resolvers) {
        if (isBlank(template)) {
            return Component.empty();
        }
        return MINI_MESSAGE.deserialize(LegacyColors.toMiniMessage(template), resolvers);
    }

    public static Component display(String input) {
        return parse(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> lore(List<String> lines) {
        List<Component> components = new ArrayList<>(lines.size());
        for (String line : lines) {
            components.add(display(line));
        }
        return components;
    }

    public static boolean isBlank(String input) {
        return input == null || input.isBlank();
    }
}
