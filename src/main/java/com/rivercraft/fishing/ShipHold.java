package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.rivercraft.fishing.ShipDeck.BRONZE;
import static com.rivercraft.fishing.ShipDeck.CANVAS;
import static com.rivercraft.fishing.ShipDeck.GOLD;
import static com.rivercraft.fishing.ShipDeck.HOLD_CEILING;
import static com.rivercraft.fishing.ShipDeck.HOLD_FLOOR;
import static com.rivercraft.fishing.ShipDeck.IRON;
import static com.rivercraft.fishing.ShipDeck.PLANKS;
import static com.rivercraft.fishing.ShipDeck.TEAL;
import static com.rivercraft.fishing.ShipDeck.WOOD;

/** Lower-deck furnishings in ship coordinates. The aisle runs along local X=0. */
final class ShipHold {

    enum Room { CREW, GALLEY, MESS, CARGO, WORKSHOP }
    record Area(Room room, double aft, double bow, int side) {}
    record Fixture(ShipFurnitureGeometry.Model model, AABB bounds, float yawDegrees) {}
    record MessSeat(Vec3 pos, float localYaw, Vec3 dismount, AABB zone) {}
    record Layout(List<Area> rooms, List<AABB> berths, List<AABB> chests, AABB galley, AABB workbench,
                  List<ShipDeck.Piece> solid, List<ShipDeck.Piece> trim, List<AABB> shelves, List<AABB> lanterns,
                  List<ShipDeck.CollisionPart> collisionParts, List<Fixture> fixtures, List<MessSeat> messSeats) {
        static final Layout EMPTY=new Layout(List.of(),List.of(),List.of(),null,null,List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of());

        int blockLight(Vec3 point){
            double contribution=0;
            for(var lantern:lanterns)
                contribution=Math.max(contribution,4-lantern.getCenter().distanceTo(point)*0.92);
            return Math.min(12, 9+(int)Math.round(Math.max(0, contribution*0.75)));
        }
    }

    private final List<ShipDeck.Piece> solid=new ArrayList<>();
    private final List<ShipDeck.Piece> trim=new ArrayList<>();
    private final List<AABB> shelves=new ArrayList<>();
    private final List<AABB> lanterns=new ArrayList<>();
    private final List<ShipDeck.CollisionPart> collision=new ArrayList<>();
    private final List<Fixture> fixtures=new ArrayList<>();
    private final List<MessSeat> messSeats=new ArrayList<>();

    private ShipHold() {}

    static Layout build(int tier){
        if(tier<3)return Layout.EMPTY;
        var plan=new ShipHold();
        boolean flagship=tier==4;
        var berths=plan.crew(tier,flagship?-17.43:-13.60,flagship?-13.80:-10.45,flagship);
        double crewArchZ=flagship?-10.50:-7.35;
        double cargoArchZ=flagship?10.25:7.04;
        plan.arch(tier,crewArchZ,flagship?1.11:.98,flagship);
        var galley=plan.galley(tier,flagship?-9.05:-6.43);
        if(flagship){
            plan.arch(tier,-6.15,1.31,true);
            plan.mess(tier,-4.44,2.94,true);
            plan.lantern(-2.92,-4.57,1.70);
            // Flagship mess port-side wine/supply buffet cabinet & wall shelf flush against port hull wall.
            double portWall=-ShipDeck.innerHullX(4,-4.45);
            plan.fixture(ShipFurnitureGeometry.Model.CABINET,
                new AABB(portWall+.02,HOLD_FLOOR,-5.14,portWall+.78,HOLD_FLOOR+1.64,-3.76),90f);
            plan.wallShelf(4,-1,-2.65,.42,1.20,1.44);
        }else{
            plan.mess(tier,-4.65,2.12,false);
        }
        var chests=plan.cargo(tier,flagship);
        plan.arch(tier,cargoArchZ,flagship?1.06:1.08,flagship);
        var workbench=plan.workshop(tier,flagship?12.0:8.82,flagship);
        plan.hullArchitecture(tier,flagship);
        var rooms=flagship?List.of(new Area(Room.CREW,-18.1,crewArchZ,0),new Area(Room.GALLEY,crewArchZ,-6.15,0),
            new Area(Room.MESS,-6.15,-2.30,0),new Area(Room.CARGO,1.92,cargoArchZ,0),new Area(Room.WORKSHOP,cargoArchZ,16.0,0))
            :List.of(new Area(Room.CREW,-14.15,crewArchZ,0),new Area(Room.GALLEY,crewArchZ,-2.1,1),
                new Area(Room.MESS,crewArchZ,-2.1,-1),new Area(Room.CARGO,1.92,cargoArchZ,0),new Area(Room.WORKSHOP,cargoArchZ,12.2,0));
        return new Layout(rooms,berths,chests,galley,workbench,List.copyOf(plan.solid),List.copyOf(plan.trim),
            List.copyOf(plan.shelves),List.copyOf(plan.lanterns),List.copyOf(plan.collision),List.copyOf(plan.fixtures),
            List.copyOf(plan.messSeats));
    }

