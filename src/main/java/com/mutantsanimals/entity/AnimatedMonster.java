package com.mutantsanimals.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Monster that tracks the walk cycle used by GlbMobRenderer. */
public abstract class AnimatedMonster extends Monster {

    // Client-side animation state (walk cycle phase in blocks, walk blend 0..1)
    public float walkPhase, walkPhaseO, walkBlend, walkBlendO;

    protected AnimatedMonster(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            double dx = this.getX() - this.xo;
            double dz = this.getZ() - this.zo;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            this.walkPhaseO = this.walkPhase;
            this.walkBlendO = this.walkBlend;
            this.walkPhase += speed;
            this.walkBlend += (Mth.clamp(speed * 12.0F, 0.0F, 1.0F) - this.walkBlend) * 0.4F;
        }
    }
}
