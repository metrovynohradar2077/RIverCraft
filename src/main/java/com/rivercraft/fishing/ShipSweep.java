package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Continuous AABB vs. oriented deck geometry, with exact multi-plane wall and corner resolution. */
final class ShipSweep {
    static final double EPS=1e-7;
    private static final double AXIS_TIE=1e-6;
    private static final double FLOOR_SLIDE_TOLERANCE=0.015;
    private static final double FLOOR_RECOVERY=0.045;
    private static final Vec3 X=new Vec3(1,0,0), Z=new Vec3(0,0,1);

    record Part(ShipDeck.Pose pose,AABB bounds,Vec3 center,Vec3 right,Vec3 forward,String name,ShipDeck.SurfaceType type) {
        Part(ShipDeck.Pose pose,AABB bounds){
            this(pose,bounds,"hull",ShipDeck.SurfaceType.WALL);
        }
        Part(ShipDeck.Pose pose,AABB bounds,String name,ShipDeck.SurfaceType type){
            this(pose,bounds,pose.world(bounds.getCenter()),
                pose.world(new Vec3(1,0,0)).subtract(pose.origin()),pose.world(new Vec3(0,0,1)).subtract(pose.origin()),
                name,type);
        }
        double bottom(){return pose.origin().y+bounds.minY;}
        double top(){return pose.origin().y+bounds.maxY;}
        double radius(AABB body, Vec3 axis){
            return (body.getXsize()*Math.abs(axis.x)+body.getZsize()*Math.abs(axis.z)
                +bounds.getXsize()*Math.abs(axis.dot(right))+bounds.getZsize()*Math.abs(axis.dot(forward)))*.5;
        }
        Vec3 axis(int i){return switch(i){case 0->right;case 1->forward;case 2->X;default->Z;};}
        boolean overlaps(AABB body){
            var delta=body.getCenter().subtract(center);
            for(int i=0;i<4;i++){
                var axis=axis(i);
                if(Math.abs(delta.dot(axis))>=radius(body,axis)-EPS)return false;
            }
            return true;
        }
    }

    record Hit(Part part,double time,Vec3 normal){}
    record Result(Vec3 motion,Hit contact,List<Hit> contacts,int passes){
        Result(Vec3 motion,Hit contact){
            this(motion,contact,contact==null?List.of():List.of(contact),contact==null?0:1);
        }
    }
    private ShipSweep(){}

    static Result horizontal(List<Part> parts,AABB body,Vec3 motion){
        final Vec3 initial=motion;
        Vec3 done=Vec3.ZERO;
        Hit contact=null;
        ArrayList<Hit> contacts=null;
        ArrayList<Vec3> normals=null;
        int passes=0;
        for(int pass=0;pass<4 && motion.horizontalDistanceSqr()>EPS*EPS;pass++){
            passes=pass+1;
            Hit nearest=null;
            var current=body.move(done);
            for(var part:parts){
                double clearance=part.top()-current.minY;
                if(clearance<=EPS || part.bottom()>=current.maxY-EPS)continue;
                // A floor/stair slab barely above feet from floating-point/water rounding must not block horizontally.
                if((part.type()==ShipDeck.SurfaceType.FLOOR || part.type()==ShipDeck.SurfaceType.STAIRS)
                    && clearance<=FLOOR_SLIDE_TOLERANCE)continue;
                var hit=hit(part,current,motion);
                if(hit!=null && (nearest==null || hit.time()<nearest.time()-EPS
                    || Math.abs(hit.time()-nearest.time())<=EPS && preferNormal(hit,nearest,motion)))nearest=hit;
            }
            if(nearest==null)return new Result(done.add(motion),contact,contacts==null?List.of():List.copyOf(contacts),passes);
            if(contact==null)contact=nearest;
            if(contacts==null)contacts=new ArrayList<>(3);
            contacts.add(nearest);
            if(normals==null)normals=new ArrayList<>(3);
            addUniqueNormal(normals,nearest.normal());

            done=done.add(motion.scale(nearest.time()));
            var remaining=motion.scale(1-nearest.time());
            // Remove the component into the newly struck face while preserving tangential movement.
            var n=nearest.normal();
            var slide=remaining.subtract(n.scale(Math.min(0,remaining.dot(n))));

            // In a 2D corner crease (two non-parallel active planes), if sliding along the second plane
            // pushes back into any previously struck plane or reverses against the original request, stop cleanly.
            if(normals.size()>=2 && (violatesAny(slide,normals) || slide.dot(initial)<=EPS)){
                motion=Vec3.ZERO;
                break;
            }
            motion=slide;
        }
        return new Result(done,contact,contacts==null?List.of():List.copyOf(contacts),passes);
    }

    private static boolean preferNormal(Hit candidate,Hit current,Vec3 motion){
        // Prefer the normal opposing motion more strongly (cleaner face hit over grazing edge).
        return candidate.normal().dot(motion)<current.normal().dot(motion)-EPS;
    }