    private static AABB fitting(double x,double z,double width,double length,double height){
        return new AABB(x-width/2,HOLD_FLOOR,z-length/2,x+width/2,HOLD_FLOOR+height,z+length/2);
    }

    private void part(int material,double x0,double y0,double z0,double x1,double y1,double z1){
        solid.add(new ShipDeck.Piece(new AABB(x0,HOLD_FLOOR+y0,z0,x1,HOLD_FLOOR+y1,z1),material));
    }

    private void collide(String name,ShipDeck.SurfaceType type,double x0,double y0,double z0,double x1,double y1,double z1){
        collision.add(new ShipDeck.CollisionPart(name,type,new AABB(x0,HOLD_FLOOR+y0,z0,x1,HOLD_FLOOR+y1,z1)));
    }

    private void detail(int material,double x0,double y0,double z0,double x1,double y1,double z1){
        trim.add(new ShipDeck.Piece(new AABB(x0,HOLD_FLOOR+y0,z0,x1,HOLD_FLOOR+y1,z1),material));
    }

    private void fixture(ShipFurnitureGeometry.Model model,AABB bounds,float yawDegrees){
        fixtures.add(new Fixture(model,bounds,yawDegrees));
    }

    private List<AABB> crew(int tier,double aft,double forward,boolean flagship){
        var beds=new ArrayList<AABB>();
        double[] bedZs={aft,forward};
        for(int bi=0;bi<bedZs.length;bi++){
            double z=bedZs[bi];
            double minWall=Math.min(ShipDeck.innerHullX(tier,z-1.0),ShipDeck.innerHullX(tier,z+1.0));
            for(int side:new int[]{-1,1}){
                // Tuck each crew berth flush against the real inner hull wall (zero floating wall gap).
                double x=side*(minWall-.47);
                beds.add(fitting(x,z,.89,2.02,.56));
                // Sturdy sea-chest nightstand placed flush to the hull beside the berth end (clear of beds, hull steps, ribs & aisle).
                double nz=bi==0?(flagship?z-1.28:z+1.78):(flagship?z+1.30:z+1.92);
                double nWall=ShipDeck.innerHullX(tier,nz);
                double nx=side*(nWall-.23);
                part(WOOD,nx-.21,0,nz-.24,nx+.21,.48,nz+.24);
                part(PLANKS,nx-.22,.48,nz-.25,nx+.22,.54,nz+.25);
                collide("nightstand",ShipDeck.SurfaceType.FURNITURE,nx-.22,0,nz-.25,nx+.22,.54,nz+.25);
                detail(IRON,nx-.215,.03,nz-.245,nx+.215,.08,nz+.245);
                detail(IRON,nx-.215,.41,nz-.245,nx+.215,.45,nz+.245);
                double frontX=side>0?nx-.22:nx+.21;
                detail(BRONZE,frontX,.24,nz-.06,frontX+.015,.30,nz+.06);
            }
        }
        // Decorative woven maritime aisle runner carpet through the crew sleeping quarters (purely visual trim).
        detail(TEAL,-.58,.002,aft-1.15,.58,.010,forward+1.45);
        wallShelf(tier,-1,aft+.19,.42,1.36,1.54);
        wallShelf(tier,1,forward-.18,.42,1.30,1.54);
        lantern(1.82,aft+.85,1.42);
        lantern(-1.82,forward+.87,1.53);
        return List.copyOf(beds);
    }

