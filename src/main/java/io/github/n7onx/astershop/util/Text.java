package io.github.n7onx.astershop.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.List;
import java.util.Locale;

/**
 * Turns config text into components. MiniMessage tags, {@code &a} codes and {@code &#rrggbb} all work, and
 * placeholders can be written {@code %name%}, {@code {name}} or {@code <name>}.
 *
 * <p>Placeholder values are inserted as components, never parsed, so a player name or chat message
 * can't smuggle in click events or colours.
 */
public final class Text {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final String CODES = "0123456789abcdefklmnor";
    private static final String[] TAGS = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
            "obfuscated", "bold", "strikethrough", "underlined", "italic", "reset"};

    private Text() {}

    /** @param pairs name, value, name, value... Values may be components or anything with a toString. */
    public static Component of(String template, Object... pairs) {
        if (template == null || template.isEmpty()) return Component.empty();
        String text = template;
        TagResolver.Builder resolver = TagResolver.builder();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String name = pairs[i].toString().toLowerCase(Locale.ROOT);
            Object value = pairs[i + 1];
            text = text.replace("%" + name + "%", "<" + name + ">").replace("{" + name + "}", "<" + name + ">");
            resolver.resolver(Placeholder.component(name,
                    value instanceof Component component ? component : Component.text(String.valueOf(value))));
        }
        return MINI.deserialize(legacyToTags(text), resolver.build());
    }

    /** Same as {@link #of} without the italics Minecraft puts on custom item names. */
    public static Component item(String template, Object... pairs) {
        return of(template, pairs).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> items(List<String> lines, Object... pairs) {
        return lines.stream().map(line -> item(line, pairs)).toList();
    }

    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String plain(String template) {
        return plain(of(template));
    }

    static String legacyToTags(String in) {
        if (in.indexOf('&') < 0 && in.indexOf('\u00a7') < 0) return in;
        StringBuilder out = new StringBuilder(in.length() + 32);
        for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);
            if ((c == '&' || c == '\u00a7') && i + 1 < in.length()) {
                char next = Character.toLowerCase(in.charAt(i + 1));
                if (next == '#' && i + 8 <= in.length() && in.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    out.append("<reset><#").append(in, i + 2, i + 8).append('>');
                    i += 7;
                    continue;
                }
                int code = CODES.indexOf(next);
                if (code >= 0) {
                    // A legacy colour also clears bold and friends.
                    if (code < 16) out.append("<reset>");
                    out.append('<').append(TAGS[code]).append('>');
                    i++;
                    continue;
                }
            }
            if (c != '\u00a7') out.append(c);
        }
        return out.toString();
    }
}
