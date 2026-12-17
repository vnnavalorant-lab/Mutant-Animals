package com.mutantsanimals.registry;

import com.mutantsanimals.MutantsAnimals;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MutantsAnimals.MODID);

    public static final RegistryObject<Item> BIRD_2027_SPAWN_EGG = ITEMS.register("bird2027_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.BIRD_2027, 0x4A6B3A, 0xE0B040, new Item.Properties()));

    public static final RegistryObject<Item> SEAL_2029_SPAWN_EGG = ITEMS.register("seal2029_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.SEAL_2029, 0x5F6664, 0xD93A5E, new Item.Properties()));

    public static final RegistryObject<Item> LION_2029_SPAWN_EGG = ITEMS.register("lion2029_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.LION_2029, 0xD98A2B, 0x6E2410, new Item.Properties()));
}
