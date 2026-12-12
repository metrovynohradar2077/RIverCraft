package com.rivercraft.fishing;

import com.rivercraft.fishing.ShipFurnitureGeometry.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Furniture authored in Blockbench, positioned by the same plan used for interactions. */
final class ShipFurniture {
    private static final java.util.Map<Model,net.minecraft.resources.ResourceLocation> TEXTURES=
        java.util.Arrays.stream(Model.values()).collect(java.util.stream.Collectors.toUnmodifiableMap(
            model->model,model->ForgottenOcean.id("textures/ship/furniture_"+model.file+".png")));

    private ShipFurniture(){}

    static void draw(Model model,AABB bounds,float lid,boolean fire,boolean preview,boolean cabin,
                     PoseStack.Pose pose,MultiBufferSource buffers,int light){
        var mesh=model.mesh;
        var texture=TEXTURES.get(model);
        var consumer=buffers.getBuffer(preview?ShipCabinRenderType.translucent(texture):ShipCabinRenderType.create(texture));
        boolean cabinetDoor=model==Model.CABINET;
        double radians=(cabinetDoor?1.15:1.06)*lid;
        double sine=Math.sin(radians),cosine=Math.cos(radians);
        boolean grounded=model!=Model.LANTERN && model!=Model.SHELVES && model!=Model.WALL_MAP;
        for(var cube:mesh.cubes()){
            boolean embers=cube.part().equals("embers");
            if(embers && (!fire || preview))continue;
            boolean emissive=embers || cube.part().equals("glow");
            int packed=emissive?LightTexture.FULL_BRIGHT:light;
            boolean hinged=cube.part().equals("lid");
            for(var face:cube.faces())
                emit(consumer,pose,bounds,cube,face,hinged?cosine:1,hinged?sine:0,cabinetDoor && hinged,mesh,packed,emissive,preview,cabin,grounded);
        }
    }

    private static float faceShade(Direction dir){
        return switch(dir){
            case UP -> 1.00f;
            case DOWN -> 0.64f;
            case EAST, WEST -> 0.92f;
            case NORTH, SOUTH -> 0.85f;
        };
    }

    private static void emit(VertexConsumer consumer,PoseStack.Pose pose,AABB b,Cube cube,Face face,
                             double cosine,double sine,boolean swingDoorY,Mesh mesh,int light,boolean emissive,
                             boolean preview,boolean cabin,boolean grounded){
        var from=cube.from();
        var to=cube.to();
        int[] corners=switch(face.direction()){
            case NORTH->NORTH; case SOUTH->SOUTH; case WEST->WEST; case EAST->EAST; case DOWN->DOWN; case UP->UP;
        };
        double hingeX=b.minX+mesh.hingeX()*b.getXsize()/16;
        double hingeY=b.minY+mesh.hingeY()*b.getYsize()/16;
        double hingeZ=b.minZ+mesh.hingeZ()*b.getZsize()/16;
        float normalY=swingDoorY?(float)face.direction().getStepY():(float)(face.direction().getStepY()*cosine+face.direction().getStepZ()*sine);
        float baseShade=emissive||preview?1f:(float)(faceShade(face.direction())*.68+.32*(.84+normalY*.16));

        for(int i=0;i<4;i++){
            int c=corners[i];
            float localY=(c&2)==0?from[1]:to[1];
            double rx=b.minX+((c&1)==0?from[0]:to[0])*b.getXsize()/16;
            double ry=b.minY+localY*b.getYsize()/16;
            double rz=b.minZ+((c&4)==0?from[2]:to[2])*b.getZsize()/16;
            double wx,wy,wz;
            if(swingDoorY){
                double dx=rx-hingeX, dz=rz-hingeZ;
                wx=hingeX+dx*cosine+dz*sine;
                wy=ry;
                wz=hingeZ-dx*sine+dz*cosine;
            }else{
                double y=ry-hingeY, z=rz-hingeZ;
                wx=rx;
                wy=hingeY+y*cosine+z*sine;
                wz=hingeZ+z*cosine-y*sine;
            }
            float x=(float)wx;

            float cr=baseShade,cg=baseShade,cb=baseShade;
            if(!emissive && !preview){
                // Soft contact AO near the deck floor so furniture sits grounded rather than floating.
                if(grounded && localY<3.8f){
                    float ao=0.79f+0.21f*(localY/3.8f);
                    cr*=ao; cg*=ao; cb*=ao;
                }
                if(cabin){
                    // Subtle cabin corner darkening near walls and aft bulkhead.
                    float wallProx=(float)Math.max(0.0,(Math.abs(x)-1.55)/0.33);
                    float cornerAo=1f-0.06f*Math.min(1f,wallProx);
                    cr*=cornerAo; cg*=cornerAo; cb*=cornerAo;

                    cr=Math.min(1f,cr+.055f);
                    cg=Math.min(1f,cg+.025f);
                    cb*=.97f;
                }
            }

            var uv=face.uv();
            float u=uv[i==0||i==3?0:2]/64,v=uv[i<2?1:3]/64;
            consumer.vertex(pose.pose(),x,(float)wy,(float)wz)
                .color(cr,cg,cb,1f).uv(u,v).uv2(light).endVertex();
        }
    }

    private static final int[] NORTH={3,2,0,1}, SOUTH={6,7,5,4}, WEST={2,6,4,0}, EAST={7,3,1,5},
        DOWN={0,4,5,1}, UP={6,2,3,7};
}
