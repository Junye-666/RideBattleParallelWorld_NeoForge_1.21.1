package com.jpigeon.ridebattleparallelworlds.common.debug;

import com.jpigeon.ridebattlelib.common.config.RiderConfig;
import com.jpigeon.ridebattlelib.common.registry.RiderRegistry;
import com.jpigeon.ridebattleparallelworlds.Config;
import com.jpigeon.ridebattleparallelworlds.api.ParallelWorldsApi;
import com.jpigeon.ridebattleparallelworlds.common.data.attachment.PWAttachments;
import com.jpigeon.ridebattleparallelworlds.common.data.attachment.PWData;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

public class PWCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ridebattleparallelworlds")
                .requires(source -> source.hasPermission(1))
                .then(Commands.literal("unlockForm")
                        .then(Commands.argument("riderId", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                        RiderRegistry.getRegisteredRiders().stream()
                                                .map(RiderConfig::getRiderId)
                                                .toList(),
                                        builder))
                                .then(Commands.argument("formId", ResourceLocationArgument.id())
                                        .suggests((context, builder) -> {
                                            ResourceLocation riderId =
                                                    ResourceLocationArgument.getId(context, "riderId");
                                            RiderConfig rider = RiderRegistry.getRider(riderId);
                                            return SharedSuggestionProvider.suggestResource(
                                                    rider != null
                                                            ? rider.getForms().keySet()
                                                            : List.of(),
                                                    builder
                                            );
                                        })
                                        .executes(context -> unlockForm(
                                                context.getSource(),
                                                ResourceLocationArgument.getId(context, "riderId"),
                                                ResourceLocationArgument.getId(context, "formId")
                                        )))))
                .then(Commands.literal("reloadData")
                        .executes(context -> reloadData(context.getSource()))
                )
                .then(Commands.literal("checkData")
                        .executes(context -> checkData(context.getSource()))
                )
                .then(Commands.literal("resetUnlockDefaults")
                        .executes(context -> resetData(context.getSource())))
        );
    }

    private static int unlockForm(CommandSourceStack source, ResourceLocation riderId, ResourceLocation formId) {
        // 方法体保持原样（只是参数类型变了）
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        // 解锁前状态
        PWData dataBefore = player.getData(PWAttachments.PW_DATA);
        boolean wasUnlocked = dataBefore.isFormUnlocked(riderId, formId);

        if (Config.debug()) {
            source.sendSuccess(() ->
                    Component.literal("解锁前: " + (wasUnlocked ? "已解锁" : "未解锁"))
                            .withStyle(ChatFormatting.YELLOW), false);
        }


        // 执行解锁
        boolean success = ParallelWorldsApi.unlockForm(player, riderId, formId);

        if (success && Config.debug()) {
            source.sendSuccess(() ->
                    Component.literal("成功解锁形态" + formId.getPath())
                            .withStyle(ChatFormatting.GREEN), false);
        } else if (Config.debug()) {
            source.sendFailure(Component.literal("解锁失败或形态已解锁"));
        }

        return success ? 1 : 0;
    }

    private static int checkData(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;

        PWData data = player.getData(PWAttachments.PW_DATA);
        Map<ResourceLocation, Map<ResourceLocation, Boolean>> allData =
                data.getFormUnlockData().getAllUnlockData();

        source.sendSuccess(() ->
                Component.literal("=== 形态解锁数据 ===")
                        .withStyle(ChatFormatting.GOLD), false);

        for (Map.Entry<ResourceLocation, Map<ResourceLocation, Boolean>> riderEntry : allData.entrySet()) {
            source.sendSuccess(() ->
                    Component.literal("骑士: " + riderEntry.getKey())
                            .withStyle(ChatFormatting.AQUA), false);

            for (Map.Entry<ResourceLocation, Boolean> formEntry : riderEntry.getValue().entrySet()) {
                source.sendSuccess(() ->
                        Component.literal("  " + formEntry.getKey().getPath() + ": " +
                                        (formEntry.getValue() ? "✅" : "❌"))
                                .withStyle(formEntry.getValue() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
            }
        }

        return 1;
    }

    private static int reloadData(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;
        PWData data = player.getData(PWAttachments.PW_DATA);
        source.sendSuccess(() ->
                Component.literal("=== 重置所有变身数据 ===")
                        .withStyle(ChatFormatting.BOLD), false);
        data.refreshRegisteredForms();
        ParallelWorldsApi.syncPlayerData(player);
        return 1;
    }

    private static int resetData(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;
        PWData data = player.getData(PWAttachments.PW_DATA);
        data.resetFormUnlocksToDefaults();
        player.setData(PWAttachments.PW_DATA, data);
        ParallelWorldsApi.syncPlayerData(player);
        source.sendSuccess(
                () -> Component.literal("已重置形态解锁到默认状态")
                        .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
