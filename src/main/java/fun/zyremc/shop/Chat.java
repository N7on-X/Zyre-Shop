package fun.zyremc.shop;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;

final class Chat {
    private Chat() {}

    static String color(String text) {
        return text == null ? "" : ChatColor.translateAlternateColorCodes('&', text);
    }

    static List<String> color(List<String> lines) {
        List<String> result = new ArrayList<String>();
        if (lines != null) for (String line : lines) result.add(color(line));
        return result;
    }

    static String strip(String text) {
        String colored = color(text);
        String stripped = ChatColor.stripColor(colored);
        return stripped == null ? "" : stripped;
    }

    static String pretty(String raw) {
        String[] parts = raw.toLowerCase().replace('-', '_').split("_");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part.length() == 0) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }
}
