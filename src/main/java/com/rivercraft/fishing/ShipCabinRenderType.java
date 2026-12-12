package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;

/** Normal-free entity surface: camera pitch cannot change cabin face shading. */
final class ShipCabinRenderType extends RenderType {
    private static ShaderInstance shader;
    private static final java.util.function.Function<ResourceLocation,RenderType> SOLID =
        net.minecraft.Util.memoize(texture->layer(texture,false));
    private static final java.util.function.Function<ResourceLocation,RenderType> TRANSLUCENT =
        net.minecraft.Util.memoize(texture->layer(texture,true));
    private ShipCabinRenderType() {
        super("rivercraft_cabin_stable",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,true,false,()->{},()->{});
    }

    static RenderType create(ResourceLocation texture) {
        return SOLID.apply(texture);
    }
    static RenderType translucent(ResourceLocation texture) {
        return TRANSLUCENT.apply(texture);
    }
    static void register(RegisterShadersEvent event) throws java.io.IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ForgottenOcean.id("ship_cabin"),
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP),value->shader=value);
    }
    private static RenderType layer(ResourceLocation texture,boolean translucent) {
        return RenderType.create("rivercraft_cabin_stable",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,VertexFormat.Mode.QUADS,256,true,translucent,
            RenderType.CompositeState.builder()
                .setShaderState(new ShaderStateShard(()->shader))
                .setTextureState(new RenderStateShard.TextureStateShard(texture,false,false))
                .setTransparencyState(translucent?TRANSLUCENT_TRANSPARENCY:NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setLightmapState(LIGHTMAP)
                .createCompositeState(true));
    }

    /** Keep baked item values while supplying only fields present in the cabin format. */
    record FlatItem(com.mojang.blaze3d.vertex.VertexConsumer target) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public FlatItem vertex(double x,double y,double z){target.vertex(x,y,z);return this;}
        @Override public FlatItem color(int r,int g,int b,int a){target.color(r,g,b,a);return this;}
        @Override public FlatItem uv(float u,float v){target.uv(u,v);return this;}
        @Override public FlatItem uv2(int u,int v){target.uv2(u,v);return this;}
        @Override public FlatItem overlayCoords(int u,int v){return this;}
        @Override public FlatItem normal(float x,float y,float z){return this;}
        @Override public void endVertex(){target.endVertex();}
        @Override public void defaultColor(int r,int g,int b,int a){target.defaultColor(r,g,b,a);}
        @Override public void unsetDefaultColor(){target.unsetDefaultColor();}
    }
}
