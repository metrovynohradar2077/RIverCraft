package com.rivercraft.fishing;

import static com.rivercraft.fishing.ShipDeck.BRONZE;
import static com.rivercraft.fishing.ShipDeck.CANVAS;
import static com.rivercraft.fishing.ShipDeck.GLASS;
import static com.rivercraft.fishing.ShipDeck.GOLD;
import static com.rivercraft.fishing.ShipDeck.IRON;
import static com.rivercraft.fishing.ShipDeck.PLANKS;
import static com.rivercraft.fishing.ShipDeck.TEAL;
import static com.rivercraft.fishing.ShipDeck.WOOD;
import com.rivercraft.fishing.ShipFurnitureGeometry.Model;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;

public final class ShipRenderer extends EntityRenderer<FishingShip> {
    private static final ResourceLocation ATLAS=ForgottenOcean.id("textures/entity/fishing_ship.png");
    private static final ResourceLocation SHADOW=ForgottenOcean.id("textures/entity/cabin_shadow.png");
    private static final ResourceLocation LANTERN_HALO=ForgottenOcean.id("textures/entity/lantern_halo.png");
    // Normal-free shader keeps cabin & hold interiors consistently lit regardless of camera pitch.
    private static final RenderType CABIN_RENDER=ShipCabinRenderType.create(ATLAS);
    private static final RenderType CABIN_ITEMS=ShipCabinRenderType.create(
        net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);

    /**
     * Baked, coordinate-locked seamless mesh (replaces 1x1x1 randomized ModelPart boxes).
     * Eliminates 1-block grid seams, keeps constant 16px/block texel density, prevents cross-band
     * texture bleeding, and aligns interior wall/ceiling shading cleanly with furniture.
     */
    private static final class SeamlessMesh {
        private record Quad(float[] x,float[] y,float[] z,float[] u,float[] v,
                            float r,float g,float b,float nx,float ny,float nz) {}
        private final List<Quad> quads=new ArrayList<>();

        void addBox(int material,AABB b,boolean interiorShade){
            addBox(material,b,interiorShade,0,0,0,0x3F);
        }

        void addBox(int material,AABB b,boolean interiorShade,double ox,double oy,double oz,int faceMask){
            double x0=b.minX,y0=b.minY,z0=b.minZ,x1=b.maxX,y1=b.maxY,z1=b.maxZ;
            if(x1-x0<=1e-6 || y1-y0<=1e-6 || z1-z0<=1e-6)return;
            // Face mask bits: 0=DOWN, 1=UP, 2=NORTH(-Z), 3=SOUTH(+Z), 4=WEST(-X), 5=EAST(+X)
            if((faceMask&(1<<0))!=0)emitFace(material,Direction.DOWN,x0,y0,z0,x1,y0,z1,interiorShade,ox,oy,oz);
            if((faceMask&(1<<1))!=0)emitFace(material,Direction.UP,x0,y1,z0,x1,y1,z1,interiorShade,ox,oy,oz);
            if((faceMask&(1<<2))!=0)emitFace(material,Direction.NORTH,x0,y0,z0,x1,y1,z0,interiorShade,ox,oy,oz);
            if((faceMask&(1<<3))!=0)emitFace(material,Direction.SOUTH,x0,y0,z1,x1,y1,z1,interiorShade,ox,oy,oz);
            if((faceMask&(1<<4))!=0)emitFace(material,Direction.WEST,x0,y0,z0,x0,y1,z1,interiorShade,ox,oy,oz);
            if((faceMask&(1<<5))!=0)emitFace(material,Direction.EAST,x1,y0,z0,x1,y1,z1,interiorShade,ox,oy,oz);
        }

        private void emitFace(int material,Direction dir,double x0,double y0,double z0,double x1,double y1,double z1,
                              boolean interiorShade,double ox,double oy,double oz){
            float shade=interiorShade?interiorFaceShade(dir):exteriorFaceShade(dir);
            float warmR=interiorShade?Math.min(1f,shade*1.03f):shade;
            float warmG=interiorShade?Math.min(1f,shade*1.005f):shade;
            float warmB=interiorShade?shade*0.97f:shade;
            // Apply subtle sky-fill to exterior normals so walls & undersides stay smooth and readable at all 360° ship headings.
            float nx, ny, nz;
            if(interiorShade){
                nx=dir.getStepX(); ny=dir.getStepY(); nz=dir.getStepZ();
            }else if(dir==Direction.UP){
                nx=0f; ny=1f; nz=0f;
            }else if(dir==Direction.DOWN){
                nx=0f; ny=0.22f; nz=0f;
            }else{
                nx=dir.getStepX()*0.933f; ny=0.36f; nz=dir.getStepZ()*0.933f;
            }
            // Tile across the full 256px horizontal atlas width (16 blocks at 16px/block) and 64px vertical band (4 blocks)
            // so rich board-to-board wood grain & seams stay crisp with zero repetition and zero band bleeding (§8).
            double bandV0=(material*64.0+0.5)/512.0;
            double bandVSpan=63.0/512.0;
            double periodU=16.0; // 256px = 16 blocks at 16px/block
            double periodV=4.0;  // 64px = 4 blocks at 16px/block

            if(dir==Direction.UP || dir==Direction.DOWN){
                // Horizontal surfaces: planks run longitudinally along Z (U=Z, V=X)
                for(double sz=z0;sz<z1-1e-6;){
                    double nextZ=Math.min(z1,Math.floor((sz+oz)/periodU+1e-6+1.0)*periodU-oz);
                    if(nextZ<=sz+1e-6)nextZ=Math.min(z1,sz+periodU);
                    double uz0=modNorm(sz+oz,periodU), uz1=uz0+(nextZ-sz)/periodU;
                    for(double sx=x0;sx<x1-1e-6;){
                        double nextX=Math.min(x1,Math.floor((sx+ox)/periodV+1e-6+1.0)*periodV-ox);
                        if(nextX<=sx+1e-6)nextX=Math.min(x1,sx+periodV);
                        double vx0=modNorm(sx+ox,periodV), vx1=vx0+(nextX-sx)/periodV;
                        float u0=(float)uz0, u1=(float)uz1;
                        float v0=(float)(bandV0+vx0*bandVSpan), v1=(float)(bandV0+vx1*bandVSpan);
                        if(dir==Direction.UP){
                            addQuad((float)sx,(float)y0,(float)sz, (float)sx,(float)y0,(float)nextZ,
                                (float)nextX,(float)y0,(float)nextZ, (float)nextX,(float)y0,(float)sz,
                                u0,v0, u1,v0, u1,v1, u0,v1, warmR,warmG,warmB, nx,ny,nz);
                        }else{
                            addQuad((float)sx,(float)y0,(float)nextZ, (float)sx,(float)y0,(float)sz,
                                (float)nextX,(float)y0,(float)sz, (float)nextX,(float)y0,(float)nextZ,
                                u1,v0, u0,v0, u0,v1, u1,v1, warmR,warmG,warmB, nx,ny,nz);
                        }
                        sx=nextX;
                    }
                    sz=nextZ;
                }
            }else if(dir==Direction.EAST || dir==Direction.WEST){
                // Side hull & cabin walls: horizontal planks run along Z (U=Z, V=Y)
                for(double sz=z0;sz<z1-1e-6;){
                    double nextZ=Math.min(z1,Math.floor((sz+oz)/periodU+1e-6+1.0)*periodU-oz);
                    if(nextZ<=sz+1e-6)nextZ=Math.min(z1,sz+periodU);
                    double uz0=modNorm(sz+oz,periodU), uz1=uz0+(nextZ-sz)/periodU;
                    for(double sy=y0;sy<y1-1e-6;){
                        double nextY=Math.min(y1,Math.floor((sy+oy)/periodV+1e-6+1.0)*periodV-oy);
                        if(nextY<=sy+1e-6)nextY=Math.min(y1,sy+periodV);
                        double vy0=modNorm(sy+oy,periodV), vy1=vy0+(nextY-sy)/periodV;
                        float u0=(float)uz0, u1=(float)uz1;
                        float v0=(float)(bandV0+vy0*bandVSpan), v1=(float)(bandV0+vy1*bandVSpan);
                        if(dir==Direction.EAST){
                            addQuad((float)x0,(float)nextY,(float)sz, (float)x0,(float)nextY,(float)nextZ,
                                (float)x0,(float)sy,(float)nextZ, (float)x0,(float)sy,(float)sz,
                                u0,v1, u1,v1, u1,v0, u0,v0, warmR,warmG,warmB, nx,ny,nz);
                        }else{
                            addQuad((float)x0,(float)nextY,(float)nextZ, (float)x0,(float)nextY,(float)sz,
                                (float)x0,(float)sy,(float)sz, (float)x0,(float)sy,(float)nextZ,
                                u1,v1, u0,v1, u0,v0, u1,v0, warmR,warmG,warmB, nx,ny,nz);
                        }
                        sy=nextY;
                    }
                    sz=nextZ;
                }
            }else{
                // Fore/aft bulkheads & transoms: horizontal planks run along X (U=X, V=Y)
                for(double sx=x0;sx<x1-1e-6;){
                    double nextX=Math.min(x1,Math.floor((sx+ox)/periodU+1e-6+1.0)*periodU-ox);
                    if(nextX<=sx+1e-6)nextX=Math.min(x1,sx+periodU);
                    double ux0=modNorm(sx+ox,periodU), ux1=ux0+(nextX-sx)/periodU;
                    for(double sy=y0;sy<y1-1e-6;){
                        double nextY=Math.min(y1,Math.floor((sy+oy)/periodV+1e-6+1.0)*periodV-oy);
                        if(nextY<=sy+1e-6)nextY=Math.min(y1,sy+periodV);
                        double vy0=modNorm(sy+oy,periodV), vy1=vy0+(nextY-sy)/periodV;
                        float u0=(float)ux0, u1=(float)ux1;
                        float v0=(float)(bandV0+vy0*bandVSpan), v1=(float)(bandV0+vy1*bandVSpan);
                        if(dir==Direction.SOUTH){
                            addQuad((float)sx,(float)nextY,(float)z0, (float)nextX,(float)nextY,(float)z0,
                                (float)nextX,(float)sy,(float)z0, (float)sx,(float)sy,(float)z0,
                                u0,v1, u1,v1, u1,v0, u0,v0, warmR,warmG,warmB, nx,ny,nz);
                        }else{
                            addQuad((float)nextX,(float)nextY,(float)z0, (float)sx,(float)nextY,(float)z0,
                                (float)sx,(float)sy,(float)z0, (float)nextX,(float)sy,(float)z0,
                                u1,v1, u0,v1, u0,v0, u1,v0, warmR,warmG,warmB, nx,ny,nz);
                        }
                        sy=nextY;
                    }
                    sx=nextX;
                }
            }
        }

        private static double modNorm(double v,double period){
            double m=v%period;
            if(m<0)m+=period;
            if(m>=period-1e-9)m=0;
            return m/period;
        }

        private static float interiorFaceShade(Direction dir){
            return switch(dir){
                case UP -> 1.00f;
                case EAST, WEST -> 0.91f;
                case NORTH, SOUTH -> 0.87f;
                case DOWN -> 0.82f;
            };
        }

        private static float exteriorFaceShade(Direction dir){
            return switch(dir){
                case UP -> 1.00f;
                case EAST, WEST -> 0.97f;
                case NORTH, SOUTH -> 0.93f;
                case DOWN -> 0.88f;
            };
        }

        private void addQuad(float x0,float y0,float z0,float x1,float y1,float z1,
                             float x2,float y2,float z2,float x3,float y3,float z3,
                             float u0,float v0,float u1,float v1,float u2,float v2,float u3,float v3,
                             float r,float g,float b,float nx,float ny,float nz){
            quads.add(new Quad(new float[]{x0,x1,x2,x3},new float[]{y0,y1,y2,y3},new float[]{z0,z1,z2,z3},
                new float[]{u0,u1,u2,u3},new float[]{v0,v1,v2,v3},r,g,b,nx,ny,nz));
        }

        void renderExterior(PoseStack.Pose pose,VertexConsumer vb,int light,float tr,float tg,float tb,float alpha){
            var mat=pose.pose();
            var norm=pose.normal();
            for(var q:quads){
                float r=q.r*tr, g=q.g*tg, b=q.b*tb;
                for(int i=0;i<4;i++){
                    vb.vertex(mat,q.x[i],q.y[i],q.z[i]).color(r,g,b,alpha)
                        .uv(q.u[i],q.v[i]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(norm,q.nx,q.ny,q.nz).endVertex();
                }
            }
        }

        void renderInterior(PoseStack.Pose pose,VertexConsumer vb,int light){
            var mat=pose.pose();
            for(var q:quads){
                for(int i=0;i<4;i++){
                    vb.vertex(mat,q.x[i],q.y[i],q.z[i]).color(q.r,q.g,q.b,1f)
                        .uv(q.u[i],q.v[i]).uv2(light).endVertex();
                }
            }
        }

        void renderMask(PoseStack.Pose pose,VertexConsumer vb,int light){
            var mat=pose.pose();
            var norm=pose.normal();
            for(var q:quads){
                for(int i=0;i<4;i++){
                    vb.vertex(mat,q.x[i],q.y[i],q.z[i]).color(1f,1f,1f,1f)
                        .uv(q.u[i],q.v[i]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(norm,q.nx,q.ny,q.nz).endVertex();
                }
            }
        }
    }

    private final SeamlessMesh[] models={build(1,false),build(2,false),build(3,false),build(4,false)};
    private final SeamlessMesh[] cabinShells={null,null,build(3,true),build(4,true)};
    private final SeamlessMesh[][] holds={null,null,buildHold(3),buildHold(4)};
    private final SeamlessMesh[] masks={waterMask(1),waterMask(2),waterMask(3),waterMask(4)};
    ShipRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0f;}
    @Override public ResourceLocation getTextureLocation(FishingShip ship){return ATLAS;}
    @Override protected int getSkyLightLevel(FishingShip ship,net.minecraft.core.BlockPos pos){
        int deckUp=ship.tier()>=3?4:2;
        return Math.max(super.getSkyLightLevel(ship,pos),super.getSkyLightLevel(ship,pos.above(deckUp)));
    }
    @Override protected int getBlockLightLevel(FishingShip ship,net.minecraft.core.BlockPos pos){
        int deckUp=ship.tier()>=3?4:2;
        int base=Math.max(super.getBlockLightLevel(ship,pos),super.getBlockLightLevel(ship,pos.above(deckUp)));
        return ship.has(Ships.Rig.LANTERN)?Math.max(base,8):base;
    }