    private AABB galley(int tier,double z){
        double wall=ShipDeck.innerHullX(tier,z);
        double stoveW=tier==4?.98:.92;
        double stoveL=tier==4?1.62:1.54;
        double stoveX=wall-stoveW*.5-.02;
        double counterW=tier==4?.90:.84;
        double counterX=wall-counterW*.5-.02;
        lantern(stoveX-.42,z+.35,1.58);
        // Full-scale Blockbench butcher-block galley prep counter tucked flush against starboard hull wall.
        var counter=fitting(counterX,z+1.72,counterW,1.64,.96);
        fixture(ShipFurnitureGeometry.Model.GALLEY_COUNTER,counter,-90f);
        collision.add(new ShipDeck.CollisionPart("galley_counter",ShipDeck.SurfaceType.FURNITURE,counter));
        wallShelf(tier,1,z+1.72,.42,1.46,1.44);
        return fitting(stoveX,z,stoveW,stoveL,1.08);
    }

    private void mess(int tier,double z,double length,boolean flagship){
        double wall=ShipDeck.innerHullX(tier,z);
        if(!flagship){
            // Tier III Wanderer: port-side dining alcove tucked cleanly against port inner hull wall (-3.32).
            double bx=-wall+.23; // -3.09 (outer edge -3.29 flush to -3.32)
            double tx=bx+.83;    // -2.26 (0.20 clear legroom gap between bench & table!)
            messTableBays(tx,z,.86,length,2);
            messBench(bx,z,.40,length-.06,.44,-1);
            // Two interactive mess seats facing +X directly toward the dining table.
            for(int i=0;i<2;i++){
                double sz=z+(i==0?-.52:.52);
                var zone=new AABB(bx-.20,HOLD_FLOOR,sz-.50,bx+.22,HOLD_FLOOR+.80,sz+.50);
                messSeats.add(new MessSeat(new Vec3(bx+.02,HOLD_FLOOR+.44,sz),-90f,
                    new Vec3(-1.15,HOLD_FLOOR+.025,sz),zone));
            }
            detail(TEAL,bx-.20,.002,z-length*.52,tx+.58,.010,z+length*.52);
            lantern(tx-.12,z-.15,1.65);
        }else{
            // Tier IV Corsair: grand starboard dining hall built against starboard wall (+4.32) with dado wainscot.
            // Outer bench sits cleanly at 3.84 (backed by built-in hull dado ledge 4.04..4.32) so both benches are reachable.
            double bxOut=wall-.48; // 3.84 (outer edge 4.04 backed by built-in dado wall 4.04..4.32)
            double tx=bxOut-.80;   // 3.04 (table 2.61..3.47, 0.17 clear legroom on both sides)
            double bxIn=tx-.80;    // 2.24 (inner bench 2.04..2.44, wide-open central aisle!)
            detail(WOOD,bxOut+.20,0,z-length*.50,wall,.82,z+length*.50);
            detail(GOLD,bxOut+.18,.82,z-length*.50,wall,.87,z+length*.50);
            messTableBays(tx,z,.86,length,3);
            messBench(bxOut,z,.40,length-.08,.44,1);
            messBench(bxIn,z,.40,length-.12,.44,0);
            // Four interactive mess seats (2 outer facing -X toward table, 2 inner facing +X toward table).
            for(int i=0;i<2;i++){
                double sz=z+(i==0?-.72:.72);
                var outZone=new AABB(bxOut-.22,HOLD_FLOOR,sz-.68,bxOut+.20,HOLD_FLOOR+.80,sz+.68);
                messSeats.add(new MessSeat(new Vec3(bxOut-.02,HOLD_FLOOR+.44,sz),90f,
                    new Vec3(1.35,HOLD_FLOOR+.025,sz),outZone));
            }
            for(int i=0;i<2;i++){
                double sz=z+(i==0?-.72:.72);
                var inZone=new AABB(bxIn-.22,HOLD_FLOOR,sz-.68,bxIn+.22,HOLD_FLOOR+.56,sz+.68);
                messSeats.add(new MessSeat(new Vec3(bxIn+.02,HOLD_FLOOR+.44,sz),-90f,
                    new Vec3(1.35,HOLD_FLOOR+.025,sz),inZone));
            }
            detail(TEAL,bxIn-.26,.002,z-length*.52,wall-.02,.010,z+length*.52);
            lantern(tx,z-.19,1.65);
        }
    }

