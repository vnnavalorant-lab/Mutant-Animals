package com.mutantsanimals.client;

import com.mutantsanimals.MutantsAnimals;
import com.mutantsanimals.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MutantsAnimals.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BIRD_2027.get(),
                context -> new GlbMobRenderer<>(context, "bird2027", 1.0F, 2.5F, 0.0F));
        event.registerEntityRenderer(ModEntities.SEAL_2029.get(),
                context -> new GlbMobRenderer<>(context, "seal2029", 1.5F, 4.15F, 0.0F));
        event.registerEntityRenderer(ModEntities.LION_2029.get(),
                context -> new GlbMobRenderer<>(context, "lion2029", 1.3F, 3.4F, -0.09F));
    }
}