    private static void box(SeamlessMesh mesh,int material,AABB b,boolean interior){
        mesh.addBox(material,b,interior);
    }
    private static void box(SeamlessMesh mesh,int material,double x,double y,double z,double xx,double yy,double zz,boolean interior){
        mesh.addBox(material,new AABB(x,y,z,xx,yy,zz),interior);
    }

    private static SeamlessMesh build(int tier,boolean cabinOnly){
        var plan=ShipDeck.plan(tier);
        double deck=ShipDeck.floor(tier),cabinShift=ShipDeck.cabinShift(tier);
        var mesh=new SeamlessMesh();
        for(var piece:plan.structure()){
            var b=piece.bounds();
            if(plan.interior().solid().contains(piece))continue;
            // Lower-deck floor planks belong solely to interior pass.
            if(tier>=3 && b.maxY==ShipDeck.HOLD_FLOOR){
                if(cabinOnly)box(mesh,piece.material(),b,true);
                continue;
            }
            // Split cabinShell faces cleanly between world-lit exterior (matching hull day & night, §9)
            // and warm lantern-lit interior (CABIN_RENDER)!
            int shellIdx=tier>=3?plan.cabinShell().indexOf(b):-1;
            if(shellIdx>=0){
                if(shellIdx==6){
                    // Cabin roof: exterior owns top, perimeter edges & overhanging outer eaves; interior owns inner ceiling DOWN face!
                    double aftIn=-plan.halfLength()+.36, doorIn=-3.83+cabinShift;
                    if(!cabinOnly){
                        mesh.addBox(piece.material(),b,false,0,0,0,0x3F & ~(1<<0));
                        // Exterior underside of overhanging roof eaves (outside the cabin walls)
                        mesh.addBox(piece.material(),new AABB(b.minX,b.minY,b.minZ,-1.88,b.maxY,b.maxZ),false,0,0,0,1<<0);
                        mesh.addBox(piece.material(),new AABB(1.88,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ),false,0,0,0,1<<0);
                        mesh.addBox(piece.material(),new AABB(-1.88,b.minY,b.minZ,1.88,b.maxY,aftIn),false,0,0,0,1<<0);
                        mesh.addBox(piece.material(),new AABB(-1.88,b.minY,doorIn,1.88,b.maxY,b.maxZ),false,0,0,0,1<<0);
                    }else{
                        mesh.addBox(piece.material(),new AABB(-1.88,b.minY,aftIn,1.88,b.maxY,doorIn),true,0,0,0,1<<0);
                    }
                    continue;
                }
                int inMask=switch(shellIdx){
                    case 0 -> 1<<3;              // aft bulkhead inner (+Z) face
                    case 1 -> 1<<5;              // port wall inner (+X) face
                    case 2 -> 1<<4;              // starboard wall inner (-X) face
                    case 3 -> (1<<2)|(1<<5);     // front port wall inner (-Z) & doorway reveal (+X)
                    case 4 -> (1<<2)|(1<<4);     // front starboard wall inner (-Z) & doorway reveal (-X)
                    case 5 -> (1<<2)|(1<<0);     // doorway lintel inner (-Z) & underside (DOWN)
                    default -> 0;
                };
                int mask=cabinOnly?inMask:(0x3F & ~inMask);
                if(mask!=0)mesh.addBox(piece.material(),b,cabinOnly,0,0,0,mask);
                continue;
            }
            if(cabinOnly)continue;
            // For Tier 3-4 exterior pass: omit downward lower-deck ceiling face & inward lower-deck hull wall faces
            // because buildHold() renders those exact interior faces with warm CABIN_RENDER lantern lighting (zero dark walls!).
            int mask=0x3F;
            if(tier>=3){
                if(Math.abs(b.minY-ShipDeck.HOLD_CEILING)<1e-4 && Math.abs(b.maxY-deck)<1e-4){
                    mask &= ~(1<<0); // omit DOWN face (rendered warm-lit in buildHold)
                }
                if(Math.abs(b.minY-ShipDeck.HULL_BOTTOM)<1e-4 && b.maxY<=deck+1e-4){
                    if(b.getXsize()<.22 && b.maxX<0)mask &= ~(1<<5); // port wall inner (+X) face
                    else if(b.getXsize()<.22 && b.minX>0)mask &= ~(1<<4); // starboard wall inner (-X) face
                    else if(b.getZsize()<.22 && b.maxZ<-plan.halfLength()+.5)mask &= ~(1<<3); // stern inner (+Z) face
                    else if(b.getZsize()<.22 && b.minZ>plan.halfLength()-.5)mask &= ~(1<<2); // bow inner (-Z) face
                }
                if(Math.abs(b.minY-ShipDeck.HOLD_FLOOR)<1e-4 && Math.abs(b.maxY-ShipDeck.HOLD_CEILING)<1e-4){
                    // Hull step interior wall lives completely inside the lower deck: omit from exterior dark pass!
                    continue;
                }
            }
            mesh.addBox(piece.material(),b,false,0,0,0,mask);
            if(b.maxY==deck && plan.footprint().contains(b)){
                var courses=plan.hullCourses(b);
                if(!courses.isEmpty()){
                    var hull=courses.get(0);
                    box(mesh,WOOD,hull,false);
                    box(mesh,WOOD,courses.get(1),false);
                    for(int side:new int[]{-1,1}){
                        double x0=side<0?b.minX-.04:b.maxX;
                        double x1=side<0?b.minX:b.maxX+.04;
                        box(mesh,tier==2?BRONZE:WOOD,x0,.56,hull.minZ,x1,.64,hull.maxZ,false);
                        int rivets=Math.max(1,(int)((hull.maxZ-hull.minZ)/.60));
                        for(int n=0;n<rivets;n++){
                            double z=hull.minZ+(n+.5)*(hull.maxZ-hull.minZ)/rivets;
                            double rx0=side<0?b.minX-.05:b.maxX;
                            double rx1=side<0?b.minX:b.maxX+.05;
                            box(mesh,IRON,rx0,.68,z-.05,rx1,.79,z+.05,false);
                        }
                    }
                }
            }
            if(tier>=3 && b.minY==deck && b.maxY==deck+.82 && b.getXsize()<.21){
                double[] sz=ShipDeck.hullStationsZ(tier);
                for(double z=b.minZ+.23;z<b.maxZ-.14;z+=.85){
                    if(tier==3 && z<sz[1]+.05)continue;
                    if(tier==4 && b.minX>0 && z<-13.45)continue;
                    if(tier==4 && z<-plan.halfLength()+.45)continue;
                    double x=b.minX>0?b.minX-.06:b.maxX;
                    box(mesh,PLANKS,x,deck,z,x+.06,deck+.82,z+.12,false);
                }
            }
        }

        // Exterior hull rubbing wales, rising bow/stern sheer rails, iron strake bolts & gunport shutters (Tiers 3-4)
        if(!cabinOnly && tier>=3){
            double[] stations=ShipDeck.hullStationsZ(tier), beams=ShipDeck.hullBeams(tier);
            int accent=tier==4?GOLD:BRONZE;
            for(int i=0;i<beams.length;i++){
                double z0=stations[i], z1=stations[i+1], b=beams[i];
                // Rising sheer accent along outer bow & stern sections breaks the "flat barge" horizontal line!
                double sheerBoost=(i==0 || i==6)?0.24:(i==1 || i==5)?0.12:0.0;
                for(int side:new int[]{-1,1}){
                    double wx0=side<0?-b-.05:b, wx1=side<0?-b:b+.05;
                    box(mesh,IRON,wx0,ShipDeck.HULL_TOP-.06,z0,wx1,ShipDeck.HULL_TOP+.09,z1,false);
                    box(mesh,WOOD,wx0,deck-.36,z0,wx1,deck-.21,z1,false);
                    if(sheerBoost>0.01 && i!=3){
                        // Decorative raised sheer-line cap trim giving bow & stern an expressive sweeping tall-ship profile.
                        double rx0=side<0?-b-.03:b-.16, rx1=side<0?-b+.16:b+.03;
                        box(mesh,WOOD,rx0,deck+.93,z0,rx1,deck+.93+sheerBoost-.06,z1,false);
                        box(mesh,accent,rx0,deck+.93+sheerBoost-.06,z0,rx1,deck+.93+sheerBoost,z1,false);
                    }
                    if(tier==4 && i!=3){
                        box(mesh,GOLD,wx0,deck+.68,z0,wx1,deck+.77,z1,false);
                    }
                    int studs=Math.max(1,(int)((z1-z0)/1.45));
                    for(int n=0;n<studs;n++){
                        double sz=z0+(n+.5)*(z1-z0)/studs;
                        double sx0=side<0?-b-.07:b+.05, sx1=side<0?-b-.05:b+.07;
                        box(mesh,accent,sx0,deck-.33,sz-.05,sx1,deck-.25,sz+.05,false);
                    }
                }
            }
            for(int side:new int[]{-1,1}){
                for(double cz:ShipDeck.cannonZ(tier)){
                    double b=ShipDeck.sectionBeam(tier,cz);
                    double sx0=side>0?b:-b-.24, sx1=side>0?b+.24:-b;
                    box(mesh,WOOD,sx0,deck+.76,cz-.44,sx1,deck+.82,cz+.44,false);
                    for(double hz:new double[]{cz-.26,cz+.26})
                        box(mesh,IRON,sx0,deck+.82,hz-.035,sx1,deck+.845,hz+.035,false);
                }
            }
        }

        // Clean non-overlapping bronze cap rails seated flush on top of Tier 1-2 bulwarks.
        if(!cabinOnly && tier<3){
            double[] stations=ShipDeck.hullStationsZ(tier), beams=ShipDeck.hullBeams(tier);
            double l=plan.halfLength(), railTop=deck+.89, capTop=deck+.94;
            for(int i=0;i<beams.length;i++){
                double z=stations[i], end=stations[i+1], b=beams[i];
                for(int side:new int[]{-1,1}){
                    if(i!=3){
                        double x=side<0?-b:b-.18;
                        box(mesh,BRONZE,x-.02,railTop,z,x+.20,capTop,end,false);
                    }
                    if(i>0 && i!=3 && i!=4 && Math.abs(beams[i-1]-b)>.01){
                        double narrow=Math.min(beams[i-1],b), wide=Math.max(beams[i-1],b);
                        double sx0=side>0?narrow:-wide+.20;
                        double sx1=side>0?wide-.20:-narrow;
                        double sz0=b>beams[i-1]?z:z-.08;
                        double sz1=b>beams[i-1]?z+.08:z;
                        if(sx1>sx0)box(mesh,BRONZE,sx0,railTop,sz0,sx1,capTop,sz1,false);
                    }
                }
            }
            double sternIn=beams[0]-.20, bowIn=beams[beams.length-1]-.20;
            box(mesh,BRONZE,-sternIn,railTop,-l,sternIn,capTop,-l+.18,false);
            box(mesh,BRONZE,-bowIn,railTop,l-.18,bowIn,capTop,l,false);
        }

        // Exterior captain's cabin superstructure trim (cupola, pilasters, window frames, stern gallery, pediment & bell)
        // Rendered in the world-lit exterior pass so the superstructure matches the hull day & night (§9)!
        if(!cabinOnly && tier>=3){
            int cabinAccent=tier==4?GOLD:BRONZE;
            double s=cabinShift;
            double cupolaAft=tier==4?(-plan.halfLength()+3.65):(-7.90+s);
            double cupolaFore=-3.82+s;
            if(cupolaFore>cupolaAft+.4){
                box(mesh,WOOD,-1.35,ShipDeck.ROOF,cupolaAft,1.35,ShipDeck.ROOF+.24,cupolaFore,false);
                box(mesh,WOOD,-1.52,ShipDeck.ROOF+.24,cupolaAft-.12,1.52,ShipDeck.ROOF+.38,cupolaFore+.12,false);
                box(mesh,cabinAccent,-1.56,ShipDeck.ROOF+.38,cupolaAft-.14,1.56,ShipDeck.ROOF+.44,cupolaFore+.14,false);
                box(mesh,cabinAccent,-.10,ShipDeck.ROOF+.44,cupolaAft,.10,ShipDeck.ROOF+.54,cupolaFore,false);
            }
            for(int side:new int[]{-1,1}){
                double px0=side>0?2.06:-2.15, px1=side>0?2.15:-2.06;
                for(double pz:new double[]{-8.35+s,-6.10+s,-3.74+s}){
                    box(mesh,WOOD,px0,deck,pz-.09,px1,ShipDeck.CABIN_WALL_TOP-.16,pz+.09,false);
                    box(mesh,cabinAccent,px0,ShipDeck.CABIN_WALL_TOP-.16,pz-.11,px1,ShipDeck.CABIN_WALL_TOP,pz+.11,false);
                }
            }
            if(tier==3){
                box(mesh,BRONZE,-2.06,deck+.92,-8.56+s,2.06,deck+1.04,-8.50+s,false);
                box(mesh,BRONZE,-2.12,deck+1.94,-8.58+s,2.12,deck+2.06,-8.50+s,false);
                for(double wx:new double[]{-1.08,1.08}){
                    box(mesh,BRONZE,wx-.44,deck+1.04,-8.53+s,wx+.44,deck+1.94,-8.50+s,false);
                    box(mesh,BRONZE,wx-.025,deck+1.12,-8.555+s,wx+.025,deck+1.84,-8.545+s,false);
                    box(mesh,BRONZE,wx-.34,deck+1.46,-8.555+s,wx+.34,deck+1.50,-8.545+s,false);
                }
            }else{
                box(mesh,GOLD,-2.08,deck+.94,-8.60+s,2.08,deck+1.08,-8.50+s,false);
                box(mesh,GOLD,-2.14,deck+2.06,-8.62+s,2.14,deck+2.20,-8.50+s,false);
                for(double px:new double[]{-1.92,-.68,.68,1.92}){
                    box(mesh,GOLD,px-.07,deck+1.08,-8.58+s,px+.07,deck+2.06,-8.50+s,false);
                }
                double[][] bays={{-1.82,-.78},{-.58,.58},{.78,1.82}};
                for(int bi=0;bi<bays.length;bi++){
                    double bx0=bays[bi][0], bx1=bays[bi][1], bm=(bx0+bx1)*.5;
                    box(mesh,GOLD,bm-.025,deck+1.10,-8.56+s,bm+.025,deck+2.04,-8.545+s,false);
                    box(mesh,GOLD,bx0,deck+1.56,-8.56+s,bx1,deck+1.60,-8.545+s,false);
                }
            }
            for(int side:new int[]{-1,1}){
                double fx0=side>0?2.06:-2.085, fx1=side>0?2.085:-2.06;
                double mx0=side>0?2.10:-2.115, mx1=side>0?2.115:-2.10;
                for(int n=0;n<3;n++){
                    double dz=-7.50+n*1.40+s;
                    box(mesh,cabinAccent,fx0,deck+.91,dz-.32,fx1,deck+1.75,dz+.32,false);
                    box(mesh,cabinAccent,mx0,deck+1.01,dz-.025,mx1,deck+1.65,dz+.025,false);
                    box(mesh,cabinAccent,mx0,deck+1.31,dz-.22,mx1,deck+1.35,dz-.025,false);
                    box(mesh,cabinAccent,mx0,deck+1.31,dz+.025,mx1,deck+1.35,dz+.22,false);
                }
                double trimX=side<0?-2.26:2.20;
                box(mesh,cabinAccent,trimX,ShipDeck.ROOF-.10,-8.50+s,trimX+.06,ShipDeck.ROOF,-3.52+s,false);
            }
            for(int side:new int[]{-1,1}){
                double px=side*1.32;
                box(mesh,cabinAccent,px-.24,deck+1.12,-3.65+s,px+.24,deck+1.60,-3.625+s,false);
            }
            box(mesh,cabinAccent,-.88,deck+2.19,-3.65+s,.88,deck+2.30,-3.52+s,false);
            box(mesh,WOOD,-.70,deck+2.30,-3.64+s,.70,deck+2.42,-3.54+s,false);
            box(mesh,cabinAccent,-.34,deck+2.42,-3.62+s,.34,deck+2.50,-3.54+s,false);
            if(tier==4){
                box(mesh,IRON,.72,deck+1.98,-3.65+s,.94,deck+2.04,-3.52+s,false);
                box(mesh,GOLD,.82,deck+1.86,-3.61+s,.92,deck+1.98,-3.51+s,false);
                box(mesh,GOLD,.79,deck+1.74,-3.64+s,.95,deck+1.86,-3.48+s,false);
            }
        }

        if(cabinOnly){
            int cabinAccent=tier==4?GOLD:BRONZE;
            double s=cabinShift;
            // Cabin interior rafters, corbels, floor carpet, continuous chair rails, lantern brackets, glowing leaded panes & hold ladder.
            for(double rz:new double[]{-7.55,-6.20,-4.85}){
                box(mesh,WOOD,-1.88,ShipDeck.CABIN_WALL_TOP-.11,rz-.07+s,1.88,ShipDeck.CABIN_WALL_TOP,rz+.07+s,true);
                for(int side:new int[]{-1,1}){
                    double cx0=side<0?-1.88:1.66, cx1=side<0?-1.66:1.88;
                    box(mesh,WOOD,cx0,ShipDeck.CABIN_WALL_TOP-.26,rz-.055+s,cx1,ShipDeck.CABIN_WALL_TOP-.11,rz+.055+s,true);
                }
                if(tier==4)box(mesh,GOLD,-.10,ShipDeck.CABIN_WALL_TOP-.14,rz-.09+s,.10,ShipDeck.CABIN_WALL_TOP-.11,rz+.09+s,true);
            }
            double rugHalf=tier==4?1.32:1.08;
            box(mesh,TEAL,-rugHalf,deck+.001,-7.10+s,rugHalf,deck+.012,-4.08+s,true);
            if(tier==4){
                box(mesh,GOLD,-rugHalf-.06,deck+.001,-7.10+s,-rugHalf,deck+.012,-4.08+s,true);
                box(mesh,GOLD,rugHalf,deck+.001,-7.10+s,rugHalf+.06,deck+.012,-4.08+s,true);
            }
            // Continuous aligned chair rail around interior aft & side cabin walls (zero height break, §7).
            box(mesh,cabinAccent,-1.88,deck+.92,-8.14+s,1.88,deck+.97,-8.10+s,true);
            // Warmly glowing leaded window panes (cupola, stern gallery, side windows & front portholes)
            double cupolaAft=tier==4?(-plan.halfLength()+3.65):(-7.90+s);
            double cupolaFore=-3.82+s;
            if(cupolaFore>cupolaAft+.4){
                box(mesh,GLASS,-1.37,ShipDeck.ROOF+.05,cupolaAft+.24,-1.35,ShipDeck.ROOF+.20,cupolaFore-.24,true);
                box(mesh,GLASS,1.35,ShipDeck.ROOF+.05,cupolaAft+.24,1.37,ShipDeck.ROOF+.20,cupolaFore-.24,true);
            }
            if(tier==3){
                for(double wx:new double[]{-1.08,1.08})
                    box(mesh,GLASS,wx-.34,deck+1.12,-8.545+s,wx+.34,deck+1.84,-8.53+s,true);
            }else{
                double[][] bays={{-1.82,-.78},{-.58,.58},{.78,1.82}};
                for(var bay:bays)
                    box(mesh,GLASS,bay[0],deck+1.10,-8.545+s,bay[1],deck+2.04,-8.50+s,true);
            }
            for(int side:new int[]{-1,1}){
                double gx0=side>0?2.085:-2.10, gx1=side>0?2.10:-2.085;
                for(int n=0;n<3;n++){
                    double dz=-7.50+n*1.40+s;
                    box(mesh,GLASS,gx0,deck+1.01,dz-.22,gx1,deck+1.65,dz+.22,true);
                }
                double inWall=side<0?-1.88:1.84;
                box(mesh,cabinAccent,inWall,deck+.92,-8.10+s,inWall+.04,deck+.97,-3.83+s,true);
                double[] lampZs=tier==4?new double[]{-7.15,-5.19}:new double[]{-5.19};
                for(double lz:lampZs){
                    double plateX0=side<0?-1.88:1.84, plateX1=side<0?-1.84:1.88;
                    box(mesh,IRON,plateX0,deck+1.92,lz-.06+s,plateX1,deck+2.18,lz+.06+s,true);
                    double armX0=side<0?-1.84:1.66, armX1=side<0?-1.66:1.84;
                    box(mesh,IRON,armX0,deck+2.09,lz-.03+s,armX1,deck+2.15,lz+.03+s,true);
                    double brX0=side<0?-1.84:1.72, brX1=side<0?-1.72:1.84;
                    box(mesh,IRON,brX0,deck+1.98,lz-.02+s,brX1,deck+2.09,lz+.02+s,true);
                }
                double px=side*1.32;
                box(mesh,GLASS,px-.15,deck+1.21,-3.625+s,px+.15,deck+1.51,-3.612+s,true);
            }
            double rungZ=ShipDeck.HATCH_AFT+.09;
            for(int side:new int[]{-1,1}){
                double x=side*.46;
                box(mesh,IRON,x-.04,ShipDeck.HOLD_FLOOR,rungZ-.04,x+.04,deck+.145,rungZ+.042,true);
            }
            for(int rung=0;rung<7;rung++){
                double y=ShipDeck.HOLD_FLOOR+.19+rung*.31;
                box(mesh,PLANKS,-.42,y,rungZ-.035,.42,y+.065,rungZ+.09,true);
            }
            return mesh;
        }

        // Boarding ladders flush against outer amidships hull face with grounded deck grab-stanchions.
        for(int side:new int[]{-1,1}){
            double lx0=side>0?plan.halfWidth():-plan.halfWidth()-.10;
            double lx1=side>0?plan.halfWidth()+.10:-plan.halfWidth();
            double bottom=tier>=3?ShipDeck.HULL_BOTTOM:tier==1?.22:-.22;
            for(double rail:new double[]{-.34,.34}){
                box(mesh,IRON,lx0,bottom,rail-.045,lx1,deck+.22,rail+.045,false);
                double gx0=side>0?plan.halfWidth()-.14:-plan.halfWidth();
                double gx1=side>0?plan.halfWidth():-plan.halfWidth()+.14;
                box(mesh,IRON,gx0,deck+.16,rail-.045,gx1,deck+.22,rail+.045,false);
                double fx0=side>0?plan.halfWidth()-.14:-plan.halfWidth()+.08;
                double fx1=side>0?plan.halfWidth()-.08:-plan.halfWidth()+.14;
                box(mesh,IRON,fx0,deck,rail-.045,fx1,deck+.16,rail+.045,false);
            }
            for(double rung=bottom+.10;rung<deck+.12;rung+=.29)
                box(mesh,PLANKS,lx0,rung,-.295,lx1,rung+.065,.295,false);
        }

        // ---- Distinct Exterior Silhouette & Architectural Character per Ship Tier ----
        double bowZ=plan.halfLength(), bulwarkTop=deck+(tier>=3?.93:.94);
        box(mesh,IRON,-.12,tier>=3?ShipDeck.HULL_BOTTOM:.22,bowZ,.12,bulwarkTop,bowZ+.10,false);

        if(tier==1){
            box(mesh,WOOD,-.09,deck+.46,bowZ+.10,.09,bulwarkTop+.08,bowZ+.30,false);
            box(mesh,BRONZE,-.05,deck+.62,bowZ+.30,.05,deck+.74,bowZ+.38,false);
            box(mesh,IRON,-.09,.28,-bowZ-.09,.09,bulwarkTop,-bowZ,false);
            // Larger proportional lug-mast & yard for Skiff I (§18)
            double skMastZ=bowZ-.09, skTop=bulwarkTop+2.85;
            box(mesh,WOOD,-.11,bulwarkTop,bowZ-.18,.11,bulwarkTop+.24,bowZ,false);
            box(mesh,BRONZE,-.14,bulwarkTop+.24,bowZ-.20,.14,bulwarkTop+.30,bowZ+.02,false);
            box(mesh,WOOD,-.065,bulwarkTop+.30,skMastZ-.065,.065,skTop,skMastZ+.065,false);
            box(mesh,WOOD,-1.12,skTop-.24,skMastZ-.05,1.12,skTop-.13,skMastZ+.05,false);
            box(mesh,BRONZE,-.08,skTop,skMastZ-.08,.08,skTop+.14,skMastZ+.08,false);
            double cX=ShipDeck.sectionBeam(1,1.65)-.09;
            for(int side:new int[]{-1,1}){
                double cx=side*cX;
                box(mesh,BRONZE,cx-.05,bulwarkTop,1.58,cx+.05,bulwarkTop+.06,1.72,false);
            }
            for(int side:new int[]{-1,1}){
                double ox=side*(plan.halfWidth()-.09);
                for(double oz:new double[]{-.96,.94})
                    box(mesh,BRONZE,ox-.03,bulwarkTop,oz-.03,ox+.03,bulwarkTop+.11,oz+.03,false);
            }
            box(mesh,PLANKS,-plan.halfWidth()-.09,deck+.60,-1.10,-plan.halfWidth()-.02,deck+.68,.50,false);
            box(mesh,PLANKS,-plan.halfWidth()-.10,deck+.54,-1.65,-plan.halfWidth()-.02,deck+.74,-1.10,false);
            box(mesh,CANVAS,-.86,deck,-2.28,-.54,deck+.09,-1.96,false);
            box(mesh,CANVAS,-.82,deck+.09,-2.24,-.58,deck+.16,-2.00,false);
        }

        if(tier==2){
            box(mesh,WOOD,-.10,.26,bowZ+.10,.10,deck+.46,bowZ+.36,false);
            box(mesh,WOOD,-.09,deck+.46,bowZ+.10,.09,bulwarkTop+.12,bowZ+.56,false);
            box(mesh,BRONZE,-.11,deck+.78,bowZ+.56,.11,bulwarkTop+.14,bowZ+.72,false);
            double whY=deck+2.28, whTop=deck+2.42;
            double[] whPostZ={-4.41,-3.69,-2.84};
            double[] whPostX={1.36,1.42,1.98};
            for(int side:new int[]{-1,1}){
                for(int p=0;p<whPostZ.length;p++){
                    double px=side*whPostX[p], pz=whPostZ[p];
                    double baseY=p==0?bulwarkTop:deck+.12;
                    box(mesh,WOOD,px-.07,baseY,pz-.07,px+.07,whY,pz+.07,false);
                    if(p>0)box(mesh,IRON,px-.09,deck,pz-.09,px+.09,deck+.12,pz+.09,false);
                }
                double sx0=side>0?1.34:-1.44, sx1=side>0?1.44:-1.34;
                box(mesh,BRONZE,sx0,bulwarkTop,-4.34,sx1,bulwarkTop+.08,-3.76,false);
                box(mesh,GLASS,side>0?1.37:-1.41,bulwarkTop+.08,-4.32,side>0?1.41:-1.37,whY-.12,-3.78,false);
                box(mesh,WOOD,sx0,whY-.12,-4.34,sx1,whY,-3.76,false);
                box(mesh,WOOD,side>0?1.92:-2.04,whY-.14,-3.69,side>0?2.04:-1.92,whY,-2.78,false);
            }
            box(mesh,BRONZE,-1.29,bulwarkTop,-4.46,1.29,bulwarkTop+.08,-4.36,false);
            box(mesh,GLASS,-1.26,bulwarkTop+.08,-4.43,1.26,whY-.12,-4.39,false);
            box(mesh,BRONZE,-.04,bulwarkTop+.08,-4.45,.04,whY-.12,-4.37,false);
            box(mesh,WOOD,-1.29,whY-.12,-4.46,1.29,whY,-4.36,false);
            // Stepped wheelhouse canopy roof with pitched ridge cap
            box(mesh,WOOD,-1.56,whY,-4.54,1.56,whTop,-3.69,false);
            box(mesh,WOOD,-2.10,whY,-3.69,2.10,whTop,-2.72,false);
            box(mesh,WOOD,-1.18,whTop,-4.38,1.18,whTop+.14,-2.88,false);
            box(mesh,BRONZE,-2.12,whY+.02,-2.72,2.12,whTop+.02,-2.66,false);
            box(mesh,BRONZE,-1.58,whY+.02,-4.60,1.58,whTop+.02,-4.54,false);
            box(mesh,WOOD,-1.36,whY-.10,-3.84,1.36,whY,-3.72,false);
            box(mesh,IRON,-.025,deck+2.08,-3.80,.025,whY-.10,-3.75,false);
            box(mesh,TEAL,-.86,deck+.001,-3.76,.86,deck+.010,-2.94,false);
            box(mesh,CANVAS,.26,deck,plan.mastZ()-.20,.58,deck+.09,plan.mastZ()+.12,false);
            box(mesh,CANVAS,.30,deck+.09,plan.mastZ()-.16,.54,deck+.16,plan.mastZ()+.08,false);
        }

        if(tier>1){
            double mast=plan.mastZ(), top=plan.mastTop();
            double mainYardHalf=plan.halfWidth()*(tier==4?.92:.88);
            int metal=tier==4?GOLD:BRONZE;
            // Mast base collar, mid-mast iron hoops, main yardarm + upper topsail yard (T3/T4) & tall topmast flagpole!
            box(mesh,IRON,-.19,deck,mast-.19,.19,deck+.24,mast+.19,false);
            for(double hy=deck+1.3;hy<top-.6;hy+=1.65){
                box(mesh,IRON,-.15,hy,mast-.15,.15,hy+.09,mast+.15,false);
            }
            // Lower course main yardarm (set slightly below top on T3/T4 so upper topsail flies above it!)
            double courseYardY=tier==4?top-3.35:tier==3?top-2.20:top;
            box(mesh,IRON,-.19,courseYardY-.20,mast-.16,.19,courseYardY+.04,mast+.16,false);
            box(mesh,WOOD,-mainYardHalf-.18,courseYardY-.16,mast-.09,-.19,courseYardY,mast+.09,false);
            box(mesh,WOOD,.19,courseYardY-.16,mast-.09,mainYardHalf+.18,courseYardY,mast+.09,false);
            box(mesh,metal,-mainYardHalf-.28,courseYardY-.17,mast-.10,-mainYardHalf-.18,courseYardY+.01,mast+.10,false);
            box(mesh,metal,mainYardHalf+.18,courseYardY-.17,mast-.10,mainYardHalf+.28,courseYardY+.01,mast+.10,false);
            if(tier>=3){
                // Upper main topsail yardarm giving Wanderer & Corsair a sweeping tall-ship silhouette (§18, §20)!
                double topYardHalf=mainYardHalf*.74;
                box(mesh,IRON,-.16,top-.18,mast-.14,.16,top+.04,mast+.14,false);
                box(mesh,WOOD,-topYardHalf-.14,top-.14,mast-.08,-.16,top,mast+.08,false);
                box(mesh,WOOD,.16,top-.14,mast-.08,topYardHalf+.14,top,mast+.08,false);
                box(mesh,metal,-topYardHalf-.22,top-.15,mast-.09,-topYardHalf-.14,top+.01,mast+.09,false);
                box(mesh,metal,topYardHalf+.14,top-.15,mast-.09,topYardHalf+.22,top+.01,mast+.09,false);
            }

            double poleHeight=tier==4?3.00:(tier==3?2.45:1.85);
            box(mesh,WOOD,-.07,top+.14,mast-.07,.07,top+poleHeight,mast+.07,false);
            box(mesh,metal,-.12,top+.04,mast-.12,.12,top+.14,mast+.12,false);
            box(mesh,metal,-.10,top+(tier>=3?.40:.26),mast-.10,.10,top+(tier>=3?.48:.34),mast+.10,false);
            box(mesh,metal,-.10,top+poleHeight-.18,mast-.10,.10,top+poleHeight-.10,mast+.10,false);
            box(mesh,metal,-.14,top+poleHeight,mast-.14,.14,top+poleHeight+.28,mast+.14,false);

            for(int side:new int[]{-1,1}){
                double x=side*(tier==2?1.42:(plan.halfWidth()-.4)), dz=tier>=3?3.15:3.48;
                box(mesh,IRON,x-.09,deck,dz-.09,x+.09,deck+.14,dz+.09,false);
                box(mesh,WOOD,x-.04,deck+.14,dz-.04,x+.04,deck+.62,dz+.04,false);
                box(mesh,metal,x-.07,deck+.62,dz-.07,x+.07,deck+.70,dz+.07,false);
            }

            // Proportional bowsprit spar seated on bow-rail heel chock (§10)
            box(mesh,IRON,-.13,bulwarkTop,bowZ-.18,.13,bulwarkTop+.14,bowZ,false);
            int steps=tier==4?5:(tier==3?4:2);
            for(int s=0;s<steps;s++){
                double z0=bowZ+s*.54, z1=z0+.54, y0=bulwarkTop+.04+s*.17;
                double r=.11-s*.013;
                box(mesh,WOOD,-r,y0,z0,r,y0+r*2,z1,false);
                if(s==steps-1)box(mesh,metal,-r-.025,y0-.025,z1,r+.025,y0+r*2+.025,z1+.10,false);
            }
            for(double cz:rigCleatsZ(tier)){
                double bx=ShipDeck.sectionBeam(tier,cz)-.09;
                for(int side:new int[]{-1,1}){
                    double cx=side*bx;
                    box(mesh,IRON,cx-.06,bulwarkTop,cz-.09,cx+.06,bulwarkTop+.075,cz+.09,false);
                    double px0=side>0?bx+.09:-bx-.14, px1=side>0?bx+.14:-bx-.09;
                    box(mesh,IRON,px0,deck+.20,cz-.045,px1,bulwarkTop,cz+.045,false);
                }
            }
            if(tier>=3){
                // Sculpted Multi-Stepped Flared Beakhead Prow, Sweeping Cheek Rails & Figurehead (§20)!
                double prowExt=tier==4?1.85:1.30;
                box(mesh,WOOD,-.16,ShipDeck.HULL_BOTTOM+.08,bowZ+.10,.16,deck-1.05,bowZ+prowExt*.42,false);
                box(mesh,WOOD,-.14,deck-1.05,bowZ+.10,.14,deck-.18,bowZ+prowExt*.68,false);
                box(mesh,WOOD,-.12,deck-.18,bowZ+.10,.12,deck+.52,bowZ+prowExt*.88,false);
                box(mesh,WOOD,-.11,deck+.52,bowZ+.10,.11,bulwarkTop+.18,bowZ+prowExt,false);
                box(mesh,IRON,-.15,ShipDeck.HULL_BOTTOM+.08,bowZ+prowExt*.42,.15,deck-1.05,bowZ+prowExt*.48,false);
                // Sweeping flared beakhead cheek rails framing the forward bow taper!
                for(int side:new int[]{-1,1}){
                    double bowB=ShipDeck.hullBeams(tier)[6];
                    double kx0=side>0?.12:-.36, kx1=side>0?.36:-.12;
                    box(mesh,metal,kx0,deck+.34,bowZ+.02,kx1,deck+.52,bowZ+prowExt*.78,false);
                    double wx0=side>0?.36:-bowB+.25, wx1=side>0?bowB-.25:-.36;
                    box(mesh,WOOD,wx0,deck+.46,bowZ+.02,wx1,deck+.64,bowZ+.46,false);
                    box(mesh,metal,wx0,deck+.64,bowZ+.02,wx1,deck+.72,bowZ+.48,false);
                }
                if(tier==3){
                    box(mesh,BRONZE,-.16,deck+.56,bowZ+prowExt,.16,bulwarkTop+.14,bowZ+prowExt+.28,false);
                    box(mesh,GLASS,-.09,deck+.68,bowZ+prowExt+.28,.09,deck+.88,bowZ+prowExt+.40,false);
                }else{
                    double fz=bowZ+prowExt;
                    box(mesh,WOOD,-.22,deck+.28,fz,.22,deck+1.04,fz+.38,false);
                    box(mesh,GOLD,-.26,deck+.92,fz+.04,.26,deck+1.16,fz+.42,false);
                    for(int side:new int[]{-1,1}){
                        double hx0=side>0?.22:-.48, hx1=side>0?.48:-.22;
                        box(mesh,GOLD,hx0,deck+1.04,fz+.10,hx1,deck+1.44,fz+.28,false);
                        box(mesh,GLASS,side>0?.14:-.22,deck+.70,fz+.38,side>0?.22:-.14,deck+.82,fz+.44,false);
                    }
                    box(mesh,WOOD,-1.65,bulwarkTop+.36,bowZ+1.36,1.65,bulwarkTop+.46,bowZ+1.46,false);
                    box(mesh,IRON,-.05,deck+.26,bowZ+1.38,.05,bulwarkTop+.36,bowZ+1.46,false);
                }
                // Crow's nest underside corbels (clear of the open hatch) & climbable mast ladder offset cleanly aft of collars/hoops.
                double nestY=ShipDeck.crowsNestY(tier), nestTop=ShipDeck.crowsNestTop(tier);
                for(int side:new int[]{-1,1}){
                    double bx0=side<0?-1.02:.78, bx1=side<0?-.78:1.02;
                    box(mesh,WOOD,bx0,nestY-.26,mast-.98,bx1,nestY,mast-.74,false);
                }
                double ladderTop=nestTop+.92;
                for(int side:new int[]{-1,1}){
                    double lx=side*.22;
                    box(mesh,IRON,lx-.035,deck,mast-.28,lx+.035,ladderTop,mast-.21,false);
                }
                for(double ry=deck+.20;ry<ladderTop-.12;ry+=.32){
                    box(mesh,PLANKS,-.185,ry,mast-.275,.185,ry+.06,mast-.215,false);
                }
                for(double by=deck+.88;by<nestY-.35;by+=1.65){
                    box(mesh,IRON,-.12,by,mast-.21,.12,by+.06,mast-.12,false);
                }
                // Grounded foredeck jib-sheet cleat so the jib sheet never floats in mid-air.
                double jibCleatZ=(tier==4?14.60:11.20)-.55;
                box(mesh,WOOD,-.12,deck,jibCleatZ-.08,.12,deck+.08,jibCleatZ+.08,false);
                box(mesh,IRON,-.18,deck+.08,jibCleatZ-.045,.18,deck+.14,jibCleatZ+.045,false);
                box(mesh,CANVAS,.30,deck,mast-.18,.64,deck+.10,mast+.16,false);
                box(mesh,CANVAS,.34,deck+.10,mast-.14,.60,deck+.18,mast+.12,false);
                if(tier==3){
                    double sternB=ShipDeck.hullBeams(3)[0]-.28;
                    for(int side:new int[]{-1,1}){
                        double bx=side*sternB;
                        box(mesh,BRONZE,bx-.08,bulwarkTop,-plan.halfLength()+.01,
                            bx+.08,bulwarkTop+.24,-plan.halfLength()+.17,false);
                        box(mesh,IRON,bx-.04,bulwarkTop+.24,-plan.halfLength()+.05,
                            bx+.04,bulwarkTop+.82,-plan.halfLength()+.13,false);
                    }
                }
            }
        }
        if(tier>=3){
            int metal=tier==4?GOLD:BRONZE;
            double[] extraZ=tier==3?new double[]{-5.80}:new double[]{-plan.halfLength()*.42,plan.halfLength()*.56};
            double[] extraTop=tier==3?new double[]{9.30}:new double[]{10.50,11.20};
            double[] extraWidth=tier==3?new double[]{2.75}:new double[]{3.00,3.45};
            for(int i=0;i<extraZ.length;i++){
                double z=extraZ[i],top=extraTop[i],width=extraWidth[i];
                box(mesh,IRON,-.20,deck,z-.20,.20,deck+.24,z+.20,false);
                box(mesh,IRON,-.17,top-.20,z-.16,.17,top+.04,z+.16,false);
                box(mesh,WOOD,-width,top-.14,z-.09,-.17,top+.03,z+.09,false);
                box(mesh,WOOD,.17,top-.14,z-.09,width,top+.03,z+.09,false);
                box(mesh,metal,-width-.09,top-.15,z-.10,-width,top+.04,z+.10,false);
                box(mesh,metal,width,top-.15,z-.10,width+.09,top+.04,z+.10,false);
                box(mesh,metal,-.10,top+.04,z-.10,.10,top+.34,z+.10,false);
                for(double hy=deck+1.2;hy<top-.5;hy+=1.75)
                    box(mesh,IRON,-.15,hy,z-.15,.15,hy+.08,z+.15,false);
            }
            for(int side:new int[]{-1,1})for(double z:ShipDeck.cannonZ(tier))cannon(mesh,plan,side,z,deck);
        }
        if(tier==4){
            // Corsair IV Grand Quarterdeck Balustrade, Carved Stern Overhang Brackets, Heraldic Shields & Admiral's Lanterns
            double qTop=ShipDeck.ROOF+.31, railBase=qTop+.14, railH=ShipDeck.ROOF+.86, capH=ShipDeck.ROOF+.95;
            double qAft=-plan.halfLength(), qFore=qAft+3.43;
            // Tapered stern gallery overhang corbels visually uniting stern transom and raised quarterdeck (§20)
            for(double kx:new double[]{-2.40,-1.40,0,1.40,2.40}){
                box(mesh,WOOD,kx-.10,ShipDeck.ROOF-.36,qAft-.22,kx+.10,qTop-.06,qAft,false);
                box(mesh,GOLD,kx-.12,qTop-.06,qAft-.26,kx+.12,qTop+.04,qAft,false);
            }
            for(int side:new int[]{-1,1}){
                double rx0=side<0?-2.92:2.78, rx1=side<0?-2.78:2.92;
                box(mesh,WOOD,rx0,qTop,qAft,rx1,railBase,qFore,false);
                box(mesh,GOLD,rx0,railH,qAft,rx1,capH,qFore,false);
                box(mesh,GOLD,rx0,capH,qAft,rx1,capH+.20,qAft+.18,false);
                for(double bz=qAft+.07;bz<=qFore-.07;bz+=.55){
                    box(mesh,WOOD,rx0+.02,railBase,bz-.05,rx1-.02,railH,bz+.05,false);
                }
                double midZ=(qAft+qFore)*.5;
                double cx0=side>0?2.92:-3.00, cx1=side>0?3.00:-2.92;
                box(mesh,GOLD,cx0,qTop-.18,midZ-.34,cx1,qTop+.42,midZ+.34,false);
                double gx0=side>0?3.00:-3.03, gx1=side>0?3.03:-3.00;
                box(mesh,IRON,gx0,qTop-.08,midZ-.24,gx1,qTop+.32,midZ+.24,false);
                box(mesh,GLASS,side>0?3.03:-3.05,qTop+.04,midZ-.11,side>0?3.05:-3.03,qTop+.20,midZ+.11,false);
                double bowB=ShipDeck.sectionBeam(4,14.2);
                double bc0=side>0?bowB:-bowB-.07, bc1=side>0?bowB+.07:-bowB;
                box(mesh,GOLD,bc0,deck+.16,13.86,bc1,deck+.72,14.54,false);
                box(mesh,GLASS,side>0?bowB+.07:-bowB-.10,deck+.32,14.08,side>0?bowB+.10:-bowB-.07,deck+.56,14.32,false);
            }
            box(mesh,WOOD,-2.78,qTop,qAft,2.78,railBase,qAft+.14,false);
            for(double bx=-2.24;bx<=2.25;bx+=.56)
                box(mesh,WOOD,bx-.05,railBase,qAft+.02,bx+.05,railH,qAft+.12,false);
            box(mesh,GOLD,-2.78,railH,qAft,2.78,capH,qAft+.14,false);
            for(int lp=-1;lp<=1;lp++){
                double lx=lp*1.45, lTop=capH+(lp==0?.96:.68);
                box(mesh,IRON,lx-.05,capH,qAft+.02,lx+.05,lTop,qAft+.12,false);
                box(mesh,GOLD,lx-.04,lTop-.06,qAft-.22,lx+.04,lTop,qAft+.04,false);
            }
            box(mesh,WOOD,-2.78,qTop,qFore-.14,2.08,railBase,qFore,false);
            for(double bx=-2.28;bx<=1.95;bx+=.55)
                box(mesh,WOOD,bx-.05,railBase,qFore-.12,bx+.05,railH,qFore-.02,false);
            box(mesh,GOLD,-2.78,railH,qFore-.14,2.08,capH,qFore,false);
            box(mesh,WOOD,2.08,qTop,qFore-.18,2.22,capH+.14,qFore+.02,false);
            box(mesh,GOLD,2.06,capH+.14,qFore-.20,2.24,capH+.30,qFore+.04,false);
            box(mesh,TEAL,-1.55,qTop+.001,qAft+.45,1.55,qTop+.012,qFore-.45,false);
        }
        return mesh;
    }

