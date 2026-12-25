package com.github.dumann089.theatricalextralights.mixin.client.shimmer;

import com.lowdragmc.shimmer.client.postprocessing.PostProcessing;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Troca a cadeia de pós-processamento do bloom do Shimmer pela versão mais macia do mod
 * ({@code shaders/post/bloom_unreal_smooth.json}): alvo bilinear na primeira passada, o dobro de passadas de blur
 * em cada nível e composição com filtro em tenda. Isso tira o aspecto pixelado do brilho. Os alvos e os programas
 * são os do próprio Shimmer; só o arquivo da cadeia e o composite mudam.
 */
@Mixin(value = PostProcessing.class, remap = false)
public abstract class PostProcessingBloomMixin {

    @Shadow
    @Final
    @Mutable
    private ResourceLocation shader;

    @Inject(method = "<init>(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;)V", at = @At("RETURN"))
    private void tel$smoothBloomChain(String name, ResourceLocation original, CallbackInfo ci) {
        if ("bloom_unreal".equals(name)) {
            // Criado aqui de propósito: o Shimmer instancia o PostProcessing no próprio inicializador estático,
            // que roda antes dos campos estáticos adicionados pelo mixin (eles ainda seriam null).
            this.shader = new ResourceLocation("theatricalextralights", "shaders/post/bloom_unreal_smooth.json");
        }
    }
}
