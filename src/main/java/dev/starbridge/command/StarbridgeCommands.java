package dev.starbridge.command;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.starbridge.block.ShipCoreBlockEntity;
import dev.starbridge.compat.legacy.LegacyContract;
import dev.starbridge.compat.rocketry.StationProbe;
import dev.starbridge.flight.Vec3d;
import dev.starbridge.server.AgentHttpServer;
import dev.starbridge.server.CoreRegistry;
import dev.starbridge.network.PilotModule;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class StarbridgeCommands {
    private static final Gson JSON = new Gson();
    private StarbridgeCommands() {}
    @FunctionalInterface private interface CoreAction { void run(ShipCoreBlockEntity core) throws Exception; }
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("starbridge")
            .then(Commands.literal("pilot").executes(c -> {
                var core = selected(c.getSource());
                try { PilotModule.open(c.getSource().getPlayerOrException(), core); return 1; }
                catch (RuntimeException failure) { throw error(failure.getMessage()); }
            }))
            .then(Commands.literal("status").executes(c -> {
                var core = selected(c.getSource());
                c.getSource().sendSuccess(() -> Component.literal(JSON.toJson(core.status())), false);
                return 1;
            }))
            .then(Commands.literal("navigate")
                .then(Commands.argument("x", DoubleArgumentType.doubleArg(-29_000_000, 29_000_000))
                .then(Commands.argument("y", DoubleArgumentType.doubleArg(-8192, 8192))
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(-29_000_000, 29_000_000))
                .executes(c -> act(c, core -> core.navigate(new Vec3d(d(c,"x"), d(c,"y"), d(c,"z")))))))))
            .then(Commands.literal("hold").executes(c -> act(c, ShipCoreBlockEntity::hold)))
            .then(Commands.literal("launch").executes(c -> act(c, ShipCoreBlockEntity::launch)))
            .then(Commands.literal("stop").executes(c -> act(c, ShipCoreBlockEntity::stop)))
            .then(Commands.literal("release").executes(c -> act(c, ShipCoreBlockEntity::release)))
            .then(Commands.literal("jog")
                .then(Commands.argument("x", DoubleArgumentType.doubleArg(-3, 3))
                .then(Commands.argument("y", DoubleArgumentType.doubleArg(-3, 3))
                .then(Commands.argument("z", DoubleArgumentType.doubleArg(-3, 3))
                .executes(c -> act(c, core -> core.jog(new Vec3d(d(c,"x"), d(c,"y"), d(c,"z")), 20)))))))
            .then(Commands.literal("gravity").requires(source -> source.hasPermission(2))
                .then(Commands.argument("compensation", DoubleArgumentType.doubleArg(0, 30))
                .executes(c -> act(c, core -> core.setGravityCompensation(d(c,"compensation"))))))
            .then(Commands.literal("computer")
                .then(Commands.literal("pair").then(Commands.argument("id", IntegerArgumentType.integer(0))
                    .executes(c -> act(c, core -> core.pairComputer(IntegerArgumentType.getInteger(c,"id"))))))
                .then(Commands.literal("unpair").executes(c -> act(c, core -> core.pairComputer(-1)))))
            .then(Commands.literal("agent")
                .then(Commands.literal("allow").then(Commands.argument("enabled", BoolArgumentType.bool())
                    .executes(c -> act(c, core -> core.setAgentAllowed(BoolArgumentType.getBool(c,"enabled"))))))
                .then(Commands.literal("start").requires(source -> source.hasPermission(2)).executes(c -> {
                    try {
                        var path = AgentHttpServer.start(c.getSource().getServer());
                        c.getSource().sendSuccess(() -> Component.translatable("starbridge.command.agent_started", path.toString()), false);
                        return 1;
                    } catch (Exception failure) { throw error(failure.getMessage()); }
                }))
                .then(Commands.literal("shutdown").requires(source -> source.hasPermission(2)).executes(c -> {
                    AgentHttpServer.stop();
                    c.getSource().sendSuccess(() -> Component.translatable("starbridge.command.agent_stopped"), true);
                    return 1;
                })))
            // Operator probes for Advanced Rocketry stations and rockets; see StationProbe.
            .then(Commands.literal("station").requires(source -> source.hasPermission(2))
                .then(Commands.literal("info").executes(c -> probe(c, player -> StationProbe.info(player))))
                .then(Commands.literal("orbit").then(port()
                    .executes(c -> probe(c, player -> java.util.List.of(StationProbe.orbit(player, port(c))))))))
            .then(Commands.literal("rocket").requires(source -> source.hasPermission(2))
                .then(Commands.literal("target").then(port()
                    .executes(c -> probe(c, player -> java.util.List.of(StationProbe.target(player, port(c))))))))
        );
    }
    @FunctionalInterface private interface Probe { java.util.List<String> run(ServerPlayer player) throws Exception; }
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> port() {
        return Commands.argument("port", StringArgumentType.string()).suggests((c, builder) ->
                SharedSuggestionProvider.suggest(StationProbe.ports(c.getSource().getPlayerOrException()), builder));
    }
    private static String port(CommandContext<CommandSourceStack> context) { return StringArgumentType.getString(context, "port"); }
    private static int probe(CommandContext<CommandSourceStack> context, Probe probe) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        java.util.List<String> lines;
        try { lines = probe.run(player); }
        catch (Exception | LinkageError failure) {
            Throwable cause = LegacyContract.cause(failure);
            throw error(cause.getClass().getSimpleName() + ": " + cause.getMessage());
        }
        for (String line : lines) context.getSource().sendSuccess(() -> Component.literal(line), false);
        return 1;
    }
    private static double d(CommandContext<CommandSourceStack> context, String key) { return DoubleArgumentType.getDouble(context, key); }
    private static int act(CommandContext<CommandSourceStack> context, CoreAction action) throws CommandSyntaxException {
        ShipCoreBlockEntity core = selected(context.getSource());
        try {
            action.run(core);
            context.getSource().sendSuccess(() -> Component.literal(core.shortStatus()), false);
            return 1;
        } catch (Exception failure) { throw error(failure.getMessage()); }
    }
    public static ShipCoreBlockEntity selected(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var data = player.getPersistentData();
        if (!data.hasUUID("starbridge:selected_core")) throw error("starbridge.command.select_core");
        ShipCoreBlockEntity core = CoreRegistry.find(data.getUUID("starbridge:selected_core")).orElseThrow(() -> error("starbridge.command.core_unloaded"));
        if (!core.authorized(player)) throw error("starbridge.command.not_owner");
        return core;
    }
    private static CommandSyntaxException error(String text) {
        return new SimpleCommandExceptionType(message(text == null ? "starbridge.command.failed" : text)).create();
    }

    /** Many flight errors carry a translation key as their message; show those translated, other text as-is. */
    public static Component message(String keyOrText) {
        return keyOrText != null && keyOrText.matches("[a-z]+\\.starbridge\\.[a-z0-9_.]+")
                ? Component.translatable(keyOrText) : Component.literal(String.valueOf(keyOrText));
    }
}
