package mod.tribes.mixin;

import mod.tribes.Tribes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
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
}