    private static void addUniqueNormal(List<Vec3> normals,Vec3 n){
        for(var existing:normals)if(existing.dot(n)>0.9995)return;
        normals.add(n);
    }

    private static boolean violatesAny(Vec3 vector,List<Vec3> normals){
        for(var n:normals)if(vector.dot(n)<-1e-6)return true;
        return false;
    }

    static Vec3 constrainVelocity(Vec3 velocity,List<Vec3> normals){
        var flat=new Vec3(velocity.x,0,velocity.z);
        if(normals.isEmpty() || flat.lengthSqr()<EPS*EPS)return velocity;
        if(normals.size()==1){
            var n=normals.get(0);
            var tangent=flat.subtract(n.scale(Math.min(0,flat.dot(n))));
            return new Vec3(tangent.x,velocity.y,tangent.z);
        }
        // Try projecting onto each active plane; accept only a direction valid against ALL active planes.
        Vec3 best=Vec3.ZERO;
        double bestLen=0;
        for(var n:normals){
            if(flat.dot(n)>=0)continue;
            var candidate=flat.subtract(n.scale(flat.dot(n)));
            if(!violatesAny(candidate,normals)){
                double len=candidate.lengthSqr();
                if(len>bestLen){best=candidate;bestLen=len;}
            }
        }
        if(bestLen==0 && !violatesAny(flat,normals))best=flat;
        return new Vec3(best.x,velocity.y,best.z);
    }

    private static Hit hit(Part part,AABB body,Vec3 velocity){
        var delta=body.getCenter().subtract(part.center());
        double enter=Double.NEGATIVE_INFINITY,exit=1;
        double minimumDepth=Double.POSITIVE_INFINITY;
        Vec3 normal=null, closest=null;
        int normalAxis=-1, closestAxis=-1;
        for(int i=0;i<4;i++){
            var axis=part.axis(i);
            double distance=delta.dot(axis),speed=velocity.dot(axis),radius=part.radius(body,axis);
            double depth=radius-Math.abs(distance);
            // Break axis ties in favor of ship-local faces (i < 2) over world corner axes (i >= 2).
            if(depth<minimumDepth-AXIS_TIE || Math.abs(depth-minimumDepth)<=AXIS_TIE && i<2 && closestAxis>=2){
                minimumDepth=depth;
                closest=axis.scale(distance>=0?1:-1);
                closestAxis=i;
            }
            if(Math.abs(speed)<EPS){
                if(depth<=EPS)return null;
                continue;
            }
            double a=(-radius-distance)/speed,b=(radius-distance)/speed;
            double first=Math.min(a,b);
            if(first>enter+EPS || Math.abs(first-enter)<=AXIS_TIE && i<2 && normalAxis>=2){
                enter=first;
                normal=axis.scale(speed>0?-1:1);
                normalAxis=i;
            }
            exit=Math.min(exit,Math.max(a,b));
            if(exit<=enter+EPS)return null;
        }
        // A changing pose can put an already standing player's AABB slightly inside a wall.
        // Allow escape or a tangent without adding an artificial outward impulse.
        if(minimumDepth>EPS)return velocity.dot(closest)<-EPS?new Hit(part,0,closest):null;
        if(normal==null || enter<-EPS || enter>1 || exit<=Math.max(0,enter)+EPS)return null;
        return new Hit(part,Math.max(0,enter),normal);
    }

    static Result vertical(List<Part> parts,AABB body,double requested){
        if(Math.abs(requested)<EPS)return new Result(Vec3.ZERO,null);
        double dy=requested;
        Hit contact=null;
        double recoveredGap=Double.NEGATIVE_INFINITY;
        Part recoveredPart=null;
        for(var part:parts){
            if(!part.overlaps(body))continue;
            double gap=requested<0?part.top()-body.minY:part.bottom()-body.maxY;
            if(requested<0){
                if(gap<=EPS && gap>dy){
                    dy=Math.min(0,gap);
                    contact=new Hit(part,Math.max(0,dy/requested),Vec3.atLowerCornerOf(Direction.UP.getNormal()));
                }else if(gap>EPS && gap<=FLOOR_RECOVERY && body.minY>=part.bottom()-EPS
                    && (part.type()==ShipDeck.SurfaceType.FLOOR || part.type()==ShipDeck.SurfaceType.STAIRS)){
                    if(gap>recoveredGap){
                        recoveredGap=gap;
                        recoveredPart=part;
                    }
                }
            }else if(gap>=-EPS && gap<dy){
                dy=Math.max(0,gap);
                contact=new Hit(part,Math.max(0,dy/requested),Vec3.atLowerCornerOf(Direction.DOWN.getNormal()));
            }
        }
        // Recover tiny sub-floor embedding from water-level or packet Y rounding so the player never drops through the deck.
        if(requested<0 && recoveredPart!=null && (contact==null || dy<recoveredGap)){
            dy=recoveredGap;
            contact=new Hit(recoveredPart,0,Vec3.atLowerCornerOf(Direction.UP.getNormal()));
        }
        return new Result(new Vec3(0,dy,0),contact);
    }
}
