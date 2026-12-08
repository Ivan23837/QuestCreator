package com.example.ftbquestcreater;

import com.example.ftbquestcreater.network.OpenScreenPayload;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class QuestCreatorCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
            Commands.literal("ftbquestcreator")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("gui")
                    .executes(context -> {
                        if (context.getSource().getPlayer() == null) {
                            context.getSource().sendFailure(Component.literal("Команда доступна только игроку."));
                            return 0;
                        }
                        PacketDistributor.sendToPlayer(context.getSource().getPlayer(), OpenScreenPayload.INSTANCE);
                        return 1;
                    }))
                .then(Commands.literal("generate")
                    .then(Commands.argument("modid", StringArgumentType.string())
                        .executes(context -> runGenerate(context.getSource(),
                                StringArgumentType.getString(context, "modid"), false))
                        .then(Commands.argument("mode", StringArgumentType.string())
                            .executes(context -> runGenerate(context.getSource(),
                                    StringArgumentType.getString(context, "modid"),
                                    "deps".equalsIgnoreCase(StringArgumentType.getString(context, "mode")))))))
        );
    }

    private static int runGenerate(CommandSourceStack source, String modId, boolean withDeps) {
        if (!ModList.get().isLoaded("ftbquests")) {
            source.sendFailure(Component.literal("Требуется установленный FTB Quests."));
            return 0;
        }
        try {
            int count = QuestGenerator.generate(source.getServer(), modId + " Quests",
                    java.util.List.of(modId), withDeps, false);
            source.sendSuccess(() -> Component.literal("Создано квестов: " + count + " для мода " + modId), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("Ошибка: " + e.getMessage()));
            return 0;
        }
    }
}