package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.radiation.RadiationSC;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

public final class RadiationItemsSC {

    public static final Holder<ArmorMaterial> LEAD_ARMOR_MATERIAL =
            Holder.direct(new ArmorMaterial(
                    Map.of(
                            ArmorItem.Type.BOOTS, 1,
                            ArmorItem.Type.LEGGINGS, 2,
                            ArmorItem.Type.CHESTPLATE, 3,
                            ArmorItem.Type.HELMET, 1
                    ),
                    5,
                    SoundEvents.ARMOR_EQUIP_IRON,
                    () -> Ingredient.of(TagKey.create(Registries.ITEM,
                            ResourceLocation.fromNamespaceAndPath("c", "ingots/lead"))),
                    List.of(new ArmorMaterial.Layer(SiliconAgeMod.id("lead"))),
                    0.0F,
                    0.0F
            ));

    private RadiationItemsSC() {}

    public static class LeadArmorItem extends ArmorItem {
        public LeadArmorItem(ArmorItem.Type type, Item.Properties props) {
            super(LEAD_ARMOR_MATERIAL, type, props.durability(type.getDurability(12)));
        }
    }

    public static class DosimeterItem extends Item {
        public DosimeterItem(Item.Properties props) {
            super(props.stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(
                Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide) {
                float effective = RadiationSC.computeEffectiveLevelReadOnly(player);
                float dose = RadiationSC.doseOf(player);
                int protection = RadiationSC.leadSuitParts(player)
                        * RadiationSC.LEAD_SUIT_PART_PCT;
                player.displayClientMessage(Component.translatable(
                        "sc.chat.rad.reading",
                        String.format(Locale.ROOT, "%.2f", effective),
                        String.format(Locale.ROOT, "%.1f", dose),
                        protection
                ), false);
            }
            return InteractionResultHolder.sidedSuccess(
                    player.getItemInHand(hand), level.isClientSide);
        }
    }

    public static class RadioprotectorItem extends Item {
        public RadioprotectorItem(Item.Properties props) {
            super(props.stacksTo(16));
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.DRINK;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity entity) {
            return 32;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(
                Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            // PersistentData игрока автоматически не синхронизируется с клиентом.
            if (!level.isClientSide && RadiationSC.doseOf(player) < 1.0F) {
                player.stopUsingItem();
                player.displayClientMessage(
                        Component.translatable("sc.radioprotector.nodose"), true);
                return InteractionResultHolder.fail(stack);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            if (!level.isClientSide && entity instanceof Player player) {
                float dose = RadiationSC.doseOf(player);
                if (dose >= 1.0F) {
                    RadiationSC.setDose(player, dose - 30.0F);
                    if (!player.isCreative()) stack.shrink(1);
                }
            }
            return stack;
        }
    }
}
