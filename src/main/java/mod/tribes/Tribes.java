package mod.tribes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class Tribes implements ModInitializer {
    static Properties grudges = new Properties();

    @Override
    public void onInitialize() {
        Spear.register();
        ServerLifecycleEvents.SERVER_STARTED.register(Tribes::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { save(s); War.ACTIVE.clear(); });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)
                    || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.LAVA))
                entity.addTag("tribe_farm");
            remember(entity, source.getEntity(), 10);
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> remember(entity, source.getEntity(), 25));

        // Grudges slowly fade: 1 point per minute
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) server.getPlayerList().getPlayers().forEach(War::tick);
            if (server.getTickCount() % 1200 != 0) return;
            for (String key : grudges.stringPropertyNames()) {
                int v = Integer.parseInt(grudges.getProperty(key));
                grudges.setProperty(key, Integer.toString(Math.max(0, v - 1)));
            }
            save(server);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("tribes")
            .then(Commands.literal("attack").requires(src -> src.hasPermission(2)).executes(c -> {
                // testing: skip the wait
                ServerPlayer p = c.getSource().getPlayerOrException();
                War.ACTIVE.getOrDefault(p.getUUID(), java.util.List.of()).forEach(w -> w.next = 0);
                return 1;
            }))
            .executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                for (String tribe : NAMES) {
                    int g = grudge(tribe, p);
                    p.sendSystemMessage(Component.literal(tribe + ": " + mood(g) + " (" + g + ")"));
                }
                return 1;
            })));
    }

    static final String[] NAMES = {"zombie", "skeleton", "creeper", "spider", "golem", "wolf", "silverfish", "enderman", "witch", "pillager"};
    static final EntityType<?>[][] KINDS = {
        {EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER},
        {EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED},
        {EntityType.CREEPER}, {EntityType.SPIDER, EntityType.CAVE_SPIDER}, {EntityType.IRON_GOLEM},
        {EntityType.WOLF}, {EntityType.SILVERFISH}, {EntityType.ENDERMAN}, {EntityType.WITCH}, {EntityType.PILLAGER}};

    static String tribe(Entity e) {
        if (e instanceof TamableAnimal pet && pet.isTame()) return null;
        for (int i = 0; i < KINDS.length; i++)
            for (EntityType<?> t : KINDS[i]) if (e.getType() == t) return NAMES[i];
        return null;
    }

    static EntityType<?> soldier(String tribe) {
        return KINDS[java.util.Arrays.asList(NAMES).indexOf(tribe)][0];
    }

    // Kills from spawners, drop towers, drowning or crowded pens are farming
    static boolean farmed(LivingEntity e) {
        return e.getTags().contains("tribe_farm")
            || e.level().getEntitiesOfClass(Mob.class, e.getBoundingBox().inflate(1), m -> m.getType() == e.getType()).size() > 6;
    }

    static int grudge(String tribe, ServerPlayer p) {
        return Integer.parseInt(grudges.getProperty(tribe + "." + p.getUUID(), "0"));
    }

    static String mood(int g) { return g >= 50 ? "angry" : g >= 20 ? "wary" : "calm"; }

    public static boolean mayAttack(Mob mob, ServerPlayer p) {
        String tribe = tribe(mob);
        return tribe == null || mob.getTags().contains("tribe_war") || grudge(tribe, p) >= 50 || mob.getLastHurtByMob() == p;
    }

    static void remember(LivingEntity victim, Entity attacker, int points) {
        String tribe = tribe(victim);
        if (tribe == null || !(attacker instanceof ServerPlayer p) || victim.getTags().contains("tribe_war") || farmed(victim)) return;
        // Hitting back at a mob that is already attacking you is self-defence
        if (victim instanceof Mob m && m.getTarget() == p) return;
        int old = grudge(tribe, p);
        int now = old + points;
        if (now >= 100) {
            now = 60;
            War.declare(p, tribe);
        } else if (!mood(old).equals(mood(now))) {
            p.sendSystemMessage(Component.literal("The " + tribe + " tribe is now " + mood(now) + " with you."));
        }
        grudges.setProperty(tribe + "." + p.getUUID(), Integer.toString(now));
        save(p.getServer());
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
