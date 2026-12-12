package com.rivercraft.fishing;

import java.util.UUID;
import java.util.function.IntPredicate;

final class ShipSeatAssignments {
    private ShipSeatAssignments(){}

    static int choose(int requested,boolean savedLayout,UUID[] saved,UUID rider,int capacity,IntPredicate free){
        if(requested>=0)return requested<capacity && free.test(requested)?requested:-1;
        for(int i=0;i<capacity;i++)if(rider.equals(saved[i]))return free.test(i)?i:-1;
        for(int i=savedLayout?1:0;i<capacity;i++)if(saved[i]==null && free.test(i))return i;
        return -1;
    }
}
