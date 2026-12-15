package net.dvmn2.dsitplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import net.dvmn2.dsitplugin.CrawlManager;
import net.dvmn2.dsitplugin.DSitPlugin;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.GrabManager;
import net.dvmn2.dsitplugin.Lang;
import net.dvmn2.dsitplugin.Permissions;
import net.dvmn2.dsitplugin.SitManager;
import net.dvmn2.dsitplugin.api.CrawlResult;
import net.dvmn2.dsitplugin.api.GrabResult;
import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Root commands of the plugin.
 *
 * <pre>
 * /dsit                                          sit down or get up            dsit.sit
 * /dsit toggle [on|off]                          sitting on blocks             dsit.sit.toggle
 * /dsit toggle &lt;targets&gt; [on|off]                 same, for other players       dsit.toggle.others
 * /dsit playertoggle [on|off]                    sitting on players            dsit.playersit.toggle
 * /dsit playertoggle &lt;targets&gt; [on|off]           same, for other players       dsit.toggle.others
 * /dsit reload                                   reload the configuration      dsit.reload
 * /dlay, /dlegsup, /dbellyflop, /dspin             start or stop a pose          dsit.lay, dsit.legsup,
 *                                                                                dsit.bellyflop, dsit.spin
 * /dcrawl                                        start or stop crawling        dsit.crawl
 * /dcrawl toggle [on|off]                        automatic crawling            dsit.crawl.toggle
 * /dcrawl toggle &lt;targets&gt; [on|off]               same, for other players       dsit.toggle.others
 * /dgrab &lt;targets&gt; &lt;sit|lay|legsup|bellyflop|spin&gt;  hold players in a pose        dsit.grab
 * /dgrab release &lt;targets&gt;                      release grabbed players       dsit.grab
 * </pre>
 * Short aliases: {@code /sit}, {@code /lay}, {@code /layback}, {@code /legsup}, {@code /bellyflop},
 * {@code /spin}, {@code /crawl}, {@code /grab}.
 */
public final class DSitCommand {

    private static final String ARG_TARGETS = "targets";
    private static final String SUBCOMMAND_ON = "on";
    private static final String SUBCOMMAND_OFF = "off";
    private static final String SUBCOMMAND_RELEASE = "release";
    private static final String SUBCOMMAND_SIT = "sit";

    private final DSitPlugin plugin;
    private final Supplier<DSitSettings> settings;
    private final SitManager sit;
    private final CrawlManager crawl;
    private final GrabManager grabs;
    private final ToggleStore toggles;

    public DSitCommand(DSitPlugin plugin, Supplier<DSitSettings> settings, SitManager sit, CrawlManager crawl,
                       GrabManager grabs, ToggleStore toggles) {
        this.plugin = plugin;
        this.settings = settings;
        this.sit = sit;
        this.crawl = crawl;
        this.grabs = grabs;
        this.toggles = toggles;
    }

    /** Builds {@code /dsit}. */
    public LiteralCommandNode<CommandSourceStack> createSit() {
        return Commands.literal("dsit")
                .requires(src -> has(src, Permissions.SIT) || has(src, Permissions.SIT_TOGGLE)
                        || has(src, Permissions.PLAYERSIT_TOGGLE) || has(src, Permissions.RELOAD)
                        || has(src, Permissions.TOGGLE_OTHERS))
                .executes(this::runSit)
                .then(Commands.literal("reload")
                        .requires(src -> has(src, Permissions.RELOAD))
                        .executes(this::runReload))
                .then(toggleNode("toggle", ToggleType.SIT, Permissions.SIT_TOGGLE))
                .then(toggleNode("playertoggle", ToggleType.PLAYER_SIT, Permissions.PLAYERSIT_TOGGLE))
                .build();
    }

    /** Builds {@code /dlay}. */
    public LiteralCommandNode<CommandSourceStack> createLay() {
        return poseNode("dlay", PoseType.LAY, Permissions.LAY);
    }