    private static double[] rigCleatsZ(int tier){
        return switch(tier){
            case 2->new double[]{-0.95,-0.78,1.05};
            case 3->new double[]{-6.70,-6.20,-5.20,-0.95,0.85,1.85};
            case 4->new double[]{-9.35,-8.90,-7.75,-1.05,0.88,1.95,10.25,10.65,11.85};
            default->new double[0];
        };
    }

    private static float bowspritTipZ(ShipDeck.Plan plan){
        int steps=plan.tier()==4?5:(plan.tier()==3?4:2);
        return (float)(plan.halfLength()+steps*.54+.05);
    }

    private static float bowspritTipY(ShipDeck.Plan plan){
        int steps=plan.tier()==4?5:(plan.tier()==3?4:2);
        double bulwarkTop=ShipDeck.floor(plan.tier())+(plan.tier()>=3?.93:.94);
        double r=.11-(steps-1)*.013;
        return (float)(bulwarkTop+.04+(steps-1)*.17+r);
    }

    private static void cannon(SeamlessMesh mesh,ShipDeck.Plan plan,int side,double z,double deck){
        double innerX=ShipDeck.innerHullX(plan.tier(),z);
        double x=side*(innerX-.46);
        int ringMat=plan.tier()==4?GOLD:BRONZE;
        for(double dx:new double[]{-.24,.24})for(double dz:new double[]{-.365,.365})
            box(mesh,IRON,x+dx-.11,deck,z+dz-.055,x+dx+.11,deck+.22,z+dz+.055,false);
        box(mesh,WOOD,x-.36,deck+.14,z-.31,x+.36,deck+.38,z+.31,false);
        double breech=x-side*.26, barrelEnd=side*(innerX+.32);
        double minX=Math.min(breech,barrelEnd), maxX=Math.max(breech,barrelEnd);
        box(mesh,IRON,minX,deck+.38,z-.13,maxX,deck+.64,z+.13,false);
        double mz0=side>0?barrelEnd:barrelEnd-.10, mz1=side>0?barrelEnd+.10:barrelEnd;
        box(mesh,ringMat,mz0,deck+.35,z-.16,mz1,deck+.67,z+.16,false);
        double boreX0=side>0?mz1:mz0-.02, boreX1=side>0?mz1+.02:mz0;
        box(mesh,IRON,boreX0,deck+.43,z-.09,boreX1,deck+.59,z+.09,false);
        double r0=side>0?breech-.10:breech, r1=side>0?breech:breech+.10;
        box(mesh,ringMat,r0,deck+.35,z-.16,r1,deck+.67,z+.16,false);
    }