    /** Emits modular 1:1 aspect mess table bays so plates, tankards & candles keep true square proportions. */
    private void messTableBays(double x,double z,double width,double totalLength,int bays){
        double bayLen=totalLength/bays;
        double startZ=z-totalLength*.5;
        for(int i=0;i<bays;i++){
            double bz=startZ+(i+.5)*bayLen;
            fixture(ShipFurnitureGeometry.Model.MESS_TABLE,fitting(x,bz,width,bayLen,.79),0f);
        }
        collision.add(new ShipDeck.CollisionPart("mess_table",ShipDeck.SurfaceType.FURNITURE,fitting(x,z,width,totalLength,.79)));
    }

    private void messBench(double x,double z,double width,double length,double height,int backSide){
        table("mess_bench",x,z,width,length,height);
        // Teal woven seat cushion strip & optional outboard backrest rail on the wall-side mess bench.
        detail(TEAL,x-width*.32,height,z-length*.44,x+width*.32,height+.025,z+length*.44);
        if(backSide!=0){
            double bx0=backSide>0?x+width*.5-.055:x-width*.5;
            double bx1=backSide>0?x+width*.5:x-width*.5+.055;
            for(double pz:new double[]{z-length*.42,z,z+length*.42}){
                detail(WOOD,bx0,height,pz-.035,bx1,height+.34,pz+.035);
                detail(BRONZE,bx0,height+.34,pz-.035,bx1,height+.37,pz+.035);
            }
            detail(PLANKS,bx0+.006,height+.22,z-length*.44,bx1-.006,height+.32,z+length*.44);
        }
    }