    /** Builds {@code /dlegsup}. */
    public LiteralCommandNode<CommandSourceStack> createLegsUp() {
        return poseNode("dlegsup", PoseType.LEGS_UP, Permissions.LEGSUP);
    }

    /** Builds {@code /dbellyflop}. */
    public LiteralCommandNode<CommandSourceStack> createBellyflop() {
        return poseNode("dbellyflop", PoseType.BELLYFLOP, Permissions.BELLYFLOP);
    }

    /** Builds {@code /dspin}. */
    public LiteralCommandNode<CommandSourceStack> createSpin() {
        return poseNode("dspin", PoseType.SPIN, Permissions.SPIN);
    }

    /** Builds {@code /dcrawl}. */
    public LiteralCommandNode<CommandSourceStack> createCrawl() {
        return Commands.literal("dcrawl")
                .requires(src -> has(src, Permissions.CRAWL) || has(src, Permissions.CRAWL_TOGGLE)
                        || has(src, Permissions.TOGGLE_OTHERS))
                .executes(this::runCrawl)
                .then(toggleNode("toggle", ToggleType.CRAWL, Permissions.CRAWL_TOGGLE))
                .build();
    }

    /** Builds {@code /dgrab}. */
    public LiteralCommandNode<CommandSourceStack> createGrab() {
        RequiredArgumentBuilder<CommandSourceStack, PlayerSelectorArgumentResolver> targets =
                Commands.argument(ARG_TARGETS, ArgumentTypes.players());
        targets.then(Commands.literal(SUBCOMMAND_SIT).executes(ctx -> runGrab(ctx, null)));
        for (PoseType type : PoseType.values()) {
            targets.then(Commands.literal(literalOf(type)).executes(ctx -> runGrab(ctx, type)));
        }
        return Commands.literal("dgrab")
                .requires(src -> has(src, Permissions.GRAB))
                .then(Commands.literal(SUBCOMMAND_RELEASE)
                        .then(Commands.argument(ARG_TARGETS, ArgumentTypes.players()).executes(this::runRelease)))
                .then(targets)
                .build();
    }