    private static int cabinLight(int light,int floorBlock){
        return LightTexture.pack(Math.max(floorBlock,LightTexture.block(light)),LightTexture.sky(light));
    }

    /**
     * Builds warm-lit, normal-free lower-deck interior meshes grouped by lantern light zone (8..12).
     * Includes hold furnishings, hull ribs, interior step bulkheads, AND the inner faces of the lower-deck
     * hull walls & ceiling (HOLD_CEILING) so walls never look pitch-dark against the floor and furniture (§8)!
     */
    private static SeamlessMesh[] buildHold(int tier){
        var plan=ShipDeck.plan(tier);
        var layout=plan.interior();
        double deck=ShipDeck.floor(tier);
        var meshes=new SeamlessMesh[5];
        for(int i=0;i<meshes.length;i++)meshes[i]=new SeamlessMesh();
        for(var pieces:List.of(layout.solid(),layout.trim()))
            for(var piece:pieces){
                int idx=Math.max(0,Math.min(4,layout.blockLight(piece.bounds().getCenter())-8));
                meshes[idx].addBox(piece.material(),piece.bounds(),true);
            }
        // Emit lower-deck inner hull walls, step walls & ceiling (HOLD_CEILING) into matching lantern light zones!
        for(var piece:plan.structure()){
            var b=piece.bounds();
            if(layout.solid().contains(piece))continue;
            // Lower-deck ceiling (underside of upper_deck at HOLD_CEILING)
            if(Math.abs(b.minY-ShipDeck.HOLD_CEILING)<1e-4 && Math.abs(b.maxY-deck)<1e-4){
                // Split long ceiling strips into ~4-block segments so lantern lighting transitions smoothly along Z!
                for(double sz=b.minZ;sz<b.maxZ-1e-6;sz+=4.0){
                    double ez=Math.min(b.maxZ,sz+4.0);
                    var seg=new AABB(b.minX,b.minY,sz,b.maxX,b.maxY,ez);
                    int idx=Math.max(0,Math.min(4,layout.blockLight(seg.getCenter())-8));
                    meshes[idx].addBox(WOOD,seg,true,0,0,0,1<<0);
                }
                continue;
            }
            // Lower-deck inner faces of outer hull walls & transoms
            if(Math.abs(b.minY-ShipDeck.HULL_BOTTOM)<1e-4 && b.maxY<=deck+1e-4){
                int innerFace=0;
                if(b.getXsize()<.22 && b.maxX<0)innerFace=1<<5; // port inner (+X)
                else if(b.getXsize()<.22 && b.minX>0)innerFace=1<<4; // starboard inner (-X)
                else if(b.getZsize()<.22 && b.maxZ<-plan.halfLength()+.5)innerFace=1<<3; // stern inner (+Z)
                else if(b.getZsize()<.22 && b.minZ>plan.halfLength()-.5)innerFace=1<<2; // bow inner (-Z)
                if(innerFace!=0){
                    if(b.getZsize()>4.0){
                        for(double sz=b.minZ;sz<b.maxZ-1e-6;sz+=4.0){
                            double ez=Math.min(b.maxZ,sz+4.0);
                            var seg=new AABB(b.minX,ShipDeck.HOLD_FLOOR,sz,b.maxX,ShipDeck.HOLD_CEILING,ez);
                            int idx=Math.max(0,Math.min(4,layout.blockLight(seg.getCenter())-8));
                            meshes[idx].addBox(piece.material(),seg,true,0,0,0,innerFace);
                        }
                    }else{
                        var wall=new AABB(b.minX,ShipDeck.HOLD_FLOOR,b.minZ,b.maxX,ShipDeck.HOLD_CEILING,b.maxZ);
                        int idx=Math.max(0,Math.min(4,layout.blockLight(wall.getCenter())-8));
                        meshes[idx].addBox(piece.material(),wall,true,0,0,0,innerFace);
                    }
                }
                continue;
            }
            // Hull step interior bulkheads
            if(Math.abs(b.minY-ShipDeck.HOLD_FLOOR)<1e-4 && Math.abs(b.maxY-ShipDeck.HOLD_CEILING)<1e-4){
                int idx=Math.max(0,Math.min(4,layout.blockLight(b.getCenter())-8));
                meshes[idx].addBox(piece.material(),b,true);
            }
        }
        return meshes;
    }

