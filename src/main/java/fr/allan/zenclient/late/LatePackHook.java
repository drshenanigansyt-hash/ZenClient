package fr.allan.zenclient.late;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Only used by the late injector (it is in {@code zenclient.late.json}, not in the mixin config Fabric reads): adds
 * ZenClient's resources (sounds, fonts, translations) to the packs the game loads. Fabric does that for a mod in the
 * mods folder; an injected jar is not one.
 */
@Mixin(PackRepository.class)
public abstract class LatePackHook {
    @Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true)
    private void zenclient$latePack(CallbackInfoReturnable<List<PackResources>> cir) {
        PackResources extra = LatePack.resources();
        if (extra != null) {
            List<PackResources> list = new ArrayList<>(cir.getReturnValue());
            list.add(extra);
            cir.setReturnValue(list);
        }
    }
}
