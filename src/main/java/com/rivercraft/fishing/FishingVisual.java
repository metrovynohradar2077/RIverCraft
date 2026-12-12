package com.rivercraft.fishing;

/** Client-only visual prediction. It never changes the authoritative catch state. */
final class FishingVisual {
    private static final double TICK_NS = 50_000_000.0;
    record Positions(float fish, float cursor) {}
    private float fish, cursor, fishVelocity, cursorVelocity;
    private double fishCorrection, cursorCorrection;
    private long received;
    private boolean valid;
    void reset() { valid=false; fishCorrection=cursorCorrection=0; }
    void accept(float fish, float cursor, float fishVelocity, float cursorVelocity, long now, boolean reeling) {
        Positions previous = valid ? sample(now,reeling) : new Positions(fish,cursor);
        // Only a small correction is animated; a large resync snaps to the server.
        double df=previous.fish()-fish, dc=previous.cursor()-cursor;
        fishCorrection=Math.abs(df) <= .06 ? df : 0;
        cursorCorrection=Math.abs(dc) <= .06 ? dc : 0;
        this.fish=fish; this.cursor=cursor; this.fishVelocity=fishVelocity; this.cursorVelocity=cursorVelocity;
        received=now; valid=true;
    }
    Positions sample(long now, boolean reeling) {
        double age=Math.max(0,now-received);
        double fraction=FishingMotion.clamp(age/TICK_NS,0,1);
        double correction=Math.exp(-age/23_000_000.0);
        var next=FishingMotion.cursor(cursor,cursorVelocity,reeling);
        double predictedFish=fish+fishVelocity*fraction+fishCorrection*correction;
        double predictedCursor=cursor+(next.position()-cursor)*fraction+cursorCorrection*correction;
        return new Positions((float)FishingMotion.clamp(predictedFish,.05,.95),
            (float)FishingMotion.clamp(predictedCursor,.05,.95));
    }
}