    private List<AABB> cargo(int tier,boolean flagship){
        double wall=ShipDeck.innerHullX(tier,4.0);
        // Tuck chests, crates, casks & sack cleanly flush against real port/starboard hull walls.
        double chestX=wall-.44;
        double crateX=wall-.29;
        double caskX=wall-.30;
        double sackX=wall-.22;
        cask(-caskX,2.56);
        crates(crateX,flagship?6.15:4.95,flagship);
        crates(-crateX,flagship?7.88:5.76,false);
        cask(caskX,flagship?8.88:6.20);
        double sackZ=flagship?8.54:6.41;
        sack(-sackX,sackZ);

        // Supply shelves on BOTH cargo walls with decorative provision bottles & stacked supplies.
        wallShelf(tier,1,flagship?4.15:3.55,.42,1.36,1.48);
        wallShelf(tier,-1,flagship?3.85:2.95,.42,1.28,1.48);

        // Wall-hugging Cargo Hold Decor (purely visual trim: coiled ropes, rolled spare sails,
        // spare line spools & stacked supply bundles — zero extra micro-collisions and no loose wall fragments).
        // 1. Stacked coiled hemp ropes along starboard cargo wall
        double rZ=flagship?4.15:3.55;
        detail(CANVAS,wall-.34,0,rZ-.18,wall-.02,.11,rZ+.14);
        detail(CANVAS,wall-.31,.11,rZ-.15,wall-.05,.21,rZ+.11);
        detail(CANVAS,wall-.28,.21,rZ-.12,wall-.08,.29,rZ+.08);
        // 2. Rolled spare sailcloth bundle strapped along port cargo wall
        double sailZ=flagship?6.72:4.94;
        detail(CANVAS,-wall+.02,0,sailZ-.52,-wall+.24,.22,sailZ+.52);
        detail(BRONZE,-wall+.01,.005,sailZ-.34,-wall+.25,.23,sailZ-.28);
        detail(BRONZE,-wall+.01,.005,sailZ+.28,-wall+.25,.23,sailZ+.34);
        // 3. Extra stacked supply sack perched cleanly atop the port cargo crate
        double topCrateZ=flagship?7.88:5.76;
        detail(CANVAS,-crateX-.14,.46,topCrateZ-.16,-crateX+.12,.64,topCrateZ+.16);
        detail(BRONZE,-crateX-.05,.64,topCrateZ-.04,-crateX+.05,.67,topCrateZ+.04);
        // 4. Spare wooden fishing-line spools tucked against starboard wall
        double spZ=flagship?5.22:4.36;
        detail(WOOD,wall-.28,0,spZ-.14,wall-.04,.04,spZ+.14);
        detail(CANVAS,wall-.24,.04,spZ-.10,wall-.08,.24,spZ+.10);
        detail(WOOD,wall-.28,.24,spZ-.14,wall-.04,.28,spZ+.14);
        // 5. Decorative strapped supply trunk on flagship starboard alcove
        if(flagship){
            detail(WOOD,wall-.40,0,7.18,wall-.02,.44,7.78);
            detail(PLANKS,wall-.41,.44,7.17,wall-.01,.49,7.79);
            detail(IRON,wall-.41,.10,7.22,wall-.01,.15,7.74);
            detail(BRONZE,wall-.42,.38,7.42,wall-.40,.45,7.54);
        }

        lantern(-wall+1.05,flagship?6.82:4.44,1.68);
        if(flagship)lantern(wall-1.05,3.23,1.62);
        return List.of(fitting(chestX,2.82,.83,.78,.68),fitting(-chestX,flagship?5.52:4.08,.83,.78,.68));
    }

    private AABB workshop(int tier,double z,boolean flagship){
        double wall=ShipDeck.innerHullX(tier,z);
        double benchW=flagship?1.04:.98;
        double benchL=flagship?1.48:1.42;
        double benchH=flagship?.96:.94;
        double benchX=wall-benchW*.5-.02;
        double counterW=flagship?.88:.84;
        double counterH=flagship?.92:.90;
        double counterX=wall-counterW*.5-.02;
        wallShelf(tier,1,z+.31,.42,1.34,1.44);
        wallShelf(tier,-1,z+1.40,.42,1.38,1.44);
        table("workshop_counter",-counterX,z+1.22,counterW,flagship?1.98:1.30,counterH);
        // Angler's rod & tackle stand flush against the port workshop wall (clear of aisle & counter).
        double portWall=-ShipDeck.innerHullX(tier,z-.65);
        fixture(ShipFurnitureGeometry.Model.TACKLE_RACK,
            new AABB(portWall+.02,HOLD_FLOOR,z-1.15,portWall+.56,HOLD_FLOOR+1.28,z-.16),90f);
        // Rope spools and laid-out clamps on the repair-material counter.
        for(double end:new double[]{z+.94,z+1.42}){
            detail(WOOD,-counterX-.20,counterH,end-.14,-counterX+.13,counterH+.05,end+.14);
            detail(CANVAS,-counterX-.14,counterH+.05,end-.10,-counterX+.08,counterH+.19,end+.10);
            detail(WOOD,-counterX-.20,counterH+.19,end-.14,-counterX+.13,counterH+.23,end+.14);
        }
        // Wall-mounted tool board & hanging forged mallet flush against the starboard inner hull wall.
        double wallX=ShipDeck.innerHullX(tier,z-.53);
        detail(PLANKS,wallX-.05,.86,z-.72,wallX,1.38,z-.34);
        detail(WOOD,wallX-.10,.92,z-.55,wallX-.05,1.27,z-.51);
        detail(IRON,wallX-.12,1.27,z-.62,wallX-.05,1.34,z-.44);
        lantern(benchX-.40,z-.51,1.65);
        if(flagship){
            double fWall=ShipDeck.innerHullX(tier,z+2.48);
            cask(fWall-.30, z+2.48);
            lantern(-counterX+.38,z+2.43,1.55);
        }
        return fitting(benchX,z,benchW,benchL,benchH);
    }

