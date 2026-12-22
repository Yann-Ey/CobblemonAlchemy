package io.github.yanney.cobblemonalchemy.mixin.client;

import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationGroup;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationRepository;
import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Un modèle qui cite une animation absente ferme le jeu dès qu'il la joue : vu avec Arceus de
 * Complete Cobblemon Collection 1.8.4, à son premier clignement d'yeux. On cherche alors l'animation
 * du même nom dans un autre fichier ; à défaut, le Pokémon ne bouge pas, mais le jeu continue.
 */
@Mixin(value = BedrockAnimationRepository.class, remap = false)
public abstract class MissingAnimationMixin {
    @Shadow
    @Final
    private static Map<String, BedrockAnimationGroup> animationGroups;

    @Inject(method = "getAnimation", at = @At("HEAD"), cancellable = true)
    private void cobblemonalchemy$neverCrash(String file, String name, CallbackInfoReturnable<BedrockAnimation> info) {
        if (cobblemonalchemy$exists(file, name)) return;
        BedrockAnimation found = cobblemonalchemy$elsewhere(name);
        if (found == null) {
            found = new BedrockAnimation(false, 0.05, List.of(), Map.of());
            found.setName(name);
        }
        info.setReturnValue(found);
    }

    @Inject(method = "tryGetAnimation", at = @At("HEAD"), cancellable = true)
    private void cobblemonalchemy$findElsewhere(String file, String name, CallbackInfoReturnable<BedrockAnimation> info) {
        if (cobblemonalchemy$exists(file, name)) return;
        BedrockAnimation found = cobblemonalchemy$elsewhere(name);
        if (found != null) info.setReturnValue(found);
    }

    @Unique
    private static boolean cobblemonalchemy$exists(String file, String name) {
        BedrockAnimationGroup group = animationGroups.get(file);
        return group != null && group.getAnimations().containsKey(name);
    }

    @Unique
    private static BedrockAnimation cobblemonalchemy$elsewhere(String name) {
        for (BedrockAnimationGroup group : animationGroups.values()) {
            BedrockAnimation animation = group.getAnimations().get(name);
            if (animation != null) return animation;
        }
        return null;
    }
}
