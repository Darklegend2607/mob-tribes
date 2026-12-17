package mod.tribes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class Tribes implements ModInitializer {
    static Properties grudges = new Properties();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(Tribes::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(Tribes::save);

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            remember(entity, source.getEntity(), 10);
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> remember(entity, source.getEntity(), 25));

        // Grudges slowly fade: 1 point per minute
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 1200 != 0) return;
            for (String key : grudges.stringPropertyNames()) {
                int v = Integer.parseInt(grudges.getProperty(key));
                grudges.setProperty(key, Integer.toString(Math.max(0, v - 1)));
            }
            save(server);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("tribes").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                for (String tribe : new String[]{"zombie", "skeleton", "creeper"}) {
                    int g = grudge(tribe, p);
                    p.sendSystemMessage(Component.literal(tribe + ": " + mood(g) + " (" + g + ")"));
                }
                return 1;
            })));
    }

    static String tribe(Entity e) {
        EntityType<?> t = e.getType();
        if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.DROWNED || t == EntityType.ZOMBIE_VILLAGER) return "zombie";
        if (t == EntityType.SKELETON || t == EntityType.STRAY || t == EntityType.BOGGED) return "skeleton";
        if (t == EntityType.CREEPER) return "creeper";
        return null;
    }

    static int grudge(String tribe, ServerPlayer p) {
        return Integer.parseInt(grudges.getProperty(tribe + "." + p.getUUID(), "0"));
    }

    static String mood(int g) { return g >= 50 ? "angry" : g >= 20 ? "wary" : "calm"; }

    public static boolean mayAttack(Mob mob, ServerPlayer p) {
        String tribe = tribe(mob);
        return tribe == null || grudge(tribe, p) >= 50 || mob.getLastHurtByMob() == p;
    }

    static void remember(LivingEntity victim, Entity attacker, int points) {
        String tribe = tribe(victim);
        if (tribe == null || !(attacker instanceof ServerPlayer p)) return;
        // Hitting back at a mob that is already attacking you is self-defence
        if (victim instanceof Mob m && m.getTarget() == p) return;
        int old = grudge(tribe, p);
        int now = old + points;
        if (now >= 100) {
            now = 60;
            raid(p, tribe);
        } else if (!mood(old).equals(mood(now))) {
            p.sendSystemMessage(Component.literal("The " + tribe + " tribe is now " + mood(now) + " with you."));
        }
        grudges.setProperty(tribe + "." + p.getUUID(), Integer.toString(now));
        save(p.getServer());
    }

    static void raid(ServerPlayer p, String tribe) {
        ServerLevel level = p.serverLevel();
        EntityType<? extends Mob> type = tribe.equals("zombie") ? EntityType.ZOMBIE
            : tribe.equals("skeleton") ? EntityType.SKELETON : EntityType.CREEPER;
        p.sendSystemMessage(Component.literal("RAGE! The " + tribe + " tribe sends a war party!"));
        for (int i = 0; i < 8; i++) {
            Mob mob = type.create(level);
            if (mob == null) continue;
            double angle = i * Math.PI / 4;
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                p.blockPosition().offset((int) (Math.cos(angle) * 16), 0, (int) (Math.sin(angle) * 16)));
            mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
            if (!tribe.equals("creeper")) mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            if (i == 0) {
                mob.setCustomName(Component.literal(tribe + " chief"));
                mob.setCustomNameVisible(true);
                mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
                mob.setHealth(60);
            }
            level.addFreshEntity(mob);
            // set after adding, with the grudge already high enough to allow it
            grudges.setProperty(tribe + "." + p.getUUID(), "60");
            mob.setTarget(p);
        }
    }

    static Path file(MinecraftServer s) { return s.getWorldPath(LevelResource.ROOT).resolve("mobtribes.properties"); }

    static void load(MinecraftServer s) {
        grudges = new Properties();
        if (!Files.exists(file(s))) return;
        try (var in = Files.newInputStream(file(s))) { grudges.load(in); }
        catch (IOException e) { throw new RuntimeException(e); }
    }

    static void save(MinecraftServer s) {
        try (var out = Files.newOutputStream(file(s))) { grudges.store(out, "Mob Tribes"); }
        catch (IOException e) { throw new RuntimeException(e); }
    }
}