    /** Architectural timber hull ribs & overhead deck beams giving the lower deck authentic tall-ship framing. */
    private void hullArchitecture(int tier,boolean flagship){
        double clear=HOLD_CEILING-HOLD_FLOOR;
        double[] ribZ=flagship
            ?new double[]{-15.2,-12.2,-8.2,-2.70,1.6,4.8,9.55,13.6}
            :new double[]{-11.5,-9.0,-5.2,-2.6,1.6,3.95,9.8};
        for(double z:ribZ){
            double wall=ShipDeck.innerHullX(tier,z);
            for(int side:new int[]{-1,1}){
                double rx0=side>0?wall-.06:(-wall), rx1=side>0?wall:(-wall+.06);
                detail(WOOD,rx0,0,z-.06,rx1,clear-.08,z+.06);
                // Timber knee gusset tying the rib cleanly into the overhead ceiling beam.
                double kx0=side>0?wall-.24:(-wall+.06), kx1=side>0?wall-.06:(-wall+.24);
                detail(WOOD,kx0,clear-.24,z-.05,kx1,clear-.08,z+.05);
            }
            detail(WOOD,-wall,clear-.08,z-.07,wall,clear,z+.07);
            if(flagship){
                // Subtle gilded deck-beam medallion along the Corsair's central ceiling spine.
                detail(GOLD,-.08,clear-.10,z-.08,.08,clear-.08,z+.08);
            }
        }
    }

    private void table(String name,double x,double z,double width,double length,double height){
        var top=fitting(x,z,width,length,height);
        double support=height-.10;
        part(PLANKS,top.minX,support,top.minZ,top.maxX,height,top.maxZ);
        if(width>length){
            for(double foot:new double[]{top.minX+.08,top.maxX-.19})
                part(WOOD,foot,0,top.minZ+.06,foot+.11,support,top.maxZ-.06);
        }else{
            for(double foot:new double[]{top.minZ+.10,top.maxZ-.21})
                part(WOOD,top.minX+.08,0,foot,top.maxX-.08,support,foot+.11);
            if(length>1.2)part(WOOD,x-.07,.13,top.minZ+.21,x+.07,.21,top.maxZ-.21);
        }
        collision.add(new ShipDeck.CollisionPart(name,ShipDeck.SurfaceType.FURNITURE,top));
    }

    private void crates(double x,double z,boolean doubleStack){
        crate(x,z,0,.46);
        if(doubleStack)crate(x,z,.46,.31);
        // Keep the established physical volumes: visual joinery must not alter walking or item physics.
        collide("cargo_crate",ShipDeck.SurfaceType.FURNITURE,x-.26,0,z-.28,x+.26,doubleStack?.77:.46,z+.28);
    }

