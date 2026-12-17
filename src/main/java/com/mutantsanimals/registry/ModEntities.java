package com.mutantsanimals.registry;

import com.mutantsanimals.MutantsAnimals;
import com.mutantsanimals.entity.Bird2027Entity;
import com.mutantsanimals.entity.Lion2029Entity;
import com.mutantsanimals.entity.Seal2029Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MutantsAnimals.MODID);

    public static final RegistryObject<EntityType<Bird2027Entity>> BIRD_2027 = ENTITIES.register("bird2027",
            () -> EntityType.Builder.of(Bird2027Entity::new, MobCategory.MONSTER)
                    .sized(0.8F, 1.2F)
                    .clientTrackingRange(8)
                    .build("bird2027"));

    public static final RegistryObject<EntityType<Seal2029Entity>> SEAL_2029 = ENTITIES.register("seal2029",
            () -> EntityType.Builder.of(Seal2029Entity::new, MobCategory.MONSTER)
                    .sized(1.0F, 0.95F)
                    .clientTrackingRange(8)
                    .build("seal2029"));

    public static final RegistryObject<EntityType<Lion2029Entity>> LION_2029 = ENTITIES.register("lion2029",
            () -> EntityType.Builder.of(Lion2029Entity::new, MobCategory.MONSTER)
                    .sized(0.9F, 1.1F)
                    .clientTrackingRange(8)
                    .build("lion2029"));
}
