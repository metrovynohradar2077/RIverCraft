package com.rivercraft.fishing;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Bundled Blockbench geometry shared by the renderer and the dedicated server. */
final class ShipFurnitureGeometry {
    enum Model {
        BED("bed"), CHART("chart_table"), GALLEY("galley"), WORKBENCH("workbench"), CHEST("chest"),
        RACK("rack"), JOURNAL("journal_table"), SHELVES("shelves"), LANTERN("lantern"), SONAR("sonar"), WELL("well"),
        WALL_MAP("wall_map"), CAPTAINS_CHAIR("captains_chair"), DECK_BENCH("deck_bench"),
        SHIP_WHEEL("ship_wheel"), REPAIR_BENCH("repair_bench"), MESS_TABLE("mess_table"),
        GALLEY_COUNTER("galley_counter"), CABINET("cabinet"), TACKLE_RACK("tackle_rack");
        final String file;
        final Mesh mesh;

        Model(String file){
            this.file=file;
            this.mesh=load(file);
        }

        static Model station(ShipDeck.Station station){
            return switch(station){
                case BED,BED_2,BED_3,BED_4 -> BED;
                case HOLD,CABIN_CHEST -> CHEST;
                case CHART -> CHART;
                case GALLEY -> GALLEY;
                case WORKBENCH -> WORKBENCH;
                case RACK -> RACK;
                case JOURNAL -> JOURNAL;
                case REPAIR -> REPAIR_BENCH;
                case SONAR -> SONAR;
                case WELL -> WELL;
                case CABINET,CABINET_2 -> CABINET;
                default -> null;
            };
        }
    }

    record Face(Direction direction,float[] uv) {}
    record Cube(String part,float[] from,float[] to,List<Face> faces) {}
    record Mesh(List<Cube> cubes,double hingeX,double hingeY,double hingeZ) {}

    private ShipFurnitureGeometry(){}

    private static Mesh load(String name){
        String path="/assets/rivercraft/models/ship/"+name+".json";
        var resource=ShipFurnitureGeometry.class.getResourceAsStream(path);
        if(resource==null)throw new IllegalStateException("Missing bundled ship model "+path);
        try(var reader=new InputStreamReader(resource,StandardCharsets.UTF_8)){
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            var cubes=new ArrayList<Cube>();
            for(var value:root.getAsJsonArray("cubes")){
                var element=value.getAsJsonObject();
                var faces=new ArrayList<Face>();
                var uv=element.getAsJsonObject("faces");
                for(var direction:Direction.values()){
                    var coordinates=uv.getAsJsonArray(direction.getName());
                    if(coordinates!=null)faces.add(new Face(direction,numbers(coordinates,4,64)));
                }
                cubes.add(new Cube(element.get("part").getAsString(),numbers(element.getAsJsonArray("from"),3,16),
                    numbers(element.getAsJsonArray("to"),3,16),List.copyOf(faces)));
            }
            var pivot=numbers(root.getAsJsonArray("hinge"),3,16);
            return new Mesh(List.copyOf(cubes),pivot[0],pivot[1],pivot[2]);
        }catch(IOException | RuntimeException badModel){
            throw new IllegalStateException("Invalid bundled ship model "+path,badModel);
        }
    }

    private static float[] numbers(JsonArray array,int count,float max){
        if(array.size()!=count)throw new IllegalArgumentException("Wrong vector size");
        var values=new float[count];
        for(int i=0;i<count;i++){
            float value=array.get(i).getAsFloat();
            if(!Float.isFinite(value) || value<0 || value>max)throw new IllegalArgumentException("Coordinate outside model");
            values[i]=value;
        }
        return values;
    }

    static boolean turnsTowardsAisle(int tier,Model model,AABB bounds){
        return tier>=3 && bounds.minY<ShipDeck.floor(tier)
            && (model==Model.CHEST || model==Model.GALLEY || model==Model.WORKBENCH || model==Model.SHELVES);
    }

    static AABB turnedBounds(AABB b){
        double width=b.getZsize()*.5,depth=b.getXsize()*.5;
        return new AABB(-width,b.minY,-depth,width,b.maxY,depth);
    }

    static List<AABB> collision(int tier,Model model,AABB b){
        boolean turned=turnsTowardsAisle(tier,model,b);
        var local=turned?turnedBounds(b):b;
        var center=b.getCenter();
        double minX=Double.POSITIVE_INFINITY,minY=Double.POSITIVE_INFINITY,minZ=Double.POSITIVE_INFINITY;
        double maxX=Double.NEGATIVE_INFINITY,maxY=Double.NEGATIVE_INFINITY,maxZ=Double.NEGATIVE_INFINITY;
        for(var cube:model.mesh.cubes()){
            // Animated lids, luminous elements and small fittings remain decorative.
            if(!cube.part().equals("base"))continue;
            var from=cube.from();
            var to=cube.to();
            double x0=local.minX+from[0]*local.getXsize()/16;
            double y0=local.minY+from[1]*local.getYsize()/16;
            double z0=local.minZ+from[2]*local.getZsize()/16;
            double x1=local.minX+to[0]*local.getXsize()/16;
            double y1=local.minY+to[1]*local.getYsize()/16;
            double z1=local.minZ+to[2]*local.getZsize()/16;
            if(x1-x0<.045 || y1-y0<.035 || z1-z0<.045)continue;
            minX=Math.min(minX,x0);minY=Math.min(minY,y0);minZ=Math.min(minZ,z0);
            maxX=Math.max(maxX,x1);maxY=Math.max(maxY,y1);maxZ=Math.max(maxZ,z1);
        }
        if(!Double.isFinite(minX))return List.of();
        var box=new AABB(minX,minY,minZ,maxX,maxY,maxZ);
        if(turned)box=center.x>0
            ?new AABB(center.x-box.maxZ,box.minY,center.z+box.minX,center.x-box.minZ,box.maxY,center.z+box.maxX)
            :new AABB(center.x+box.minZ,box.minY,center.z-box.maxX,center.x+box.maxZ,box.maxY,center.z-box.minX);
        return List.of(box);
    }
}