    private void crate(double x,double z,double base,double height){
        double panelBottom=base+.035,panelTop=base+height-.04;
        part(WOOD,x-.26,base,z-.28,x+.26,panelBottom,z+.28);
        for(int side:new int[]{-1,1})for(int end:new int[]{-1,1}){
            double px=x+side*.235,pz=z+end*.255;
            part(WOOD,px-.025,panelBottom,pz-.025,px+.025,panelTop,pz+.025);
        }
        double row=(panelTop-panelBottom)/3;
        for(int i=0;i<3;i++){
            double y0=panelBottom+i*row+(i==0?0:.004);
            double y1=panelBottom+(i+1)*row-(i==2?0:.004);
            for(int side:new int[]{-1,1}){
                double za=z+side*.28,zb=z+side*.23;
                part(PLANKS,x-.21,y0,Math.min(za,zb),x+.21,y1,Math.max(za,zb));
                double xa=x+side*.26,xb=x+side*.21;
                part(PLANKS,Math.min(xa,xb),y0,z-.23,Math.max(xa,xb),y1,z+.23);
            }
        }
        // Three separate lid planks and two brass straps, all inside the original crate envelope.
        for(int i=0;i<3;i++){
            double z0=z-.28+i*.56/3+(i==0?0:.003);
            double z1=z-.28+(i+1)*.56/3-(i==2?0:.003);
            part(PLANKS,x-.26,panelTop,z0,x+.26,base+height-.01,z1);
        }
        for(double offset:new double[]{-.13,.13}){
            detail(BRONZE,x+offset-.014,base+height-.01,z-.278,x+offset+.014,base+height,z+.278);
            for(int side:new int[]{-1,1}){
                double za=z+side*.285,zb=z+side*.280;
                detail(BRONZE,x+offset-.014,panelBottom+.004,Math.min(za,zb),x+offset+.014,base+height-.01,Math.max(za,zb));
            }
        }
    }

    private void cask(double x,double z){
        // Individually seamed staves step outward at the belly instead of forming a square wooden box.
        double[] bottoms={.035,.16,.45},tops={.16,.45,.585};
        for(int band=0;band<3;band++){
            double sideX=band==1?.27:.25,frontZ=band==1?.25:.23;
            for(int i=0;i<5;i++){
                double x0=-.22+i*.44/5+(i==0?0:.003);
                double x1=-.22+(i+1)*.44/5-(i==4?0:.003);
                for(int side:new int[]{-1,1}){
                    double za=z+side*frontZ,zb=z+side*(frontZ-.05);
                    part((i+band)%3==0?PLANKS:WOOD,x+x0,bottoms[band],Math.min(za,zb),x+x1,tops[band],Math.max(za,zb));
                }
            }
            for(int i=0;i<3;i++){
                double z0=-.18+i*.36/3+(i==0?0:.003);
                double z1=-.18+(i+1)*.36/3-(i==2?0:.003);
                for(int side:new int[]{-1,1}){
                    double xa=x+side*.22,xb=x+side*sideX;
                    part(i%2==0?WOOD:PLANKS,Math.min(xa,xb),bottoms[band],z+z0,Math.max(xa,xb),tops[band],z+z1);
                }
            }
        }
        for(int i=0;i<3;i++){
            double x0=x-.22+i*.44/3+(i==0?0:.003);
            double x1=x-.22+(i+1)*.44/3-(i==2?0:.003);
            part(PLANKS,x0,0,z-.23,x1,.035,z+.23);
            part(PLANKS,x0,.585,z-.23,x1,.62,z+.23);
        }
        for(int side:new int[]{-1,1}){
            double xa=x+side*.22,xb=x+side*.25;
            part(PLANKS,Math.min(xa,xb),0,z-.18,Math.max(xa,xb),.035,z+.18);
            part(PLANKS,Math.min(xa,xb),.585,z-.18,Math.max(xa,xb),.62,z+.18);
        }
        collide("cargo_cask",ShipDeck.SurfaceType.FURNITURE,x-.27,0,z-.25,x+.27,.62,z+.25);
        for(double y:new double[]{.105,.455}){
            for(int side:new int[]{-1,1}){
                double za=z+side*.233,zb=z+side*.228;
                detail(BRONZE,x-.224,y,Math.min(za,zb),x+.224,y+.04,Math.max(za,zb));
                double xa=x+side*.253,xb=x+side*.248;
                detail(BRONZE,Math.min(xa,xb),y,z-.184,Math.max(xa,xb),y+.04,z+.184);
            }
        }
        // A small bung faces the aisle, making the cask readable from the central passage.
        double aisle=x>0?x-.274:x+.269;
        detail(BRONZE,aisle,.275,z-.036,aisle+.005,.335,z+.036);
    }

