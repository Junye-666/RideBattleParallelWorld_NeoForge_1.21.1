package com.jpigeon.ridebattleparallelworlds.server.handler;

import com.jpigeon.ridebattlelib.common.api.RideBattleAPI;
import com.jpigeon.ridebattlelib.common.config.FormConfig;
import com.jpigeon.ridebattlelib.common.config.RiderConfig;
import com.jpigeon.ridebattlelib.server.event.ItemInsertionEvent;
import com.jpigeon.ridebattlelib.server.event.ReturnItemsEvent;
import com.jpigeon.ridebattlelib.server.event.SlotExtractionEvent;
import com.jpigeon.ridebattleparallelworlds.Config;
import com.jpigeon.ridebattleparallelworlds.RideBattleParallelWorlds;
import com.jpigeon.ridebattleparallelworlds.api.ParallelWorldsApi;
import com.jpigeon.ridebattleparallelworlds.common.registry.ItemFormRegistry;
import com.jpigeon.ridebattleparallelworlds.common.rider.RiderIds;
import com.jpigeon.ridebattleparallelworlds.common.rider.agito.AgitoConfig;
import com.jpigeon.ridebattleparallelworlds.common.rider.agito.armor.AlterRingItem;
import com.jpigeon.ridebattleparallelworlds.common.rider.kuuga.KuugaConfig;
import com.jpigeon.ridebattleparallelworlds.common.rider.kuuga.armor.ArcleItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FormWheel {
    private static final Map<UUID, ResourceLocation> PENDING_FORMS = new HashMap<>();
    private static final Map<UUID, ResourceLocation> SELECTED_FORMS = new HashMap<>();

    private static boolean isWheelRider(ResourceLocation riderId) {
        return RiderIds.KUUGA_ID.equals(riderId) || RiderIds.AGITO_ID.equals(riderId);
    }

    /**
     * 轮盘选择以驱动器核心槽为准，而不是已应用到玩家身上的会话形态。
     * 这样玩家可以连续选择多个目标，之后再按 G 应用最终选择。
     */
    @Nullable
    private static ResourceLocation getSelectedForm(Player player, RiderConfig config) {
        ResourceLocation riderId = config.getRiderId();
        if (!isWheelRider(riderId)) return null;

        ResourceLocation coreSlotId = RiderIds.KUUGA_ID.equals(riderId)
                ? KuugaConfig.ARCLE_CORE
                : AgitoConfig.ALTER_RING_CORE;
        ItemStack coreStack = RideBattleAPI.getItemForSlot(player, coreSlotId);

        if (!coreStack.isEmpty()) {
            ResourceLocation formId = ItemFormRegistry.getFormForItem(coreStack.getItem());
            if (formId != null) return formId;
        }

        // Kuuga Growing Form 由空核心槽表示。
        if (RiderIds.KUUGA_ID.equals(riderId)
                && config.includesFormId(KuugaConfig.GROWING_ID)) {
            return KuugaConfig.GROWING_ID;
        }

        FormConfig activeForm = config.getActiveFormConfig(player);
        return activeForm != null ? activeForm.getFormId() : null;
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING_FORMS.remove(event.getEntity().getUUID());
        SELECTED_FORMS.remove(event.getEntity().getUUID());
    }

    /**
     * 在返还物品之前记录当前形态。
     * <p>
     * 初生形态没有核心物品，因此不能依赖 SlotExtractionEvent
     * 获取当前形态。
     */
    @SubscribeEvent
    public static void onReturnItemsPre(ReturnItemsEvent.Pre event) {
        Player player = event.getPlayer();
        if (player == null) return;

        UUID uuid = player.getUUID();
        RiderConfig config = event.getConfig();

        if (!player.isCrouching() || !isWheelRider(config.getRiderId())) {
            PENDING_FORMS.remove(uuid);
            return;
        }

        ResourceLocation currentForm = SELECTED_FORMS.get(uuid);
        if (currentForm == null) {
            currentForm = getSelectedForm(player, config);
        }

        if (currentForm != null) {
            PENDING_FORMS.put(uuid, currentForm);
            SELECTED_FORMS.put(uuid, currentForm);
        } else {
            PENDING_FORMS.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onInsert(ItemInsertionEvent.Post event) {
        ResourceLocation slotId = event.getSlotId();
        if (!slotId.equals(KuugaConfig.ARCLE_CORE)
                && !slotId.equals(AgitoConfig.ALTER_RING_CORE)) {
            return;
        }

        ResourceLocation riderId = event.getConfig().getRiderId();
        if (!isWheelRider(riderId)) return;

        ResourceLocation formId = ItemFormRegistry.getFormForItem(event.getStack().getItem());
        if (formId != null) {
            SELECTED_FORMS.put(event.getPlayer().getUUID(), formId);
        }
    }

    @SubscribeEvent
    public static void onExtract(SlotExtractionEvent.Pre event) {
        ResourceLocation slotId = event.getSlotId();

        if (!slotId.equals(KuugaConfig.ARCLE_CORE)
                && !slotId.equals(AgitoConfig.ALTER_RING_CORE)) {
            return;
        }

        Player player = event.getPlayer();
        if (player != null && isWheelRider(event.getConfig().getRiderId())) {
            // 必须在 setAir() 之前读取核心槽当前物品。
            ItemStack currentStack = RideBattleAPI.getItemForSlot(player, slotId);

            if (!currentStack.isEmpty()) {
                ResourceLocation currentForm =
                        ItemFormRegistry.getFormForItem(currentStack.getItem());

                // Pre 阶段缓存优先；只有缺失时才从核心物品补回。
                if (currentForm != null) {
                    PENDING_FORMS.putIfAbsent(player.getUUID(), currentForm);
                }
            }

            if (RiderIds.KUUGA_ID.equals(event.getConfig().getRiderId())
                    && event.getConfig().includesFormId(KuugaConfig.GROWING_ID)) {
                SELECTED_FORMS.put(player.getUUID(), KuugaConfig.GROWING_ID);
            } else {
                SELECTED_FORMS.remove(player.getUUID());
            }
        }

        // Arcle / AlterRing 核心物品取出后永远销毁为 Air，不返还给玩家。
        event.setAir();
    }

    @SubscribeEvent
    public static void onReturnItem(ReturnItemsEvent.Post event) {
        Player player = event.getPlayer();
        if (player == null) return;

        // 无论后续是否执行轮盘，都先清理缓存。
        ResourceLocation currentForm =
                PENDING_FORMS.remove(player.getUUID());

        if (!player.isCrouching()) return;

        RiderConfig config = event.getConfig();

        if (!isWheelRider(config.getRiderId())) {
            return;
        }

        // 正常由 Pre 阶段缓存；若未缓存则从当前目标槽位回退匹配。
        if (currentForm == null) {
            currentForm = SELECTED_FORMS.get(player.getUUID());
        }
        if (currentForm == null) {
            currentForm = getSelectedForm(player, config);
        }

        handleRotateInternal(player, currentForm, config);
    }

    private static void handleRotateInternal(
            Player player,
            @Nullable ResourceLocation currentForm,
            RiderConfig config
    ) {
        ResourceLocation riderId = config.getRiderId();

        boolean isKuuga = RiderIds.KUUGA_ID.equals(riderId);

        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);

        if (isKuuga && !(legs.getItem() instanceof ArcleItem)) {
            return;
        }

        if (!isKuuga && !(legs.getItem() instanceof AlterRingItem)) {
            return;
        }

        ResourceLocation coreSlotId = isKuuga
                ? KuugaConfig.ARCLE_CORE
                : AgitoConfig.ALTER_RING_CORE;


        // 使用 RiderConfig 中的注册顺序；附件数据只决定每个形态是否解锁。
        List<ResourceLocation> registeredForms = List.copyOf(config.getForms().keySet());
        List<ResourceLocation> unlockedForms = registeredForms.stream()
                .filter(formId ->
                        ParallelWorldsApi.isFormUnlocked(
                                player,
                                riderId,
                                formId
                        )
                )
                .toList();

        if (unlockedForms.isEmpty()) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal("没有可用的解锁形态")
                                .withStyle(ChatFormatting.RED),
                        true
                );
            }
            return;
        }

        int nextIndex = findNextUnlockedIndex(registeredForms, unlockedForms, currentForm);

        if (currentForm != null && !registeredForms.contains(currentForm)) {
            if (Config.debug()) {
                RideBattleParallelWorlds.LOGGER.warn(
                        "FormWheel: 当前形态不在注册列表中。player={}, rider={}, current={}, registered={}",
                        player.getName().getString(),
                        riderId,
                        currentForm,
                        registeredForms
                );
            }
        }

        ResourceLocation newId = unlockedForms.get(nextIndex);

        // 更新驱动器槽位。
        boolean success = setDriverSlotFor(player, coreSlotId, newId);

        if (!success) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: 形态切换失败。player={}, rider={}, oldForm={}, newForm={}, slot={}",
                    player.getName().getString(),
                    riderId,
                    currentForm,
                    newId,
                    coreSlotId
            );


            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.literal("形态切换失败，请检查服务端日志")
                                .withStyle(ChatFormatting.RED),
                        true
                );
            }

            return;
        }

        SELECTED_FORMS.put(player.getUUID(), newId);

        // 这里只更新目标形态；玩家按 G 后由 RideBattleLib 应用切换。
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    getDisplayName(newId),
                    true
            );
        }
    }

    private static int findNextUnlockedIndex(
            List<ResourceLocation> registeredForms,
            List<ResourceLocation> unlockedForms,
            @Nullable ResourceLocation currentForm
    ) {
        int currentUnlockedIndex = currentForm == null
                ? -1
                : unlockedForms.indexOf(currentForm);
        if (currentUnlockedIndex >= 0) {
            return (currentUnlockedIndex + 1) % unlockedForms.size();
        }

        int currentRegisteredIndex = currentForm == null
                ? -1
                : registeredForms.indexOf(currentForm);
        for (int offset = 1; offset <= registeredForms.size(); offset++) {
            int formIndex = (currentRegisteredIndex + offset + registeredForms.size())
                    % registeredForms.size();
            int unlockedIndex = unlockedForms.indexOf(registeredForms.get(formIndex));
            if (unlockedIndex >= 0) {
                return unlockedIndex;
            }
        }

        // Caller has already checked that at least one form is unlocked.
        return 0;
    }

    /**
     * 将形态映射为核心槽物品。
     * <p>
     * Kuuga Growing Form 特殊处理：
     * 它没有 Element，空核心槽本身就是正确状态。
     */
    private static boolean setDriverSlotFor(
            Player player,
            ResourceLocation coreSlotId,
            ResourceLocation formId
    ) {
        if (player == null || formId == null) {
            return false;
        }

        RiderConfig config = RideBattleAPI.getActiveRiderConfig(player);
        if (config == null) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: 找不到当前驱动器配置。player={}",
                    player.getName().getString()
            );
            return false;
        }

        // 直接从形态配置读取核心物品，不依赖 ItemFormRegistry。
        FormConfig formConfig = config.getForms().get(formId);

        if (formConfig == null) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: 找不到形态配置。rider={}, form={}",
                    config.getRiderId(),
                    formId
            );
            return false;
        }

        Item item = formConfig.getRequiredItems().get(coreSlotId);

        if (item == null) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: 形态没有声明目标核心槽物品。form={}, slot={}",
                    formId,
                    coreSlotId
            );
            return false;
        }

        // Growing Form 的 requiredItem 是 Items.AIR：
        // 空核心槽就是正确的形态配置。
        if (item == Items.AIR) {
            ItemStack currentStack =
                    RideBattleAPI.getItemForSlot(player, coreSlotId);

            if (!currentStack.isEmpty()) {
                RideBattleAPI.extractItemFromSlot(player, coreSlotId);
            }

            return RideBattleAPI.getItemForSlot(
                    player,
                    coreSlotId
            ).isEmpty();
        }

        // 防御性检查：目标物品必须允许放入这个槽位。
        var slot = config.getSlotDefinition(coreSlotId);

        if (slot == null || !slot.allowedItems().contains(item)) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: 目标核心物品不被槽位允许。rider={}, form={}, slot={}, item={}",
                    config.getRiderId(),
                    formId,
                    coreSlotId,
                    BuiltInRegistries.ITEM.getKey(item)
            );
            return false;
        }

        if (player.getCooldowns().isOnCooldown(item)) {
            if (Config.debug())
                RideBattleParallelWorlds.LOGGER.error("FormWheel: 目标核心物品处于冷却中。item={}", BuiltInRegistries.ITEM.getKey(item));

            return false;
        }

        boolean inserted = RideBattleAPI.insertItemToSlot(
                player,
                coreSlotId,
                item.getDefaultInstance()
        );

        if (!inserted) {
            RideBattleParallelWorlds.LOGGER.error(
                    "FormWheel: DriverSystem 拒绝插入。form={}, item={}, slot={}",
                    formId,
                    BuiltInRegistries.ITEM.getKey(item),
                    coreSlotId
            );
        }

        return inserted;
    }

    private static Component getDisplayName(ResourceLocation newId) {
        if (newId == null) {
            return Component.literal("为null的形态？");
        }
        return Component.translatable("form.ridebattleparallelworlds." + newId.getPath().toLowerCase())
                .withStyle(getChatFormatting(newId));
    }

    private static ChatFormatting getChatFormatting(ResourceLocation formId) {
        if (formId == null) return ChatFormatting.BOLD;

        String string = formId.getPath();
        if (string.contains("amazing") || string.contains("ultimate")) {
            return ChatFormatting.BLACK;
        } else if (string.contains("mighty") || string.contains("flame") || string.contains("burning")) {
            return ChatFormatting.RED;
        } else if (string.contains("dragon") || string.contains("storm")) {
            return ChatFormatting.DARK_AQUA;
        } else if (string.contains("pegasus")) {
            return ChatFormatting.DARK_GREEN;
        } else if (string.contains("titan")) {
            return ChatFormatting.DARK_PURPLE;
        } else if (string.contains("ground")) {
            return ChatFormatting.GOLD;
        }
        return ChatFormatting.BOLD;
    }
}

