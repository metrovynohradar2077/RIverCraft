package com.rivercraft.fishing;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class OceanSky {
    private static final ResourceLocation MOON = ForgottenOcean.id("textures/environment/tidal_moon.png");
    static final ResourceLocation EFFECTS_ID = ForgottenOcean.id("forgotten_ocean");

    private OceanSky() {}

    /**
     * Custom Forgotten Ocean sky effects: draws the sky dome, stars, horizon void plane,
     * and only the single custom Tidal Moon (suppressing vanilla's square moon and sun).
     */
    public static final class Effects extends DimensionSpecialEffects.OverworldEffects {
        private VertexBuffer skyBuffer;
        private VertexBuffer starBuffer;
        private VertexBuffer darkBuffer;

        private void ensureBuffers() {
            if (skyBuffer != null) return;
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            skyBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            skyBuffer.bind();
            skyBuffer.upload(buildSkyDisc(builder, 16.0F));
            VertexBuffer.unbind();

            darkBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            darkBuffer.bind();
            darkBuffer.upload(buildSkyDisc(builder, -16.0F));
            VertexBuffer.unbind();

            starBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            starBuffer.bind();
            starBuffer.upload(buildStars(builder));
            VertexBuffer.unbind();
        }

        private static BufferBuilder.RenderedBuffer buildSkyDisc(BufferBuilder builder, float y) {
            float radius = Math.signum(y) * 512.0F;
            RenderSystem.setShader(GameRenderer::getPositionShader);
            builder.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION);
            builder.vertex(0.0D, y, 0.0D).endVertex();
            for (int deg = -180; deg <= 180; deg += 45) {
                float rad = deg * ((float) Math.PI / 180.0F);
                builder.vertex(radius * Mth.cos(rad), y, 512.0F * Mth.sin(rad)).endVertex();
            }
            return builder.end();
        }

        private static BufferBuilder.RenderedBuffer buildStars(BufferBuilder builder) {
            RandomSource random = RandomSource.create(10842L);
            RenderSystem.setShader(GameRenderer::getPositionShader);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            for (int i = 0; i < 1500; ++i) {
                double x = random.nextFloat() * 2.0F - 1.0F;
                double y = random.nextFloat() * 2.0F - 1.0F;
                double z = random.nextFloat() * 2.0F - 1.0F;
                double size = 0.15F + random.nextFloat() * 0.1F;
                double lenSq = x * x + y * y + z * z;
                if (lenSq < 1.0D && lenSq > 0.01D) {
                    double invLen = 1.0D / Math.sqrt(lenSq);
                    x *= invLen;
                    y *= invLen;
                    z *= invLen;
                    double px = x * 100.0D;
                    double py = y * 100.0D;
                    double pz = z * 100.0D;
                    double yaw = Math.atan2(x, z);
                    double sinYaw = Math.sin(yaw);
                    double cosYaw = Math.cos(yaw);
                    double pitch = Math.atan2(Math.sqrt(x * x + z * z), y);
                    double sinPitch = Math.sin(pitch);
                    double cosPitch = Math.cos(pitch);
                    double roll = random.nextDouble() * Math.PI * 2.0D;
                    double sinRoll = Math.sin(roll);
                    double cosRoll = Math.cos(roll);
                    for (int v = 0; v < 4; ++v) {
                        double u = ((v & 2) - 1) * size;
                        double w = (((v + 1) & 2) - 1) * size;
                        double ru = u * cosRoll - w * sinRoll;
                        double rw = w * cosRoll + u * sinRoll;
                        double dy = ru * sinPitch;
                        double flat = -ru * cosPitch;
                        double dx = flat * sinYaw - rw * cosYaw;
                        double dz = rw * sinYaw + flat * cosYaw;
                        builder.vertex(px + dx, py + dy, pz + dz).endVertex();
                    }
                }
            }
            return builder.end();
        }

        private static boolean blocksSky(Camera camera) {
            return camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack pose,
                                 Camera camera, Matrix4f projection, boolean isFoggy, Runnable setupFog) {
            setupFog.run();
            if (isFoggy) return true;
            FogType fogType = camera.getFluidInCamera();
            if (fogType == FogType.POWDER_SNOW || fogType == FogType.LAVA || blocksSky(camera)) return true;

            ensureBuffers();

            Vec3 sky = level.getSkyColor(camera.getPosition(), partialTick);
            float r = (float) sky.x, g = (float) sky.y, b = (float) sky.z;
            FogRenderer.levelFogColor();
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            RenderSystem.depthMask(false);
            RenderSystem.setShaderColor(r, g, b, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionShader);
            ShaderInstance skyShader = RenderSystem.getShader();
            if (skyShader != null) {
                skyBuffer.bind();
                skyBuffer.drawWithShader(pose.last().pose(), projection, skyShader);
                VertexBuffer.unbind();
            }

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            float[] sunrise = getSunriseColor(level.getTimeOfDay(partialTick), partialTick);
            if (sunrise != null) {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(90.0F));
                float tilt = Mth.sin(level.getSunAngle(partialTick)) < 0.0F ? 180.0F : 0.0F;
                pose.mulPose(Axis.ZP.rotationDegrees(tilt));
                pose.mulPose(Axis.ZP.rotationDegrees(90.0F));
                Matrix4f mat = pose.last().pose();
                buffer.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
                buffer.vertex(mat, 0.0F, 100.0F, 0.0F)
                    .color(sunrise[0], sunrise[1], sunrise[2], sunrise[3]).endVertex();
                for (int i = 0; i <= 16; ++i) {
                    float angle = i * ((float) Math.PI * 2.0F) / 16.0F;
                    float sin = Mth.sin(angle);
                    float cos = Mth.cos(angle);
                    buffer.vertex(mat, sin * 120.0F, cos * 120.0F, -cos * 40.0F * sunrise[3])
                        .color(sunrise[0], sunrise[1], sunrise[2], 0.0F).endVertex();
                }
                BufferUploader.drawWithShader(buffer.end());
                pose.popPose();
            }

            float clearSky = 1.0F - level.getRainLevel(partialTick);

            // Stars (no vanilla square moon or sun)
            RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.XP.rotationDegrees(level.getTimeOfDay(partialTick) * 360.0F));
            float stars = level.getStarBrightness(partialTick) * clearSky;
            if (stars > 0.0F) {
                RenderSystem.setShaderColor(stars, stars, stars, stars);
                FogRenderer.setupNoFog();
                starBuffer.bind();
                starBuffer.drawWithShader(pose.last().pose(), projection, GameRenderer.getPositionShader());
                VertexBuffer.unbind();
                setupFog.run();
            }
            pose.popPose();

            // Single custom Tidal Moon (rendered above stars, behind clouds)
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, clearSky);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, MOON);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-70.0F));
            pose.mulPose(Axis.XP.rotationDegrees(30.0F));
            Matrix4f moonMat = pose.last().pose();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(moonMat, -28.0F, -28.0F, -100.0F).uv(0.0F, 1.0F).endVertex();
            buffer.vertex(moonMat, 28.0F, -28.0F, -100.0F).uv(1.0F, 1.0F).endVertex();
            buffer.vertex(moonMat, 28.0F, 28.0F, -100.0F).uv(1.0F, 0.0F).endVertex();
            buffer.vertex(moonMat, -28.0F, 28.0F, -100.0F).uv(0.0F, 0.0F).endVertex();
            BufferUploader.drawWithShader(buffer.end());
            pose.popPose();

            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();

            // Dark horizon plane below eye level
            RenderSystem.setShaderColor(0.0F, 0.0F, 0.0F, 1.0F);
            var player = Minecraft.getInstance().player;
            if (player != null && skyShader != null
                && player.getEyePosition(partialTick).y - level.getLevelData().getHorizonHeight(level) < 0.0D) {
                RenderSystem.setShader(GameRenderer::getPositionShader);
                pose.pushPose();
                pose.translate(0.0F, 12.0F, 0.0F);
                darkBuffer.bind();
                darkBuffer.drawWithShader(pose.last().pose(), projection, skyShader);
                VertexBuffer.unbind();
                pose.popPose();
            }

            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.depthMask(true);
            return true;
        }
    }
}
