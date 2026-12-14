package net.dvmn2.dsitplugin;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Localised messages (MiniMessage). Texts are in code on purpose; see README. */
public final class Lang {

    /** Message keys. */
    public enum Key {
        ONLY_PLAYERS,
        NO_PERMISSION,
        RELOADED,
        RELOAD_CANCELLED,
        ERROR_NOT_NOW,
        ERROR_WORLD,
        ERROR_LOCATION,
        ERROR_OCCUPIED,
        ERROR_FAILED,
        ERROR_COMMAND_BLOCKED,
        ERROR_FEATURE_DISABLED,
        ERROR_NO_TARGETS,
        ERROR_POSES_UNAVAILABLE,
        HINT_GET_UP,
        TOGGLE_SIT_ON,
        TOGGLE_SIT_OFF,
        TOGGLE_PLAYERSIT_ON,
        TOGGLE_PLAYERSIT_OFF,
        TOGGLE_CRAWL_ON,
        TOGGLE_CRAWL_OFF,
        TOGGLE_OTHER,
        FEATURE_SIT,
        FEATURE_PLAYERSIT,
        FEATURE_CRAWL,
        STATE_ON,
        STATE_OFF,
        GRAB_DONE,
        GRAB_FAILED,
        GRAB_RELEASED,
        GRAB_NOT_HELD
    }

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Map<Key, String> RU = new EnumMap<>(Key.class);
    private static final Map<Key, String> EN = new EnumMap<>(Key.class);
    private static volatile String language = "auto";

    static {
        put(Key.ONLY_PLAYERS, "<red>Эта команда доступна только игрокам.", "<red>This command is for players only.");
        put(Key.NO_PERMISSION, "<red>Недостаточно прав.", "<red>You do not have permission.");
        put(Key.RELOADED, "<green>Конфигурация перезагружена.", "<green>Configuration reloaded.");
        put(Key.RELOAD_CANCELLED, "<red>Перезагрузка отменена другим плагином.",
                "<red>The reload was cancelled by another plugin.");
        put(Key.ERROR_NOT_NOW, "<red>Сейчас это невозможно.", "<red>You cannot do that right now.");
        put(Key.ERROR_WORLD, "<red>В этом мире это отключено.", "<red>This is disabled in this world.");
        put(Key.ERROR_LOCATION, "<red>Здесь это невозможно.", "<red>You cannot do that here.");
        put(Key.ERROR_OCCUPIED, "<red>Это место уже занято.", "<red>This spot is already taken.");
        put(Key.ERROR_FAILED, "<red>Не удалось. Попробуйте ещё раз.", "<red>That did not work. Try again.");
        put(Key.ERROR_COMMAND_BLOCKED, "<red>Эту команду нельзя использовать, пока вы сидите.",
                "<red>You cannot use this command while sitting.");
        put(Key.ERROR_FEATURE_DISABLED, "<red>Эта функция отключена на сервере.",
                "<red>This feature is disabled on the server.");
        put(Key.ERROR_NO_TARGETS, "<red>Игроки не найдены.", "<red>No players found.");
        put(Key.ERROR_POSES_UNAVAILABLE, "<red>Позы недоступны: на сервере не установлен PacketEvents.",
                "<red>Poses are unavailable: PacketEvents is not installed.");
        put(Key.HINT_GET_UP, "<gray>Нажмите <gold><key:key.sneak></gold>, чтобы встать.",
                "<gray>Press <gold><key:key.sneak></gold> to get up.");
        put(Key.TOGGLE_SIT_ON, "<green>Посадка на блоки включена.", "<green>Sitting on blocks is on.");
        put(Key.TOGGLE_SIT_OFF, "<yellow>Посадка на блоки выключена.", "<yellow>Sitting on blocks is off.");
        put(Key.TOGGLE_PLAYERSIT_ON, "<green>Посадка на игроков включена.", "<green>Sitting on players is on.");
        put(Key.TOGGLE_PLAYERSIT_OFF, "<yellow>Посадка на игроков выключена.", "<yellow>Sitting on players is off.");
        put(Key.TOGGLE_CRAWL_ON, "<green>Автоползание включено.", "<green>Automatic crawling is on.");
        put(Key.TOGGLE_CRAWL_OFF, "<yellow>Автоползание выключено.", "<yellow>Automatic crawling is off.");
        put(Key.TOGGLE_OTHER, "<green>Переключатель <feature> для <player>: <state>.",
                "<green>Switch <feature> for <player>: <state>.");
        put(Key.FEATURE_SIT, "посадка на блоки", "sitting on blocks");
        put(Key.FEATURE_PLAYERSIT, "посадка на игроков", "sitting on players");
        put(Key.FEATURE_CRAWL, "автоползание", "automatic crawling");
        put(Key.STATE_ON, "включена", "on");
        put(Key.STATE_OFF, "выключена", "off");
        put(Key.GRAB_DONE, "<green>Игрок <player> удерживается в позе <pose>.",
                "<green><player> is held in the <pose> pose.");
        put(Key.GRAB_FAILED, "<red>Не удалось схватить игрока <player>.", "<red>Could not grab <player>.");
        put(Key.GRAB_RELEASED, "<green>Игрок <player> отпущен.", "<green><player> was released.");
        put(Key.GRAB_NOT_HELD, "<yellow>Игрок <player> не удерживается.", "<yellow><player> is not grabbed.");
        verify();
    }

    private Lang() {
    }

    /** Sets the configured language: ru, en or auto (client locale, English fallback). */
    public static void setLanguage(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        language = normalized.isEmpty() ? "auto" : normalized;
    }

    /** Renders a message for the audience. */
    public static Component get(Key key, Audience audience, TagResolver... resolvers) {
        return MINI.deserialize(template(key, audience), resolvers);
    }

    /** Sends a message. */
    public static void send(Audience audience, Key key, TagResolver... resolvers) {
        audience.sendMessage(get(key, audience, resolvers));
    }

    /** Creates a placeholder that is replaced by an already built component, such as another message. */
    public static TagResolver component(String name, Component value) {
        return Placeholder.component(name, value);
    }

    /** Creates an unparsed placeholder, safe for player-controlled text. */
    public static TagResolver text(String name, String value) {
        return Placeholder.unparsed(name, value);
    }

    private static String template(Key key, Audience audience) {
        boolean russian = switch (language) {
            case "ru" -> true;
            case "en" -> false;
            default -> audience instanceof Player player
                    && player.locale().getLanguage().toLowerCase(Locale.ROOT).equals("ru");
        };
        return (russian ? RU : EN).get(key);
    }

    private static void put(Key key, String ru, String en) {
        RU.put(key, ru);
        EN.put(key, en);
    }

    /** Fails class loading if a key has no text in some language, instead of failing later at a player. */
    private static void verify() {
        for (Key key : Key.values()) {
            if (!RU.containsKey(key) || !EN.containsKey(key)) {
                throw new IllegalStateException("Missing message text for " + key);
            }
        }
    }
}