    private void sack(double x,double z){
        // Existing sail canvas provides a cloth surface without adding a texture or resource dependency.
        part(CANVAS,x-.15,0,z-.18,x+.15,.07,z+.24);
        part(CANVAS,x-.19,.07,z-.22,x+.17,.24,z+.29);
        part(CANVAS,x-.13,.24,z-.15,x+.11,.275,z+.19);
        part(CANVAS,x-.065,.275,z-.02,x+.035,.31,z+.10);
        collide("cargo_sack",ShipDeck.SurfaceType.FURNITURE,x-.19,0,z-.22,x+.17,.31,z+.29);
        for(int side:new int[]{-1,1}){
            double za=z+side*.10,zb=z+side*.108;
            if(side<0){za=z-.02;zb=z-.028;}
            detail(BRONZE,x-.07,.275,Math.min(za,zb),x+.04,.295,Math.max(za,zb));
            double xa=x+side*.035,xb=x+side*.043;
            if(side<0){xa=x-.065;xb=x-.073;}
            detail(BRONZE,Math.min(xa,xb),.275,z-.02,Math.max(xa,xb),.295,z+.10);
        }
    }

    private void arch(int tier,double z,double passage,boolean flagship){
        double width=ShipDeck.innerHullX(tier,z);
        double clear=HOLD_CEILING-HOLD_FLOOR;
        for(int side:new int[]{-1,1}){
            double a=side*passage,b=side*width;
            part(WOOD,Math.min(a,b),0,z-.09,Math.max(a,b),clear-.12,z+.09);
            collide("hold_arch_wall",ShipDeck.SurfaceType.WALL,Math.min(a,b),0,z-.09,Math.max(a,b),clear-.12,z+.09);
            double inner=side*(passage-.16);
            part(PLANKS,Math.min(a,inner),1.75,z-.09,Math.max(a,inner),clear-.12,z+.09);
            collide("hold_arch_bracket",ShipDeck.SurfaceType.WALL,Math.min(a,inner),1.75,z-.09,Math.max(a,inner),clear-.12,z+.09);
            double cap=side*(passage-.31);
            part(PLANKS,Math.min(inner,cap),1.89,z-.09,Math.max(inner,cap),clear-.12,z+.09);
            collide("hold_arch_bracket",ShipDeck.SurfaceType.WALL,Math.min(inner,cap),1.89,z-.09,Math.max(inner,cap),clear-.12,z+.09);
        }
        part(WOOD,-width,clear-.12,z-.13,width,clear,z+.13);
        collide("hold_arch_beam",ShipDeck.SurfaceType.WALL,-width,clear-.12,z-.13,width,clear,z+.13);
        // Keystone crest at the center of the archway lintel.
        detail(flagship?GOLD:BRONZE,-.14,clear-.15,z-.14,.14,clear-.01,z+.14);
    }

    private void wallShelf(int tier,int side,double z,double depth,double length,double height){
        double wallX=side*ShipDeck.innerHullX(tier,z);
        double x0=side>0?wallX-depth:wallX;
        double x1=side>0?wallX:wallX+depth;
        // Integrated flush backplate & carved wooden brackets live directly inside shelves.bbmodel (7.3.3).
        var shelf=new AABB(x0,HOLD_FLOOR+height,z-length/2,x1,HOLD_FLOOR+height+.46,z+length/2);
        shelves.add(shelf);
    }

    private void lantern(double x,double z,double height){
        lanterns.add(new AABB(x-.12,HOLD_FLOOR+height,z-.12,x+.12,HOLD_FLOOR+height+.36,z+.12));
        // Forged-iron ceiling rose and hanger rod grounding every hold lantern to HOLD_CEILING.
        double clear=HOLD_CEILING-HOLD_FLOOR;
        double top=height+.34;
        if(clear>top+.01){
            detail(BRONZE,x-.024,top,z-.024,x+.024,clear-.04,z+.024);
            detail(BRONZE,x-.09,clear-.04,z-.09,x+.09,clear,z+.09);
        }
    }
}
