package com.mutantsanimals.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.mutantsanimals.MutantsAnimals;
import com.mutantsanimals.client.glb.GlbModel;
import com.mutantsanimals.entity.AnimatedMonster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.io.InputStream;
import java.util.Optional;

/** Renders a mob from its animated .glb model using CPU skinning. */
public class GlbMobRenderer<T extends AnimatedMonster> extends EntityRenderer<T> {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final ResourceLocation texture;
    private final ResourceLocation modelLocation;

    private final float scale;
    private final float offsetX;

    // Lazily loaded (render thread only); renderers are recreated on resource reload
    private GlbModel model;
    private boolean loadFailed;
    private GlbModel.Pose poseIdle, poseWalk, poseAttack;
    private float[] outPos, outNrm;

    public GlbMobRenderer(EntityRendererProvider.Context context, String name, float shadowRadius) {
        this(context, name, shadowRadius, 1.0F, 0.0F);
    }

    /** offsetX is in model units and is applied before scaling, to center off-center models. */
    public GlbMobRenderer(EntityRendererProvider.Context context, String name, float shadowRadius,
                          float scale, float offsetX) {
        super(context);
        this.scale = scale;
        this.offsetX = offsetX;
        this.texture = new ResourceLocation(MutantsAnimals.MODID, "textures/entity/" + name + ".png");
        this.modelLocation = new ResourceLocation(MutantsAnimals.MODID, "glb/" + name + ".glb");
        this.shadowRadius = shadowRadius;
    }

    private GlbModel getModel() {
        if (model != null) return model;
        if (loadFailed) return null;
        try {
            Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(modelLocation);
            if (res.isEmpty()) throw new IllegalStateException("Missing resource " + modelLocation);
            try (InputStream in = res.get().open()) {
                model = GlbModel.load(in);
            }
            poseIdle = model.createPose();
            poseWalk = model.createPose();
            poseAttack = model.createPose();
            outPos = new float[model.vertexCount * 3];
            outNrm = new float[model.vertexCount * 3];
            LOGGER.info("[MutantsAnimals] Loaded {} ({} vertices)", modelLocation, model.vertexCount);
        } catch (Exception e) {
            LOGGER.error("[MutantsAnimals] Failed to load {}", modelLocation, e);
            loadFailed = true;
        }
        return model;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return texture;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        GlbModel m = getModel();
        if (m != null) {
            float age = entity.tickCount + partialTick;

            // ---- choose / blend animations: idle <- walk <- attack
            float walkWeight = Mth.lerp(partialTick, entity.walkBlendO, entity.walkBlend);
            float walkTime = Mth.lerp(partialTick, entity.walkPhaseO, entity.walkPhase) * 1.4F / scale;
            float attack = entity.getAttackAnim(partialTick); // 0..1 while swinging
            float attackWeight = attack > 0.0F ? Mth.clamp(Mth.sin(attack * Mth.PI) * 3.0F, 0.0F, 1.0F) : 0.0F;

            GlbModel.Clip idle = m.getClip("idle");
            GlbModel.Clip walk = m.getClip("walk");
            GlbModel.Clip atk = m.getClip("attack");

            m.sample(idle, age / 20.0F, poseIdle);
            if (walkWeight > 0.0F) {
                m.sample(walk, walkTime, poseWalk);
                m.blend(poseIdle, poseWalk, walkWeight, poseIdle);
            }
            if (attackWeight > 0.0F && atk != null) {
                m.sample(atk, attack * atk.duration, poseAttack);
                m.blend(poseIdle, poseAttack, attackWeight, poseIdle);
            }
            m.computeSkin(poseIdle);
            m.skinVertices(poseIdle, outPos, outNrm);

            // ---- transform: model faces +Z, entity yaw 0 faces +Z (south)
            poseStack.pushPose();
            float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            if (entity.deathTime > 0) {
                float f = ((float) entity.deathTime + partialTick - 1.0F) / 20.0F * 1.6F;
                f = Math.min(Mth.sqrt(f), 1.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(f * 90.0F));
            }

            poseStack.scale(scale, scale, scale);
            poseStack.translate(offsetX, 0.0F, 0.0F);

            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
            int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
            PoseStack.Pose last = poseStack.last();
            Matrix4f mat = last.pose();
            Matrix3f nm = last.normal();
            int[] idx = m.indices;
            for (int i = 0; i + 2 < idx.length; i += 3) {
                int a = idx[i], b = idx[i + 1], c = idx[i + 2];
                // entity render types use QUADS: emit each triangle as a degenerate quad
                vertex(vc, mat, nm, m, a, overlay, packedLight);
                vertex(vc, mat, nm, m, b, overlay, packedLight);
                vertex(vc, mat, nm, m, c, overlay, packedLight);
                vertex(vc, mat, nm, m, c, overlay, packedLight);
            }
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f nm, GlbModel m, int i, int overlay, int light) {
        vc.vertex(mat, outPos[i * 3], outPos[i * 3 + 1], outPos[i * 3 + 2])
                .color(255, 255, 255, 255)
                .uv(m.uvs[i * 2], m.uvs[i * 2 + 1])
                .overlayCoords(overlay)
                .uv2(light)
                .normal(nm, outNrm[i * 3], outNrm[i * 3 + 1], outNrm[i * 3 + 2])
                .endVertex();
    }
}