    private int runSit(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            Lang.send(ctx.getSource().getSender(), Lang.Key.ONLY_PLAYERS);
            return 0;
        }
        if (!player.hasPermission(Permissions.SIT)) {
            Lang.send(player, Lang.Key.NO_PERMISSION);
            return 0;
        }
        return report(player, sit.sitFromCommand(player));
    }

    private LiteralCommandNode<CommandSourceStack> poseNode(String literal, PoseType type, String permission) {
        return Commands.literal(literal)
                .requires(src -> has(src, permission))
                .executes(ctx -> runPose(ctx, type, permission))
                .build();
    }

    private int runPose(CommandContext<CommandSourceStack> ctx, PoseType type, String permission) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            Lang.send(ctx.getSource().getSender(), Lang.Key.ONLY_PLAYERS);
            return 0;
        }
        if (!player.hasPermission(permission)) {
            Lang.send(player, Lang.Key.NO_PERMISSION);
            return 0;
        }
        if (!plugin.arePosesAvailable()) {
            Lang.send(player, Lang.Key.ERROR_POSES_UNAVAILABLE);
            return 0;
        }
        return report(player, sit.poseFromCommand(player, type));
    }

    private int report(Player player, SitResult result) {
        Lang.Key error = switch (result) {
            case SUCCESS, STOPPED -> null;
            case NOT_NOW -> Lang.Key.ERROR_NOT_NOW;
            case WORLD_DENIED -> Lang.Key.ERROR_WORLD;
            case LOCATION_DENIED -> Lang.Key.ERROR_LOCATION;
            case OCCUPIED -> Lang.Key.ERROR_OCCUPIED;
            case CANCELLED, FAILED -> Lang.Key.ERROR_FAILED;
        };
        if (error != null) {
            Lang.send(player, error);
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private int runCrawl(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            Lang.send(ctx.getSource().getSender(), Lang.Key.ONLY_PLAYERS);
            return 0;
        }
        if (!player.hasPermission(Permissions.CRAWL)) {
            Lang.send(player, Lang.Key.NO_PERMISSION);
            return 0;
        }
        CrawlResult result = crawl.crawlFromCommand(player);
        Lang.Key error = switch (result) {
            case SUCCESS, STOPPED -> null;
            case NOT_NOW -> Lang.Key.ERROR_NOT_NOW;
            case WORLD_DENIED -> Lang.Key.ERROR_WORLD;
            case CANCELLED -> Lang.Key.ERROR_FAILED;
        };
        if (error != null) {
            Lang.send(player, error);
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private int runGrab(CommandContext<CommandSourceStack> ctx, @Nullable PoseType type) {
        CommandSender sender = ctx.getSource().getSender();
        if (type != null && !plugin.arePosesAvailable()) {
            Lang.send(sender, Lang.Key.ERROR_POSES_UNAVAILABLE);
            return 0;
        }
        List<Player> targets = resolveTargets(ctx);
        if (targets.isEmpty()) {
            Lang.send(sender, Lang.Key.ERROR_NO_TARGETS);
            return 0;
        }
        int done = 0;
        for (Player target : targets) {
            GrabResult result = grabs.grab(target, type);
            if (result == GrabResult.SUCCESS) {
                done++;
                Lang.send(sender, Lang.Key.GRAB_DONE, Lang.text("player", target.getName()),
                        Lang.text("pose", type == null ? SUBCOMMAND_SIT : literalOf(type)));
            } else {
                Lang.send(sender, Lang.Key.GRAB_FAILED, Lang.text("player", target.getName()));
            }
        }
        return done;
    }

    private int runRelease(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = resolveTargets(ctx);
        if (targets.isEmpty()) {
            Lang.send(sender, Lang.Key.ERROR_NO_TARGETS);
            return 0;
        }
        int done = 0;
        for (Player target : targets) {
            if (grabs.release(target)) {
                done++;
                Lang.send(sender, Lang.Key.GRAB_RELEASED, Lang.text("player", target.getName()));
            } else {
                Lang.send(sender, Lang.Key.GRAB_NOT_HELD, Lang.text("player", target.getName()));
            }
        }
        return done;
    }

    private static List<Player> resolveTargets(CommandContext<CommandSourceStack> ctx) {
        try {
            return ctx.getArgument(ARG_TARGETS, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        } catch (CommandSyntaxException ex) {
            return List.of();
        }
    }

    /** The command word of a pose: the enum name in lower case without underscores. */
    private static String literalOf(PoseType type) {
        return type.name().replace("_", "").toLowerCase(Locale.ROOT);
    }

    private int runReload(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (plugin.reloadAll()) {
            Lang.send(sender, Lang.Key.RELOADED);
            return Command.SINGLE_SUCCESS;
        }
        Lang.send(sender, Lang.Key.RELOAD_CANCELLED);
        return 0;
    }

    private LiteralArgumentBuilder<CommandSourceStack> toggleNode(String literal, ToggleType type,
                                                                  String permission) {
        return Commands.literal(literal)
                .requires(src -> has(src, permission) || has(src, Permissions.TOGGLE_OTHERS))
                .executes(ctx -> toggleSelf(ctx, type, permission, null))
                .then(Commands.literal(SUBCOMMAND_ON).executes(ctx -> toggleSelf(ctx, type, permission, true)))
                .then(Commands.literal(SUBCOMMAND_OFF).executes(ctx -> toggleSelf(ctx, type, permission, false)))
                .then(Commands.argument(ARG_TARGETS, ArgumentTypes.players())
                        .requires(src -> has(src, Permissions.TOGGLE_OTHERS))
                        .executes(ctx -> toggleTargets(ctx, type, null))
                        .then(Commands.literal(SUBCOMMAND_ON).executes(ctx -> toggleTargets(ctx, type, true)))
                        .then(Commands.literal(SUBCOMMAND_OFF).executes(ctx -> toggleTargets(ctx, type, false))));
    }

    private int toggleSelf(CommandContext<CommandSourceStack> ctx, ToggleType type, String permission,
                           @Nullable Boolean requested) {
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            Lang.send(ctx.getSource().getSender(), Lang.Key.ONLY_PLAYERS);
            return 0;
        }
        if (!player.hasPermission(permission)) {
            Lang.send(player, Lang.Key.NO_PERMISSION);
            return 0;
        }
        if (!isFeatureEnabled(type)) {
            Lang.send(player, Lang.Key.ERROR_FEATURE_DISABLED);
            return 0;
        }
        boolean value = requested != null ? requested : !toggles.get(type, player.getUniqueId());
        toggles.set(type, player.getUniqueId(), value);
        Lang.send(player, messageOf(type, value));
        return Command.SINGLE_SUCCESS;
    }

    private int toggleTargets(CommandContext<CommandSourceStack> ctx, ToggleType type, @Nullable Boolean requested) {
        CommandSender sender = ctx.getSource().getSender();
        if (!sender.hasPermission(Permissions.TOGGLE_OTHERS)) {
            Lang.send(sender, Lang.Key.NO_PERMISSION);
            return 0;
        }
        List<Player> targets;
        try {
            targets = ctx.getArgument(ARG_TARGETS, PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        } catch (CommandSyntaxException ex) {
            targets = List.of();
        }
        if (targets.isEmpty()) {
            Lang.send(sender, Lang.Key.ERROR_NO_TARGETS);
            return 0;
        }
        if (!isFeatureEnabled(type)) {
            Lang.send(sender, Lang.Key.ERROR_FEATURE_DISABLED);
            return 0;
        }
        for (Player target : targets) {
            boolean value = requested != null ? requested : !toggles.get(type, target.getUniqueId());
            toggles.set(type, target.getUniqueId(), value);
            Lang.send(target, messageOf(type, value));
            if (!target.equals(sender)) {
                Lang.send(sender, Lang.Key.TOGGLE_OTHER,
                        Lang.component("feature", Lang.get(featureOf(type), sender)),
                        Lang.text("player", target.getName()),
                        Lang.component("state", Lang.get(value ? Lang.Key.STATE_ON : Lang.Key.STATE_OFF, sender)));
            }
        }
        return targets.size();
    }

    private boolean isFeatureEnabled(ToggleType type) {
        DSitSettings current = settings.get();
        return switch (type) {
            case SIT -> true;
            case PLAYER_SIT -> current.playerSit().allowPlayers() || current.playerSit().allowNpcs();
            case CRAWL -> current.crawl().corridor() || current.crawl().doubleSneak();
        };
    }

    private static Lang.Key featureOf(ToggleType type) {
        return switch (type) {
            case SIT -> Lang.Key.FEATURE_SIT;
            case PLAYER_SIT -> Lang.Key.FEATURE_PLAYERSIT;
            case CRAWL -> Lang.Key.FEATURE_CRAWL;
        };
    }

    private static Lang.Key messageOf(ToggleType type, boolean value) {
        return switch (type) {
            case SIT -> value ? Lang.Key.TOGGLE_SIT_ON : Lang.Key.TOGGLE_SIT_OFF;
            case PLAYER_SIT -> value ? Lang.Key.TOGGLE_PLAYERSIT_ON : Lang.Key.TOGGLE_PLAYERSIT_OFF;
            case CRAWL -> value ? Lang.Key.TOGGLE_CRAWL_ON : Lang.Key.TOGGLE_CRAWL_OFF;
        };
    }

    private static boolean has(CommandSourceStack source, String permission) {
        return source.getSender().hasPermission(permission);
    }
}