    private static void drawCabinAtmosphere(ShipDeck.Plan plan,boolean galleyLit,PoseStack.Pose pose,MultiBufferSource buffers,int light){
        var shadowVb=buffers.getBuffer(ShipCabinRenderType.translucent(SHADOW));
        for(var station:ShipDeck.Station.values()){
            if(!hasFixedModel(station) || !station.available(plan,plan.tier()))continue;
            var b=plan.furniture(station);
            float floorY=(float)(b.minY<ShipDeck.floor(plan.tier())?ShipDeck.HOLD_FLOOR:ShipDeck.floor(plan.tier()));
            shadowQuad(shadowVb,pose,(float)(b.minX-.07),(float)(b.maxX+.07),(float)(b.minZ-.07),(float)(b.maxZ+.07),
                floorY+.0035f,0.03f,0.03f,0.04f,0.16f,light);
            shadowQuad(shadowVb,pose,(float)(b.minX+.01),(float)(b.maxX-.01),(float)(b.minZ+.01),(float)(b.maxZ-.01),
                floorY+.006f,0.02f,0.02f,0.03f,0.26f,light);
        }
        for(var part:plan.interior().solid()){
            var b=part.bounds();
            if(Math.abs(b.minY-ShipDeck.HOLD_FLOOR)>1e-6 || b.getYsize()<.25)continue;
            shadowQuad(shadowVb,pose,(float)b.minX-.065f,(float)b.maxX+.065f,(float)b.minZ-.065f,(float)b.maxZ+.065f,
                (float)ShipDeck.HOLD_FLOOR+.0045f,.025f,.025f,.035f,.15f,light);
        }
        for(var fixture:plan.interior().fixtures()){
            var b=fixture.bounds();
            shadowQuad(shadowVb,pose,(float)(b.minX-.065),(float)(b.maxX+.065),(float)(b.minZ-.065),(float)(b.maxZ+.065),
                (float)ShipDeck.HOLD_FLOOR+.0045f,.025f,.025f,.035f,.17f,light);
        }
        float deck=(float)ShipDeck.floor(plan.tier()),shift=(float)ShipDeck.cabinShift(plan.tier());
        shadowQuad(shadowVb,pose,-1.88f,-1.68f,-8.14f+shift,-3.84f+shift,deck+.0025f,0.02f,0.02f,0.04f,0.13f,light);
        shadowQuad(shadowVb,pose,1.68f,1.88f,-8.14f+shift,-3.84f+shift,deck+.0025f,0.02f,0.02f,0.04f,0.13f,light);
        shadowQuad(shadowVb,pose,-1.88f,1.88f,-8.14f+shift,-7.94f+shift,deck+.0025f,0.02f,0.02f,0.04f,0.14f,light);

        var haloVb=buffers.getBuffer(ShipCabinRenderType.translucent(LANTERN_HALO));
        float[] cabinLampZ=plan.tier()==4?new float[]{-7.15f,-5.19f}:new float[]{-5.19f};
        for(float lz:cabinLampZ)for(int side:new int[]{-1,1}){
            glowCross(haloVb,pose,side*1.66f,deck+1.87f,lz+shift,0.28f,1.0f,0.82f,0.45f,0.17f,0,0,1,1);
        }
        if(plan.tier()==4){
            float qAft=(float)-plan.halfLength(), capH=(float)(ShipDeck.ROOF+.95);
            for(int lp=-1;lp<=1;lp++){
                glowCross(haloVb,pose,lp*1.45f,capH+(lp==0?.72f:.44f),qAft-.18f,.34f,1.0f,.80f,.40f,.18f,0,0,1,1);
            }
        }
        for(var lamp:plan.interior().lanterns()){
            var center=lamp.getCenter();
            glowCross(haloVb,pose,(float)center.x,(float)center.y,(float)center.z,.28f,1f,.80f,.45f,.15f,0,0,1,1);
        }
        if(galleyLit){
            var stove=plan.furniture(ShipDeck.Station.GALLEY);
            glowCross(haloVb,pose,(float)(stove.minX-.025),(float)(stove.minY+.40),(float)(stove.getCenter().z-.32),
                .24f,1f,.52f,.18f,.17f,0,0,1,1);
        }
    }

