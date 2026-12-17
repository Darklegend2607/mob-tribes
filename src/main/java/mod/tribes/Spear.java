package mod.tribes;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.HitResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Jab with left click. Hold right click and charge: faster means more damage. */
public class Spear extends Item {
    private final float bonus;
    private final Map<UUID, Vec3> last = new HashMap<>();

    Spear(Properties props, float bonus) {
        super(props);
        this.bonus = bonus;
    }

    private static final ResourceKey<Enchantment> LUNGE = ResourceKey.create(Registries.ENCHANTMENT,
        ResourceLocation.fromNamespaceAndPath("mobtribes", "lunge"));
    private static final Map<UUID, Long> lunged = new HashMap<>();

    // Reads the item in hand right now, so swapping to the spear and jabbing on the same tick works
    public static void lunge(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (!(stack.getItem() instanceof Spear)) return;
        int lvl = EnchantmentHelper.getItemEnchantmentLevel(
            p.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(LUNGE), stack);
        long now = p.level().getGameTime();
        if (lvl == 0 || p.isPassenger() || p.isFallFlying() || p.isInWater()
            || p.getFoodData().getFoodLevel() <= 6
            || p.pick(p.blockInteractionRange(), 0, false).getType() == HitResult.Type.BLOCK // mining, not jabbing
            || Math.abs(now - lunged.getOrDefault(p.getUUID(), -100L)) < 16) return;
        lunged.put(p.getUUID(), now);
        Vec3 look = p.getLookAngle();
        double power = 0.35 + 0.35 * lvl;
        p.push(look.x * power, 0.05, look.z * power);
        p.hurtMarked = true;
        if (!p.isCreative()) p.causeFoodExhaustion(2f * lvl);
        stack.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
    }

    @Override
    public int getEnchantmentValue() { return 15; }

    static void register() {
        String[] names = {"wooden", "stone", "iron", "golden", "diamond", "netherite"};
        int[] damage = {1, 2, 3, 1, 4, 5};
        int[] uses = {59, 131, 250, 32, 1561, 2031};
        double[] speed = {1.5, 1.3, 1.1, 1.05, 0.95, 0.87};
        for (int i = 0; i < names.length; i++) {
            var mods = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage[i] - 1,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed[i] - 4,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("mobtribes", "spear_reach"), 1.5,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build();
            Item spear = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("mobtribes", names[i] + "_spear"),
                new Spear(new Item.Properties().durability(uses[i]).attributes(mods), damage[i]));
            ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(tab -> tab.accept(spear));
        }
    }

    private static final Map<UUID, Long> nextLunge = new HashMap<>();

    // Lunge: a jab throws you forward, costing hunger and durability
    public static void lunge(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof Spear) || player.isPassenger() || player.isInWater() || player.isFallFlying()) return;
        if (!player.isCreative() && player.getFoodData().getFoodLevel() < 6) return;
        var lunge = player.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(
            ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath("mobtribes", "lunge")));
        int level = EnchantmentHelper.getItemEnchantmentLevel(lunge, stack);
        long now = player.level().getGameTime();
        if (level == 0 || now < nextLunge.getOrDefault(player.getUUID(), 0L)) return;
        nextLunge.put(player.getUUID(), now + 20);
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.5 + 0.4 * level);
        player.push(look.x, 0.1, look.z);
        player.hurtMarked = true;
        player.causeFoodExhaustion(4f * level);
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
    }

    @Override
    public int getEnchantmentValue() { return 15; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        last.remove(player.getUUID());
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (level.isClientSide || !(user instanceof Player player)) return;
        Vec3 pos = player.getRootVehicle().position();
        Vec3 before = last.put(player.getUUID(), pos);
        if (before == null) return;
        Vec3 look = player.getLookAngle();
        double speed = pos.subtract(before).dot(look) * 20; // blocks per second
        if (speed < 4.5) return;
        Vec3 eye = player.getEyePosition();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                e -> e != player && e != player.getVehicle() && e.isAlive() && e.invulnerableTime <= 10)) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > 4.5 || to.normalize().dot(look) < 0.85 || !player.hasLineOfSight(target)) continue;
            if (target.hurt(player.damageSources().playerAttack(player), bonus + (float) speed * 0.8f)) {
                target.knockback(0.6, -look.x, -look.z);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            }
        }
    }
}
