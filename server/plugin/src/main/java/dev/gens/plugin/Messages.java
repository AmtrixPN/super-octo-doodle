package dev.gens.plugin;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

/** All player-facing text comes from messages.yml (MiniMessage). */
final class Messages {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final YamlConfiguration yaml;

    Messages(YamlConfiguration yaml) {
        this.yaml = yaml;
    }

    static TagResolver p(String key, Object value) {
        return Placeholder.parsed(key, String.valueOf(value));
    }

    /** Placeholder holding already-built MiniMessage (e.g. a coloured tier name). */
    static TagResolver c(String key, Component value) {
        return Placeholder.component(key, value);
    }

    Component raw(String key, TagResolver... resolvers) {
        String s = yaml.getString(key, "<red>missing message: " + key);
        return MM.deserialize(s, TagResolver.resolver(resolvers));
    }

    Component prefixed(String key, TagResolver... resolvers) {
        return MM.deserialize(yaml.getString("prefix", ""))
                .append(raw(key, resolvers));
    }

    void send(CommandSender to, String key, TagResolver... resolvers) {
        to.sendMessage(prefixed(key, resolvers));
    }

    static String mult(double m) {
        return String.format(Locale.ROOT, "%.2f", m);
    }

    static Component mm(String s) {
        return MM.deserialize(s);
    }
}
