package mod.tribes.mixin;

import mod.tribes.Spear;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class LungeMixin {
    // A jab arrives as a swing, even when it misses
    @Inject(method = "swing", at = @At("HEAD"))
    private void mobtribes$lunge(InteractionHand hand, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND) Spear.lunge((ServerPlayer) (Object) this);
    }
}
