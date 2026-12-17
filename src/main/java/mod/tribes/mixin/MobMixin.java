package mod.tribes.mixin;

import mod.tribes.Tribes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public class MobMixin {
    // Tribe mobs stay neutral unless they have a reason to attack
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void mobtribes$stayNeutral(LivingEntity target, CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (target instanceof ServerPlayer player && !Tribes.mayAttack(self, player)) ci.cancel();
    }

    // Remember which mobs came from spawners, so farms don't start wars
    @Inject(method = "finalizeSpawn", at = @At("HEAD"))
    private void mobtribes$markSpawner(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                       SpawnGroupData data, CallbackInfoReturnable<SpawnGroupData> cir) {
        if (type == MobSpawnType.SPAWNER || type == MobSpawnType.TRIAL_SPAWNER) ((Mob) (Object) this).addTag("tribe_farm");
    }
}