    private static void shadowQuad(VertexConsumer vb,PoseStack.Pose pose,float x0,float x1,float z0,float z1,
                                   float y,float r,float g,float b,float a,int light){
        vb.vertex(pose.pose(),x0,y,z0).color(r,g,b,a).uv(0,0).uv2(light).endVertex();
        vb.vertex(pose.pose(),x1,y,z0).color(r,g,b,a).uv(1,0).uv2(light).endVertex();
        vb.vertex(pose.pose(),x1,y,z1).color(r,g,b,a).uv(1,1).uv2(light).endVertex();
        vb.vertex(pose.pose(),x0,y,z1).color(r,g,b,a).uv(0,1).uv2(light).endVertex();
    }

    private static void glowCross(VertexConsumer vb,PoseStack.Pose pose,float cx,float cy,float cz,float r,
                                  float cr,float cg,float cb,float a,float u0,float v0,float u1,float v1){
        int full=LightTexture.FULL_BRIGHT;
        vb.vertex(pose.pose(),cx-r,cy+r,cz).color(cr,cg,cb,a).uv(u0,v0).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx+r,cy+r,cz).color(cr,cg,cb,a).uv(u1,v0).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx+r,cy-r,cz).color(cr,cg,cb,a).uv(u1,v1).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx-r,cy-r,cz).color(cr,cg,cb,a).uv(u0,v1).uv2(full).endVertex();

        vb.vertex(pose.pose(),cx,cy+r,cz-r).color(cr,cg,cb,a).uv(u0,v0).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx,cy+r,cz+r).color(cr,cg,cb,a).uv(u1,v0).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx,cy-r,cz+r).color(cr,cg,cb,a).uv(u1,v1).uv2(full).endVertex();
        vb.vertex(pose.pose(),cx,cy-r,cz-r).color(cr,cg,cb,a).uv(u0,v1).uv2(full).endVertex();
    }

    private static void drawFurniture(FishingShip ship,int tier,ShipDeck.Plan plan,float partial,PoseStack pose,
                                      MultiBufferSource buffers,int light){
        boolean preview=ship==null;
        double deck=ShipDeck.floor(tier);
        int cabinLight=preview?LightTexture.FULL_BRIGHT:cabinLight(light,11);
        boolean galleyLit=!preview && ship.getEntityData().get(FishingShip.GALLEY_LIT);
        for(var station:ShipDeck.Station.values()){
            if(!hasFixedModel(station) || !station.available(plan,tier))continue;
            var model=Model.station(station);
            var bounds=plan.furniture(station);
            float lid=preview?0:station==ShipDeck.Station.HOLD?ship.lid(0,partial)
                :station==ShipDeck.Station.CABIN_CHEST?ship.lid(1,partial)
                :(station==ShipDeck.Station.CABINET || station==ShipDeck.Station.CABINET_2)?ship.cabinetDoor(partial):0;
            boolean fire=station==ShipDeck.Station.GALLEY && galleyLit;
            boolean inCabin=tier>=3 || station==ShipDeck.Station.CABINET;
            int fixtureLight=!preview && bounds.minY<deck && tier>=3
                ?cabinLight(light,plan.interior().blockLight(bounds.getCenter())):inCabin?cabinLight:light;
            if(ShipFurnitureGeometry.turnsTowardsAisle(tier,model,bounds))
                drawWallFurniture(model,bounds,lid,fire,preview,pose,buffers,fixtureLight);
            else ShipFurniture.draw(model,bounds,lid,fire,preview,inCabin,pose.last(),buffers,fixtureLight);
        }
        // Redesigned 1:1 Circular Helm Wheel (§6) + Properly Scaled Captain's Armchair & Deck Benches (§17)
        var wheelZone=plan.stations().get(ShipDeck.Station.HELM.ordinal());
        double wz=(wheelZone.minZ+wheelZone.maxZ)*.5;
        ShipFurniture.draw(Model.SHIP_WHEEL,new AABB(-.56,deck,wz-.28,.56,deck+1.26,wz+.28),
            0,false,preview,false,pose.last(),buffers,light);
        var capSeat=plan.helm();
        ShipFurniture.draw(Model.CAPTAINS_CHAIR,new AABB(capSeat.x-.34,deck,capSeat.z-.30,capSeat.x+.34,capSeat.y+.68,capSeat.z+.28),
            0,false,preview,false,pose.last(),buffers,light);
        for(int i=1;i<plan.seats().size();i++){
            var p=plan.seats().get(i);
            float benchYaw=p.x>=0?-90f:90f;
            drawOrientedFurniture(Model.DECK_BENCH,new AABB(p.x-.30,deck,p.z-.30,p.x+.30,p.y+.38,p.z+.30),
                benchYaw,preview,false,pose,buffers,light);
        }
        if(tier==1){
            drawOrientedFurniture(Model.TACKLE_RACK,new AABB(-1.30,deck,.64,-.84,deck+1.04,1.18),
                90f,preview,false,pose,buffers,light);
            ShipFurniture.draw(Model.LANTERN,new AABB(-.13,deck+1.06,plan.halfLength()-.22,.13,deck+1.48,plan.halfLength()+.04),
                0,false,preview,false,pose.last(),buffers,light);
        }
        if(tier==2){
            // Cutter II wheelhouse ceiling lantern & port deck tackle rack (Captain's Cabinet drawn by Station.CABINET)
            ShipFurniture.draw(Model.LANTERN,new AABB(-.14,deck+1.70,-3.92,.14,deck+2.12,-3.64),
                0,false,preview,true,pose.last(),buffers,cabinLight);
            drawOrientedFurniture(Model.TACKLE_RACK,new AABB(-2.30,deck,-1.28,-1.84,deck+1.12,-.68),
                90f,preview,false,pose,buffers,light);
            if(!preview){
                var haloVb=buffers.getBuffer(ShipCabinRenderType.translucent(LANTERN_HALO));
                glowCross(haloVb,pose.last(),0f,(float)(deck+1.88),-3.78f,.26f,1f,.82f,.44f,.15f,0,0,1,1);
            }
        }
        if(tier>=2){
            double z=tier>=3?3.15:3.48;
            for(int side:new int[]{-1,1}){
                double x=side*(tier==2?1.42:(plan.halfWidth()-.4));
                ShipFurniture.draw(Model.LANTERN,new AABB(x-.14,deck+.68,z-.14,x+.14,deck+1.17,z+.14),
                    0,false,preview,false,pose.last(),buffers,light);
            }
        }
        if(tier>=3){
            pose.pushPose();
            pose.translate(0,0,ShipDeck.cabinShift(tier));
            // Properly wall-oriented upper cabin shelves (flush against ±1.88 cabin walls, above windows & between lamps, §7).
            drawWallFurniture(Model.SHELVES,new AABB(-1.88,deck+1.78,-6.82,-1.48,deck+2.22,-5.48),
                0,false,preview,pose,buffers,cabinLight);
            drawWallFurniture(Model.SHELVES,new AABB(1.48,deck+1.78,-6.82,1.88,deck+2.22,-5.48),
                0,false,preview,pose,buffers,cabinLight);
            double[] cabinLampZ=tier==4?new double[]{-7.15,-5.19}:new double[]{-5.19};
            for(double lz:cabinLampZ)for(int side:new int[]{-1,1}){
                double x=side*1.66;
                ShipFurniture.draw(Model.LANTERN,new AABB(x-.13,deck+1.66,lz-.13,x+.13,deck+2.13,lz+.13),
                    0,false,preview,true,pose.last(),buffers,cabinLight);
            }
            ShipFurniture.draw(Model.WALL_MAP,new AABB(-.48,deck+1.04,-8.14,.48,deck+1.96,-8.06),
                0,false,preview,true,pose.last(),buffers,cabinLight);
            pose.popPose();
            if(tier==3){
                double sternB=ShipDeck.hullBeams(3)[0]-.28, topY=deck+.93+.80;
                for(int side:new int[]{-1,1}){
                    double bx=side*sternB;
                    ShipFurniture.draw(Model.LANTERN,new AABB(bx-.14,topY,-plan.halfLength()-.06,bx+.14,topY+.46,-plan.halfLength()+.22),
                        0,false,preview,false,pose.last(),buffers,light);
                }
            }else{
                double qAft=-plan.halfLength(), capH=ShipDeck.ROOF+.95;
                for(int lp=-1;lp<=1;lp++){
                    double lx=lp*1.45, lTop=capH+(lp==0?.90:.62);
                    ShipFurniture.draw(Model.LANTERN,new AABB(lx-.17,lTop-.46,qAft-.34,lx+.17,lTop,qAft),
                        0,false,preview,false,pose.last(),buffers,light);
                }
            }
            for(var fix:plan.interior().fixtures()){
                int fl=preview?cabinLight:cabinLight(light,plan.interior().blockLight(fix.bounds().getCenter()));
                drawOrientedFurniture(fix.model(),fix.bounds(),fix.yawDegrees(),preview,true,pose,buffers,fl);
            }
            for(var shelf:plan.interior().shelves())
                drawWallFurniture(Model.SHELVES,shelf,0,false,preview,pose,buffers,
                    preview?cabinLight:cabinLight(light,plan.interior().blockLight(shelf.getCenter())));
            for(var lamp:plan.interior().lanterns())
                ShipFurniture.draw(Model.LANTERN,lamp,0,false,preview,true,pose.last(),buffers,cabinLight);
            if(!preview)drawCabinAtmosphere(plan,galleyLit,pose.last(),buffers,cabinLight);
        }
        if(!preview && ship.has(Ships.Rig.SONAR))
            ShipFurniture.draw(Model.SONAR,plan.furniture(ShipDeck.Station.SONAR),0,false,false,false,pose.last(),buffers,light);
        if(!preview && ship.has(Ships.Rig.WELL))
            ShipFurniture.draw(Model.WELL,plan.furniture(ShipDeck.Station.WELL),0,false,false,false,pose.last(),buffers,light);
    }

    private static boolean hasFixedModel(ShipDeck.Station station){
        return station!=ShipDeck.Station.SONAR && station!=ShipDeck.Station.WELL && Model.station(station)!=null;
    }

    private static void drawWallFurniture(Model model,AABB b,float lid,boolean fire,boolean preview,
                                          PoseStack pose,MultiBufferSource buffers,int light){
        var center=b.getCenter();
        pose.pushPose();
        pose.translate(center.x,0,center.z);
        pose.mulPose(Axis.YP.rotationDegrees(center.x>0?-90:90));
        ShipFurniture.draw(model,ShipFurnitureGeometry.turnedBounds(b),
            lid,fire,preview,true,pose.last(),buffers,light);
        pose.popPose();
    }

    private static void drawOrientedFurniture(Model model,AABB b,float yawDegrees,boolean preview,boolean cabin,
                                              PoseStack pose,MultiBufferSource buffers,int light){
        if(Math.abs(yawDegrees)<.01f){
            ShipFurniture.draw(model,b,0,false,preview,cabin,pose.last(),buffers,light);
            return;
        }
        var center=b.getCenter();
        pose.pushPose();
        pose.translate(center.x,0,center.z);
        pose.mulPose(Axis.YP.rotationDegrees(yawDegrees));
        boolean swap=Math.abs(Math.abs(yawDegrees)-90f)<1f;
        var local=swap?ShipFurnitureGeometry.turnedBounds(b)
            :new AABB(-b.getXsize()*.5,b.minY,-b.getZsize()*.5,b.getXsize()*.5,b.maxY,b.getZsize()*.5);
        ShipFurniture.draw(model,local,0,false,preview,cabin,pose.last(),buffers,light);
        pose.popPose();
    }

    private static SeamlessMesh waterMask(int tier){
        var mesh=new SeamlessMesh();
        for(var floor:ShipDeck.plan(tier).footprint()){
            box(mesh,WOOD,floor.minX+.01,.71,floor.minZ,floor.maxX-.01,.73,floor.maxZ,false);
        }
        return mesh;
    }

    private static void vertex(VertexConsumer vb,PoseStack.Pose pose,float x,float y,float z,
                               float r,float g,float b,float u,float v,int light,float nx,float ny,float nz){
        // Blend gentle upward sky-fill into sail/flag/cord normals so neither side ever hits vanilla's 0.40 dark angle band.
        float lx=nx*.92f, ly=ny*.74f+.34f, lz=nz*.92f;
        float len=(float)Math.sqrt(lx*lx+ly*ly+lz*lz);
        if(len>1e-5f){lx/=len;ly/=len;lz/=len;}
        vb.vertex(pose.pose(),x,y,z).color(r,g,b,1).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(light).normal(pose.normal(),lx,ly,lz).endVertex();
    }

    private static void quad(VertexConsumer vb,PoseStack.Pose pose,
                             float x0,float y0,float z0,float x1,float y1,float z1,
                             float x2,float y2,float z2,float x3,float y3,float z3,
                             float r,float g,float b,float u0,float v0,float u1,float v1,
                             int light,float nx,float ny,float nz){
        vertex(vb,pose,x0,y0,z0,r,g,b,u0,v0,light,nx,ny,nz);
        vertex(vb,pose,x1,y1,z1,r,g,b,u1,v0,light,nx,ny,nz);
        vertex(vb,pose,x2,y2,z2,r,g,b,u1,v1,light,nx,ny,nz);
        vertex(vb,pose,x3,y3,z3,r,g,b,u0,v1,light,nx,ny,nz);
    }

    /** Harmoniously balanced billowing sails tuned individually per tier with true two-sided normals (§10). */
    private static void sails(VertexConsumer vb,PoseStack pose,ShipDeck.Plan plan,int tier,float time,float[] dye,int light){
        float railY=(float)(ShipDeck.floor(tier)+(tier>=3?.96:.97));
        if(tier==1){
            float skMastZ=(float)(plan.halfLength()-.09);
            float skTop=railY+2.54f;
            squareSail(vb,pose.last(),skMastZ,skTop,1.65f,0.98f,
                1.65f,(float)(ShipDeck.sectionBeam(1,1.65)-.09),railY,time,dye,light);
            return;
        }
        float mainSheetZ=tier==2?-0.78f:(tier==3?0.85f:0.88f);
        float mainHalfW=(float)(plan.halfWidth()*(tier==4?.84:.82));
        if(tier==2){
            squareSail(vb,pose.last(),(float)plan.mastZ(),(float)plan.mastTop()-.08f,3.25f,mainHalfW,
                mainSheetZ,(float)(ShipDeck.sectionBeam(2,mainSheetZ)-.09),railY,time,dye,light);
            return;
        }
        // Tiers III & IV: balanced main course + upper main topsail with clean headroom above deck!
        float courseTop=(float)(tier==4?plan.mastTop()-3.42:plan.mastTop()-2.26);
        float courseDrop=tier==4?4.35f:3.25f;
        squareSail(vb,pose.last(),(float)plan.mastZ(),courseTop,courseDrop,mainHalfW,
            mainSheetZ,(float)(ShipDeck.sectionBeam(tier,mainSheetZ)-.09),railY,time,dye,light);
        float topDrop=tier==4?2.95f:1.92f;
        float topHalfW=mainHalfW*.74f;
        squareSail(vb,pose.last(),(float)plan.mastZ(),(float)plan.mastTop()-.08f,topDrop,topHalfW,
            (float)plan.mastZ(),mainHalfW,courseTop,time+.35f,dye,light,.16f);
        if(tier==3){
            float sheetZ=-6.20f;
            squareSail(vb,pose.last(),-5.80f,9.22f,3.20f,2.40f,
                sheetZ,(float)(ShipDeck.sectionBeam(3,sheetZ)-.09),railY,time-.7f,dye,light);
        }
        if(tier==4){
            float aftSheetZ=-8.90f, foreSheetZ=10.65f;
            squareSail(vb,pose.last(),(float)(-plan.halfLength()*.42),10.42f,3.60f,2.65f,
                aftSheetZ,(float)(ShipDeck.sectionBeam(4,aftSheetZ)-.09),railY,time-1f,dye,light);
            squareSail(vb,pose.last(),(float)(plan.halfLength()*.56),11.12f,4.35f,3.05f,
                foreSheetZ,(float)(ShipDeck.sectionBeam(4,foreSheetZ)-.09),railY,time+1f,dye,light);
        }
    }

    private static void squareSail(VertexConsumer vb,PoseStack.Pose pose,float mast,float top,float drop,float halfW,
                                   float sheetZ,float cleatX,float cleatY,float time,float[] dye,int light){
        squareSail(vb,pose,mast,top,drop,halfW,sheetZ,cleatX,cleatY,time,dye,light,0f);
    }

    private static void squareSail(VertexConsumer vb,PoseStack.Pose pose,float mast,float top,float drop,float halfW,
                                   float sheetZ,float cleatX,float cleatY,float time,float[] dye,int light,float zOffset){
        float r=.26f+.74f*dye[0],g=.26f+.74f*dye[1],b=.31f+.69f*dye[2];
        int rows=8, cols=10;

        float[][] px=new float[rows+1][cols+1];
        float[][] py=new float[rows+1][cols+1];
        float[][] pz=new float[rows+1][cols+1];
        float bellyAmp=Math.min(0.85f,0.48f+drop*0.065f);
        for(int row=0;row<=rows;row++){
            float v=row/(float)rows;
            float widthScale=1f-.10f*v+.05f*(float)Math.sin(v*Math.PI);
            for(int col=0;col<=cols;col++){
                float u=col/(float)cols;
                float s=u*2f-1f;
                float edgeMask=1f-s*s;
                float vBelly=(float)Math.sin(v*Math.PI*0.92f);
                float ripple=(float)Math.sin(time*1.35f-v*3.0f+s*1.8f)*0.10f*v;
                float belly=(bellyAmp*vBelly + 0.18f*(float)Math.sin(time*0.75f)*vBelly + ripple)*(0.35f+0.65f*edgeMask);
                float footArch=0.16f*edgeMask*v*v;
                px[row][col]=s*halfW*widthScale;
                py[row][col]=top-v*drop+footArch;
                pz[row][col]=mast+0.08f+zOffset+belly;
            }
        }

        for(int row=0;row<rows;row++){
            for(int col=0;col<cols;col++){
                float u0=col/(float)cols, u1=(col+1)/(float)cols;
                float v0=row/(float)rows, v1=(row+1)/(float)rows;
                boolean edge=(col==0 || col==cols-1 || row==0 || row==rows-1);
                boolean seam=(row==2 || row==5 || col==3 || col==6);
                float clothShade=edge?0.80f:(seam?0.91f:1.00f);
                float vMid=(v0+v1)*0.5f;
                float volume=0.92f+0.10f*(float)Math.sin(vMid*Math.PI);
                float shade=clothShade*volume;

                float tu0=(7+84*u0)/256f, tu1=(7+84*u1)/256f;
                float tv0=(193+47*v0)/512f, tv1=(193+47*v1)/512f;

                float x0=px[row][col],y0=py[row][col],z0=pz[row][col];
                float x1=px[row][col+1],y1=py[row][col+1],z1=pz[row][col+1];
                float x2=px[row+1][col+1],y2=py[row+1][col+1],z2=pz[row+1][col+1];
                float x3=px[row+1][col],y3=py[row+1][col],z3=pz[row+1][col];

                float ax=x1-x0, ay=y1-y0, az=z1-z0;
                float bx=x3-x0, by=y3-y0, bz=z3-z0;
                float nx=ay*bz-az*by, ny=az*bx-ax*bz, nz=ax*by-ay*bx;
                float len=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                if(len>1e-5f){nx/=len;ny/=len;nz/=len;} else {nx=0;ny=0;nz=1;}
                if(nz<0){nx=-nx;ny=-ny;nz=-nz;}

                quad(vb,pose,x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3,
                    r*shade,g*shade,b*shade,tu0,tv0,tu1,tv1,light,nx,ny,nz);
                // Explicit back face with reversed winding & opposite normal for clean two-sided shading (§10).
                float ox=-nx*0.004f, oy=-ny*0.004f, oz=-nz*0.004f;
                quad(vb,pose,x1+ox,y1+oy,z1+oz,x0+ox,y0+oy,z0+oz,x3+ox,y3+oy,z3+oz,x2+ox,y2+oy,z2+oz,
                    r*shade*.96f,g*shade*.96f,b*shade*.96f,tu1,tv0,tu0,tv1,light,-nx,-ny,-nz);
            }
        }

        for(int col=1;col<cols;col+=2){
            float lx=px[0][col];
            cord(vb,pose,lx,top+.06f,mast-.04f,lx,top-.04f,pz[0][col],light);
        }
        cord(vb,pose,px[rows][0],py[rows][0],pz[rows][0],-cleatX,cleatY,sheetZ,light);
        cord(vb,pose,px[rows][cols],py[rows][cols],pz[rows][cols],cleatX,cleatY,sheetZ,light);
    }

    private static void cord(VertexConsumer vb,PoseStack.Pose pose,float ax,float ay,float az,float bx,float by,float bz,int light){
        float dx=bx-ax, dy=by-ay, dz=bz-az;
        float len=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(len<1e-5f)return;
        dx/=len; dy/=len; dz/=len;
        // Build two true perpendicular ribbon vectors orthogonal to the rope axis so ropes stay solid from every angle.
        float rx=Math.abs(dy)<.9f?0f:1f, ry=Math.abs(dy)<.9f?1f:0f, rz=0f;
        float ux=dy*rz-dz*ry, uy=dz*rx-dx*rz, uz=dx*ry-dy*rx;
        float uLen=(float)Math.sqrt(ux*ux+uy*uy+uz*uz);
        if(uLen<1e-5f)return;
        ux/=uLen; uy/=uLen; uz/=uLen;
        float vx=dy*uz-dz*uy, vy=dz*ux-dx*uz, vz=dx*uy-dy*ux;
        float w=.023f;
        for(int i=0;i<2;i++){
            float ox=(i==0?ux:vx)*w, oy=(i==0?uy:vy)*w, oz=(i==0?uz:vz)*w;
            float nx=i==0?vx:ux, ny=i==0?vy:uy, nz=i==0?vz:uz;
            vertex(vb,pose,ax-ox,ay-oy,az-oz,.73f,.57f,.35f,0,.30f,light,nx,ny,nz);
            vertex(vb,pose,bx-ox,by-oy,bz-oz,.73f,.57f,.35f,.09f,.30f,light,nx,ny,nz);
            vertex(vb,pose,bx+ox,by+oy,bz+oz,.73f,.57f,.35f,.09f,.33f,light,nx,ny,nz);
            vertex(vb,pose,ax+ox,ay+oy,az+oz,.73f,.57f,.35f,0,.33f,light,nx,ny,nz);
        }
    }

    private static void mastShrouds(VertexConsumer vb,PoseStack.Pose pose,int tier,float mastZ,float topY,
                                    float yardHalfW,float aftCleatZ,float midCleatZ,float foreCleatZ,float railY,
                                    float shroudTopX,float shroudTopY,float shroudTopZ,int light){
        float aftX=(float)(ShipDeck.sectionBeam(tier,aftCleatZ)-.09);
        float foreX=(float)(ShipDeck.sectionBeam(tier,foreCleatZ)-.09);
        for(int side:new int[]{-1,1}){
            float ax0=side*shroudTopX, ay0=shroudTopY, az0=shroudTopZ;
            float ax1=side*aftX, ay1=railY, az1=aftCleatZ;
            float fx0=side*yardHalfW, fy0=topY-.08f, fz0=mastZ;
            float fx1=side*foreX, fy1=railY, fz1=foreCleatZ;
            cord(vb,pose,ax0,ay0,az0,ax1,ay1,az1,light);
            cord(vb,pose,fx0,fy0,fz0,fx1,fy1,fz1,light);
            if(Float.isFinite(midCleatZ)){
                float midX0=side*(shroudTopX+.02f), midY0=shroudTopY-.10f;
                float midX1=side*(float)(ShipDeck.sectionBeam(tier,midCleatZ)-.09);
                cord(vb,pose,midX0,midY0,shroudTopZ,midX1,railY,midCleatZ,light);
                int rungs=tier>=3?9:5;
                for(int r=1;r<rungs;r++){
                    float t=r/(float)(rungs+1);
                    float rxA=ax1+(ax0-ax1)*t, ryA=ay1+(ay0-ay1)*t, rzA=az1+(az0-az1)*t;
                    float rxM=midX1+(midX0-midX1)*t, ryM=railY+(midY0-railY)*t, rzM=midCleatZ+(shroudTopZ-midCleatZ)*t;
                    cord(vb,pose,rxA,ryA,rzA,rxM,ryM,rzM,light);
                }
            }
        }
    }

    private static void rig(VertexConsumer vb,PoseStack.Pose pose,ShipDeck.Plan plan,int tier,float time,float[] dye,int light){
        float deck=(float)ShipDeck.floor(tier);
        float railY=deck+(tier>=3?.96f:.97f);
        if(tier==1){
            float skMastZ=(float)(plan.halfLength()-.09);
            cord(vb,pose,0,railY+2.76f,skMastZ,0,deck+.68f,(float)plan.halfLength()+.34f,light);
            return;
        }
        float top=(float)plan.mastTop()-.08f, mast=(float)plan.mastZ();
        float mainYardW=(float)(plan.halfWidth()*(tier==4?.90:.86));
        float bowTipZ=bowspritTipZ(plan), bowTipY=bowspritTipY(plan);
        if(tier==2){
            mastShrouds(vb,pose,2,mast,top,mainYardW,-0.95f,Float.NaN,1.05f,railY,.12f,top-.06f,mast,light);
            cord(vb,pose,0,top,mast,0,bowTipY,bowTipZ,light);
            cord(vb,pose,0,bowTipY,bowTipZ,0,deck+.42f,(float)plan.halfLength()+.06f,light);
            return;
        }
        if(tier==3){
            float courseY=(float)(plan.mastTop()-2.26);
            float nestBottom=(float)ShipDeck.crowsNestY(3)-.02f;
            // Attach main-mast shrouds & aft-mast stays cleanly to the outer underside corners of the crow's nest (zero ladder/hatch clipping).
            mastShrouds(vb,pose,3,mast,courseY,mainYardW,-0.95f,Float.NaN,1.85f,railY,1.12f,nestBottom,mast-.42f,light);
            mastShrouds(vb,pose,3,-5.80f,9.22f,2.65f,-6.70f,-6.20f,-5.20f,railY,.12f,9.16f,-5.80f,light);
            for(int side:new int[]{-1,1})
                cord(vb,pose,side*.14f,9.16f,-5.80f,side*1.10f,nestBottom,mast-1.62f,light);
            cord(vb,pose,0,top,mast,0,9.26f,-5.80f,light);
        }
        if(tier==4){
            float aftZ=(float)(-plan.halfLength()*.42), foreZ=(float)(plan.halfLength()*.56);
            float courseY=(float)(plan.mastTop()-3.42);
            float nestBottom=(float)ShipDeck.crowsNestY(4)-.02f;
            mastShrouds(vb,pose,4,mast,courseY,mainYardW,-1.05f,Float.NaN,1.95f,railY,1.12f,nestBottom,mast-.42f,light);
            mastShrouds(vb,pose,4,aftZ,10.42f,2.90f,-9.35f,-8.90f,-7.75f,railY,.12f,10.36f,aftZ,light);
            mastShrouds(vb,pose,4,foreZ,11.12f,3.35f,10.25f,10.65f,11.85f,railY,.13f,11.06f,foreZ,light);
            for(int side:new int[]{-1,1})
                cord(vb,pose,side*.14f,10.36f,aftZ,side*1.10f,nestBottom,mast-1.62f,light);
            cord(vb,pose,0,top,mast,0,11.08f,foreZ-.13f,light);
            cord(vb,pose,0,top,mast,0,10.46f,aftZ+.12f,light);
        }
        float stayMastZ=tier==4?(float)(plan.halfLength()*.56):mast;
        float stayTopY=tier==4?11.08f:top;
        cord(vb,pose,0,stayTopY,stayMastZ,0,bowTipY,bowTipZ,light);
        cord(vb,pose,0,bowTipY,bowTipZ,0,deck+.38f,(float)plan.halfLength()+.06f,light);

        // Compact, well-proportioned bow jib anchored along the forward forestay (never stretched across the deck, §10).
        float r=.29f+.70f*dye[0],g=.27f+.70f*dye[1],b=.36f+.64f*dye[2];
        float tHead=tier==4?0.24f:0.56f;
        float tTack=0.92f;
        float hy=stayTopY+(bowTipY-stayTopY)*tHead, hz=stayMastZ+(bowTipZ-stayMastZ)*tHead;
        float ty=stayTopY+(bowTipY-stayTopY)*tTack, tz=stayMastZ+(bowTipZ-stayMastZ)*tTack;
        float cx=(float)Math.sin(time*1.25f)*.20f;
        float cy=tier==4?deck+2.45f:deck+2.15f;
        float cz=tier==4?14.60f:11.20f;
        int segs=4;
        for(int s=0;s<segs;s++){
            float a=s/(float)segs, bb=(s+1)/(float)segs;
            float ay0=hy+(ty-hy)*a, az0=hz+(tz-hz)*a;
            float ay1=hy+(ty-hy)*bb, az1=hz+(tz-hz)*bb;
            float bx0=cx*a, by0=hy+(cy-hy)*a, bz0=hz+(cz-hz)*a;
            float bx1=cx*bb, by1=hy+(cy-hy)*bb, bz1=hz+(cz-hz)*bb;
            float curve0=(float)Math.sin(a*Math.PI)*(.14f+.07f*(float)Math.sin(time*1.3f-a*2.2f));
            float curve1=(float)Math.sin(bb*Math.PI)*(.14f+.07f*(float)Math.sin(time*1.3f-bb*2.2f));
            float seam=s==1||s==3?0.93f:1.0f;
            float u0=.02f+.28f*a, u1=.02f+.28f*bb;
            float qx0=curve0*.35f, qx1=curve1*.35f, qx2=bx1+curve1, qx3=bx0+curve0;
            quad(vb,pose,qx0,ay0,az0, qx1,ay1,az1, qx2,by1,bz1, qx3,by0,bz0,
                r*seam,g*seam,b*seam,u0,.38f,u1,.47f,light,1,0,0);
            quad(vb,pose,qx1-.004f,ay1,az1, qx0-.004f,ay0,az0, qx3-.004f,by0,bz0, qx2-.004f,by1,bz1,
                r*seam*.96f,g*seam*.96f,b*seam*.96f,u1,.38f,u0,.47f,light,-1,0,0);
        }
        cord(vb,pose,cx,cy,cz,0,deck+.11f,cz-.55f,light);
    }

    private static void flag(VertexConsumer vb,PoseStack.Pose pose,ShipDeck.Plan plan,int tier,float time,int light) {
        float mast=(float)plan.mastZ();
        float poleTop=(float)plan.mastTop()+(tier==4?2.86f:(tier==3?2.34f:1.78f));
        float flagLen=tier==4?3.95f:(tier==3?3.25f:2.55f);
        float flagH=tier==4?2.15f:(tier==3?1.80f:1.42f);
        int segs=10;
        for (int part=0;part<segs;part++) {
            float a=part/(float)segs, b=(part+1)/(float)segs;
            float waveA=(float)Math.sin(time*2.1f-a*4.6f)*(0.06f+0.36f*a*a);
            float waveB=(float)Math.sin(time*2.1f-b*4.6f)*(0.06f+0.36f*b*b);
            float sagA=0.08f*a*a + (float)Math.cos(time*1.5f-a*3.2f)*0.035f*a;
            float sagB=0.08f*b*b + (float)Math.cos(time*1.5f-b*3.2f)*0.035f*b;

            float ax=0.09f+a*flagLen, bx=0.09f+b*flagLen;
            float az=mast+waveA, bz=mast+waveB;
            float ay=poleTop-sagA, by=poleTop-sagB;

            float slope=(waveB-waveA)/(flagLen/segs);
            float frontShade=Math.max(0.84f,Math.min(1.0f,0.94f+slope*0.20f));
            float backShade=Math.max(0.84f,Math.min(1.0f,0.94f-slope*0.20f));

            quad(vb,pose,ax,ay,az,bx,by,bz,bx,by-flagH,bz,ax,ay-flagH,az,
                frontShade,frontShade,frontShade,a,0,b,1,light,0,0,1);
            quad(vb,pose,bx,by,bz-.004f,ax,ay,az-.004f,ax,ay-flagH,az-.004f,bx,by-flagH,bz-.004f,
                backShade,backShade,backShade,b,0,a,1,light,0,0,-1);
        }
    }

    private static void drawAnchorRig(VertexConsumer vb,PoseStack.Pose pose,ShipDeck.Plan plan,boolean dropped,int light){
        float z=(float)plan.halfLength()*.58f;
        float x=(float)ShipDeck.sectionBeam(plan.tier(),z)+.05f;
        float yTop=(float)ShipDeck.floor(plan.tier())+.86f;
        if(dropped){
            cord(vb,pose,x,yTop,z,x,-.45f,z,light);
            return;
        }
        float ax=x+.05f, ay=yTop-.12f;
        cord(vb,pose,ax,ay,z,ax,ay-.62f,z,light);
        cord(vb,pose,ax,ay-.10f,z-.22f,ax,ay-.10f,z+.22f,light);
        cord(vb,pose,ax,ay-.60f,z,ax,ay-.46f,z-.24f,light);
        cord(vb,pose,ax,ay-.60f,z,ax,ay-.46f,z+.24f,light);
    }

    @Override public void render(FishingShip ship,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        int tier=ship.tier();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        var model=models[tier-1];
        var vb=buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        // Refined midnight-ebony tint on Tier 4 exterior only (interior hold walls & cabin stay rich and warm!)
        if(tier==4)model.renderExterior(pose.last(),vb,light,.78f,.79f,.84f,1f);
        else model.renderExterior(pose.last(),vb,light,1f,1f,1f,1f);
        if(tier>=3)cabinShells[tier-1].renderInterior(pose.last(),buffers.getBuffer(CABIN_RENDER),cabinLight(light,11));
        if(tier>=3){
            var holdBuffer=buffers.getBuffer(CABIN_RENDER);
            for(int i=0;i<holds[tier-1].length;i++)
                holds[tier-1][i].renderInterior(pose.last(),holdBuffer,cabinLight(light,8+i));
        }
        var plan=ShipDeck.plan(tier);
        int emblem=0;
        float animTime=(ship.tickCount+partial)*0.085f+(ship.getId()%37)*0.4f;
        var dye=DyeColor.byId(ship.getEntityData().get(FishingShip.COLOR)).getTextureDiffuseColors();
        sails(vb,pose,plan,tier,animTime,dye,light);
        rig(vb,pose.last(),plan,tier,animTime,dye,light);
        if(ship.hasAnchor())drawAnchorRig(vb,pose.last(),plan,ship.anchored(),light);
        if(tier>1){
            var rack=plan.stations().get(ShipDeck.Station.RACK.ordinal());
            if(ship.has(Ships.Rig.LANTERN)) displayRig(ship,Ships.Rig.LANTERN,pose,buffers,tier>=3?cabinLight(light,11):light,
                rack.getCenter().x,rack.maxY+.18,rack.getCenter().z-.20,.57f);
            if(ship.has(Ships.Rig.HOLDER)) displayRig(ship,Ships.Rig.HOLDER,pose,buffers,tier>=3?cabinLight(light,11):light,
                rack.getCenter().x,rack.maxY+.20,rack.getCenter().z+.19,.58f);
            emblem=ShipFlags.valid(ship.getEntityData().get(FishingShip.FLAG));
            if(emblem>0) flag(buffers.getBuffer(RenderType.entityCutoutNoCull(ShipFlags.texture(emblem))),
                pose.last(),plan,tier,animTime,light);
        }
        drawFurniture(ship,tier,plan,partial,pose,buffers,light);
        if(tier>=3){
            int wallLight=cabinLight(light,11);
            float deck=(float)ShipDeck.floor(tier),shift=(float)ShipDeck.cabinShift(tier);
            if(emblem>0){
                var fb=buffers.getBuffer(ShipCabinRenderType.create(ShipFlags.texture(emblem)));
                vertex(fb,pose.last(),-.30f,deck+2.23f,-8.12f+shift,1,1,1,0,0,wallLight,0,0,1);
                vertex(fb,pose.last(),.30f,deck+2.23f,-8.12f+shift,1,1,1,1,0,wallLight,0,0,1);
                vertex(fb,pose.last(),.30f,deck+1.98f,-8.12f+shift,1,1,1,1,1,wallLight,0,0,1);
                vertex(fb,pose.last(),-.30f,deck+1.98f,-8.12f+shift,1,1,1,0,1,wallLight,0,0,1);
            }
            for(int i=0;i<16;i++){
                int portrait=ship.frame(i);
                if(portrait<0 || i>=2)continue;
                pose.pushPose();
                pose.translate(i==0?-.87:.87,deck+1.48f,-8.11f+shift);
                pose.scale(.85f,.85f,.13f);
                cabinItem(ship,new ItemStack(RiverCraft.portraitAt(portrait)),pose,buffers,wallLight);
                pose.popPose();
            }
        }
        if(!ship.isUnderWater())masks[tier-1].renderMask(pose.last(),buffers.getBuffer(RenderType.waterMask()),light);
        pose.popPose();
        super.render(ship,yaw,partial,pose,buffers,light);
    }

    private static void displayRig(FishingShip ship,Ships.Rig rig,PoseStack pose,MultiBufferSource buffers,
                                   int light,double x,double y,double z,float scale) {
        pose.pushPose();
        pose.translate(x,y,z);
        pose.scale(scale,scale,scale);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        var stack=new ItemStack(rig.item.get());
        if(ship.tier()>=3)cabinItem(ship,stack,pose,buffers,light);
        else Minecraft.getInstance().getItemRenderer().renderStatic(stack,ItemDisplayContext.FIXED,light,
            OverlayTexture.NO_OVERLAY,pose,buffers,ship.level(),0);
        pose.popPose();
    }

    private static void cabinItem(FishingShip ship,ItemStack stack,PoseStack pose,MultiBufferSource buffers,int light){
        Minecraft.getInstance().getItemRenderer().renderStatic(stack,ItemDisplayContext.FIXED,light,
            OverlayTexture.NO_OVERLAY,pose,ignored->new ShipCabinRenderType.FlatItem(buffers.getBuffer(CABIN_ITEMS)),ship.level(),0);
    }

    void renderPreview(int tier,float yaw,float partial,PoseStack pose,MultiBufferSource buffers){
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        var consumer=buffers.getBuffer(RenderType.entityTranslucent(ATLAS));
        if(tier==4)models[3].renderExterior(pose.last(),consumer,LightTexture.FULL_BRIGHT,.78f,.79f,.84f,1f);
        else models[tier-1].renderExterior(pose.last(),consumer,LightTexture.FULL_BRIGHT,1f,1f,1f,1f);
        if(tier>=3)cabinShells[tier-1].renderInterior(pose.last(),buffers.getBuffer(CABIN_RENDER),LightTexture.FULL_BRIGHT);
        var plan=ShipDeck.plan(tier);
        float[] color=(tier==4?DyeColor.BLACK:DyeColor.LIGHT_GRAY).getTextureDiffuseColors();
        sails(consumer,pose,plan,tier,partial*.15f,color,LightTexture.FULL_BRIGHT);
        rig(consumer,pose.last(),plan,tier,0,color,LightTexture.FULL_BRIGHT);
        drawFurniture(null,tier,plan,partial,pose,buffers,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
